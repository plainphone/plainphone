// SPDX-License-Identifier: Apache-2.0
//
// The API the phone talks to. Contract: server/openapi.yaml, tag "device".

import { and, eq, isNotNull, isNull, lt, notInArray, or, sql } from "drizzle-orm";
import { Hono } from "hono";
import { bodyLimit } from "hono/body-limit";
import { HTTPException } from "hono/http-exception";
import { z } from "zod";
import { fcmValidationKey, WAKE_PROVIDERS } from "../providers/push.js";
import { IOS_PAIRING_NOT_YET, iosLockIntact, iosStatusInput } from "../lib/ios.js";
import { contacts, PLATFORMS, householdMembers, enrollments, households, pairings, pendingChanges, phoneApps, phones, selfKeys, users, notificationMutes, DISTRIBUTIONS, FILTER_METHODS, PRIVATE_DNS_ISSUES, PROTECTIONS, safetyRequests, UPDATE_ERROR_CODES } from "../db/schema.js";
import type { Distribution } from "../db/schema.js";
import { pairingCode, randomToken, safeEqualHex, sha256 } from "../lib/crypto.js";
import { body, clientIp, param, RateLimiter } from "../lib/http.js";
import { approvalChallengeHash, issueApprovalChallenge } from "../lib/approval-challenge.js";
import { DEFAULT_SETUP_UNDO_MINUTES, MAX_SETUP_COMPLETION_AGE_MS, setupUndoDeadline, setupUndoReportedLate, undoMinutesInput } from "../lib/setup-undo.js";
import { applyOverdueLifted } from "../lib/lifted-policies.js";
import { packageName, phoneNumber } from "../lib/validation.js";
import { phoneApprovalState } from "../services/approval-outcome.js";
import { approvalBonusDate, approvalRevision, formatApprovalSummary, loadApprovalSummaries } from "../services/approval-summary.js";
import { applyDueChanges, ChangeError, deletePhone, submitChange, type Op } from "../services/changes.js";
import { pairingAccount, PAIRING_RECOVERY_MS } from "../services/pairing-account.js";
import { retryDnsDeletions, syncDns } from "../services/dns.js";
import { ENROLLMENT_PREFIX, enrollmentMatches, lockEnrollment, redeemEnrollment } from "../services/enrollment.js";
import { initialSelfKey, sendInitialKeyInvite, setInitialSelfKey, type InitialSelfKey } from "../services/initial-self-key.js";
import { issueTrustedInvite } from "../services/trusted-invites.js";
import { DbRateLimiter } from "../services/rate-limits.js";
import { readSelfTemplate, replaceDraftTemplate, shareSelfTemplate, templateCode } from "../services/self-template.js";
import { selfFavouriteInput, suggestContacts, suggestedContactsInput } from "../services/contact-suggestions.js";
import type { Ctx } from "../services/context.js";
import { phoneCountry, STARTER_PACKS } from "../services/catalog.js";
import { limitTarget } from "../services/limits.js";
import { notifyHousehold, notifyAlertRecipients, protectionLost } from "../services/notifications.js";
import { recordUsage } from "../services/summary-record.js";
import { queueSetupUndoNotices } from "../services/setup-undo-notices.js";
import { canPreviewMove, MoveError, redeemMove, redeemMoveInput } from "../services/server-move.js";
import { installOverrunFromStatus, isInstallOverrun, parallelAppsRemovalFromStatus, respondWithRules, withAttestation } from "../services/phones.js";
import { checkinLocationDue, FIND_WINDOW_MS, legacyUntaggedTargets, notifySafety, storeLatestLocation } from "../services/safety.js";
import { approveRequestOnPhone, createRequest, phoneRequestList, RequestError, requestJson } from "../services/requests.js";
import { reportsUnfiltered } from "../services/call-filter.js";
import { publishLive } from "../services/live-events.js";
import { statusVisiblyChanged } from "../services/live-status.js";

import type { UpdateWake } from "../services/update-wake.js";
import { recordAppUpdateWindow } from "../services/app-updates.js";
import { openingReport, recordOpening } from "../services/emergency-openings.js";
import { approveMoreTimeOnPhone, MoreTimeError, moreTimeJson, sendMoreTimeReceipts } from "../services/more-time.js";
import { deviceMoreTimeRoutes } from "./more-time.js";
import { deviceSosRoutes } from "./sos.js";
import { deviceBillingRoutes } from "./billing.js";
import { isAllowed, planContext, planLimitBody, planRefused } from "../services/billing.js";
import { deviceIosSelectionRoutes } from "./ios-selection.js";
import { finishWake } from "../services/latency.js";

export const PAIRING_MINUTES = 15;

function setupUndoRemaining(phone: Phone, now: Date): number {
  const deadline = setupUndoDeadline(phone);
  return deadline === null ? 0 : Math.max(0, deadline - now.getTime());
}
export const DEVICE_PREFIX = "pp_d_";

type Phone = typeof phones.$inferSelect;
type Env = { Variables: { phone: Phone } };

const deviceInfo = z.record(z.string().max(40), z.string().max(200)).refine((r) => Object.keys(r).length <= 20);

function starterPack(timezone: string): Set<string> {
  // Good enough until the parent picks a country: Danish time zone means Danish pack.
  const country = phoneCountry(timezone);
  return new Set(country ? STARTER_PACKS[country] : []);
}

const LIGHT_FILTER_POLICIES = new Set(["DNS filter (VPN)", "private DNS not pointing elsewhere"]);
/** Light mode cannot be intact without these (docs/sync-api.md). */
const LIGHT_LOCK = ["deviceAdmin", "accessibility", "usageAccess", "vpn", "phoneRole", "smsRole"] as const;
/**
 * The Play edition has no device admin, and when it says that it does not filter calls and texts, no
 * phone and SMS roles (docs/play/play-edition.md). A phone that does not say keeps all six.
 */
function lightLock(status: { distribution?: Distribution; callsAndTextsFiltered?: boolean }): readonly (typeof LIGHT_LOCK)[number][] {
  const unfiltered = reportsUnfiltered(status);
  return LIGHT_LOCK.filter((k) => !(k === "deviceAdmin" && status.distribution === "play") &&
    !((k === "phoneRole" || k === "smsRole") && unfiltered));
}

const protections = z.strictObject(Object.fromEntries(PROTECTIONS.map((k) => [k, z.boolean().optional()]))) as z.ZodType<
  Partial<Record<(typeof PROTECTIONS)[number], boolean>>
>;

export function deviceRoutes(ctx: Ctx, updateWake: UpdateWake, extra?: (app: Hono<Env>) => void) {
  const app = new Hono<Env>();
  // Counted in the database (keyed hashes, never the address): holds across restarts and processes.
  const pairStartLimit = new DbRateLimiter("pairing-start-ip", 10, 60 * 60_000);
  const pairPollLimit = new RateLimiter(320, 60 * 60_000);
  // Per address as well, since a client can mint ids: sized for several phones pairing behind one carrier NAT.
  const pairPollIpLimit = new RateLimiter(3000, 60 * 60_000);
  const enrollLimit = new DbRateLimiter("enroll-ip", 20, 60 * 60_000);
  const selfTemplateLimit = new RateLimiter(20, 60 * 60_000);
  const suggestionLimit = new RateLimiter(30, 60 * 60_000);
  const favouriteLimit = new RateLimiter(30, 60 * 60_000);

  // Every answer carries the server's clock, so the phone can keep a time the user cannot set
  // (docs/light-mode.md, "The phone's clock"). Set last, so it is as close to sending as possible.
  app.use("/*", async (c, next) => {
    await next();
    c.res.headers.set("X-Server-Time", String(ctx.now().getTime()));
  });

  // --- Pairing (no device token yet) -------------------------------------------

  app.post("/pairings", async (c) => {
    if (!(await pairStartLimit.takeIp(ctx, clientIp(c, ctx.cfg.TRUST_PROXY)))) throw new HTTPException(429, { message: "too many pairings" });
    const input = await body(
      c,
      z.object({ mode: z.enum(["strong", "light"]).default("strong"), deviceInfo: deviceInfo.optional(), profile: z.enum(["child", "self"]).optional(), confirmOnPhone: z.boolean().optional(), platform: z.enum(PLATFORMS).default("android") }),
    );
    // iPhones pair only once the iOS app ships (docs/ios/architecture.md). The app shows this code's text.
    if (input.platform === "ios" && !ctx.cfg.IOS_PAIRING_ENABLED) return c.json(IOS_PAIRING_NOT_YET, 403);
    const code = pairingCode();
    const pollSecret = randomToken();
    const expiresAt = new Date(ctx.now().getTime() + PAIRING_MINUTES * 60_000);
    const [p] = await ctx.db
      .insert(pairings)
      .values({
        codeHash: sha256(code),
        pollSecretHash: sha256(pollSecret),
        // An iPhone has no Device Owner: like an ordinary app, it is a light phone (docs/ios/architecture.md).
        mode: input.platform === "ios" ? "light" : input.mode,
        platform: input.platform,
        deviceInfo: input.deviceInfo ?? null,
        expiresAt,
        profileHint: input.profile,
        requiresConfirmation: input.confirmOnPhone ?? false,
      })
      .returning();
    return c.json(
      {
        pairingId: p!.id,
        platform: p!.platform,
        confirmOnPhone: p!.requiresConfirmation,
        code,
        pollSecret,
        expiresAt: expiresAt.toISOString(),
        // What the phone renders as a QR code: the parent's camera opens the PWA with the code filled in.
        qrUrl: `${ctx.cfg.PUBLIC_URL}/pair?code=${encodeURIComponent(code)}${input.profile ? `&profile=${input.profile}` : ""}`,
      },
      201,
    );
  });

  const pairingPoll = async (id: string, secret: string, action?: "confirm" | "cancel", key?: InitialSelfKey, filterMethod?: Phone["filterMethod"]) => {
    if (!z.uuid().safeParse(id).success) return { status: 404 as const };
    return ctx.db.transaction(async (tx) => {
      const [p] = await tx.select().from(pairings).where(eq(pairings.id, id)).for("update");
      if (!p || !safeEqualHex(p.pollSecretHash, sha256(secret))) return { status: 404 as const };
      if (action === "cancel" && !p.deliveredAt) {
        const clientId = p.phoneId ? await deletePhone(tx, p.phoneId) : null;
        await tx.delete(pairings).where(eq(pairings.id, id));
        return { status: 204 as const, clientId };
      }
      if (action === "cancel") return { status: 410 as const };
      if (!p.claimedAt) {
        if (p.expiresAt <= ctx.now()) return { status: 410 as const };
        return { status: 202 as const, planLimit: await planRefused(planContext(ctx, "revenuecat"), p.id, tx) };
      }
      if (!p.pendingDeviceToken || !p.phoneId) return { status: 410 as const };
      const now = ctx.now();
      if (p.deliveredAt ? p.deliveredAt.getTime() + PAIRING_RECOVERY_MS <= now.getTime()
        : p.requiresConfirmation && p.expiresAt <= now) return { status: 410 as const };
      const needsReview = p.requiresConfirmation && !p.deliveredAt && action !== "confirm";
      let details = null;
      if (needsReview || p.mode === "strong") {
        const [account] = p.claimedBy
          ? await tx.select({ id: users.id, email: users.email }).from(users).where(eq(users.id, p.claimedBy))
          : [];
        const [household] = await tx.select({ name: households.name }).from(phones)
          .innerJoin(households, eq(phones.householdId, households.id)).where(eq(phones.id, p.phoneId));
        details = pairingAccount(p.claimedBy, account, household?.name ?? null);
      }
      if (needsReview) return details ? { status: 202 as const, details } : { status: 410 as const };
      if (p.requiresConfirmation && !p.deliveredAt) {
        if (!p.claimedBy) return { status: 410 as const };
        if (key) {
          const [phone] = await tx.select().from(phones).where(eq(phones.id, p.phoneId)).for("update");
          if (!phone || !(await setInitialSelfKey(tx, phone, key, now))) return { status: 400 as const };
        }
        await tx.update(phones).set({
          deviceTokenHash: sha256(p.pendingDeviceToken),
          ...(filterMethod ? {
            filterMethod: sql`case when ${phones.profile} = 'self' and ${phones.mode} = 'light'
              then ${filterMethod} else ${phones.filterMethod} end`,
          } : {}),
        })
          .where(eq(phones.id, p.phoneId));
      }
      const [setup] = p.mode === "light" ? await tx.select({ setupUndoMinutes: phones.setupUndoMinutes })
        .from(phones).where(eq(phones.id, p.phoneId)) : [];
      // Keep the token recoverable if the response is lost before the phone saves it.
      if (!p.deliveredAt) await tx.update(pairings).set({ deliveredAt: now }).where(eq(pairings.id, id));
      return { status: 200 as const, phoneId: p.phoneId, deviceToken: p.pendingDeviceToken, sync: p.requiresConfirmation && !p.deliveredAt, ownerId: p.claimedBy, setupUndoMinutes: setup?.setupUndoMinutes, account: p.mode === "strong" ? details : null };
    });
  };

  app.on(["GET", "POST"], "/pairings/:id", async (c) => {
    // Checked before the limiter, so made-up ids cannot each take a slot in its memory.
    const id = param(c, "id");
    const ip = clientIp(c, ctx.cfg.TRUST_PROXY);
    if (!pairPollIpLimit.take(ip) || !pairPollLimit.take(`${ip}:${id}`)) throw new HTTPException(429, { message: "slow down" });
    const decision = c.req.method === "POST" ? await body(c, z.object({ action: z.enum(["confirm", "cancel"]), key: initialSelfKey.optional(), filterMethod: z.enum(FILTER_METHODS).optional() })) : undefined;
    const result = await pairingPoll(id, c.req.header("x-poll-secret") ?? "", decision?.action, decision?.key, decision?.filterMethod);
    c.header("Cache-Control", "no-store");
    if (result.status === 404) throw new HTTPException(404, { message: "not found" });
    if (result.status === 410) return c.json({ error: "expired" }, 410);
    if (result.status === 400) return c.json({ error: "invalid setup key" }, 400);
    if (result.status === 204) {
      if (result.clientId) await retryDnsDeletions(ctx, [result.clientId]);
      return c.body(null, 204);
    }
    if (result.status === 202) return c.json(result.details ? { status: "confirm", ...result.details }
      : { status: "waiting", ...(result.planLimit && { reason: "plan_limit" }) }, 202);
    if (result.sync) {
      await syncDns(ctx, result.phoneId);
      await sendInitialKeyInvite(ctx, decision?.key, result.ownerId, result.phoneId);
    }
    return c.json({ status: "paired", phoneId: result.phoneId, deviceToken: result.deviceToken, ...(result.setupUndoMinutes != null && { setupUndoMinutes: result.setupUndoMinutes }), ...(result.account && { account: result.account }) }, 200);
  });

  app.post("/enrollment-review", async (c) => {
    if (!(await enrollLimit.takeIp(ctx, clientIp(c, ctx.cfg.TRUST_PROXY)))) throw new HTTPException(429, { message: "too many attempts" });
    const input = await body(c, z.object({
      token: z.string().startsWith(ENROLLMENT_PREFIX).max(100),
      mode: z.enum(["light", "strong"]),
      cancel: z.boolean().optional(),
    }));
    const result = await ctx.db.transaction(async (tx) => {
      const locked = await lockEnrollment(tx, input.token);
      if (!locked) return null;
      const { enrollment: e, phone } = locked;
      if (e.usedAt || !enrollmentMatches(ctx, e, phone) || (!input.cancel && e.expiresAt <= ctx.now())) return null;
      if (phone.mode !== input.mode || phone.deviceTokenHash) return null;
      if (input.cancel) return { clientId: await deletePhone(tx, phone.id) };
      const [account] = e.createdBy
        ? await tx.select({ id: users.id, email: users.email }).from(users).where(eq(users.id, e.createdBy))
        : [];
      const [household] = await tx.select({ name: households.name }).from(households).where(eq(households.id, phone.householdId));
      const details = pairingAccount(e.createdBy, account, household?.name ?? null);
      return details ? { ...details, profile: phone.profile } : null;
    });
    c.header("Cache-Control", "no-store");
    if (!result) return c.json({ error: "setup link unavailable" }, 404);
    if ("clientId" in result) {
      if (result.clientId) await retryDnsDeletions(ctx, [result.clientId]);
      return c.body(null, 204);
    }
    return c.json(result);
  });

  // A phone with a setup link can copy rules into that same draft before connecting.
  app.post("/enrollment-template", async (c) => {
    if (!(await enrollLimit.takeIp(ctx, clientIp(c, ctx.cfg.TRUST_PROXY)))) throw new HTTPException(429, { message: "too many attempts" });
    const input = await body(c, z.object({
      token: z.string().startsWith(ENROLLMENT_PREFIX).max(100),
      template: templateCode,
    }));
    const now = ctx.now();
    const result = await ctx.db.transaction(async (tx) => {
      const locked = await lockEnrollment(tx, input.token);
      if (!locked) return null;
      const { enrollment: e, phone } = locked;
      if (e.usedAt || !enrollmentMatches(ctx, e, phone) || e.expiresAt <= now) return null;
      if (phone.mode !== "light" || phone.profile !== "self" || phone.pairedAt || phone.deviceTokenHash) return null;
      const rules = await readSelfTemplate(tx, input.template, now);
      if (!rules) return null;
      const skippedCoreBlocks = await replaceDraftTemplate(tx, phone.id, rules, now);
      return { phoneId: phone.id, skippedCoreBlocks };
    });
    if (!result) return c.json({ error: "setup link or template unavailable" }, 404);
    await syncDns(ctx, result.phoneId);
    if (result.skippedCoreBlocks > 0) return c.json({ skippedCoreBlocks: result.skippedCoreBlocks });
    return c.body(null, 204);
  });

  // Pairing by the one-time token from a dashboard-made provisioning QR code (no code to type).
  app.post("/enroll", async (c) => {
    if (!(await enrollLimit.takeIp(ctx, clientIp(c, ctx.cfg.TRUST_PROXY)))) throw new HTTPException(429, { message: "too many attempts" });
    const input = await body(
      c,
      z.object({
        token: z.string().startsWith(ENROLLMENT_PREFIX).max(100),
        installId: z.string().regex(/^[A-Za-z0-9_-]{16,64}$/),
        key: initialSelfKey.optional(),
        filterMethod: z.enum(FILTER_METHODS).optional(),
        deviceInfo: deviceInfo.optional(),
      }),
    );
    const r = await redeemEnrollment(ctx, { ...input, deviceInfo: input.deviceInfo ?? null }, DEVICE_PREFIX);
    if (r.status !== 200) return c.json({ error: r.error, ...(r.code && { code: r.code }) }, r.status);
    const { phoneId, deviceToken, account, setupUndoMinutes } = r;
    return c.json({ status: "paired", phoneId, deviceToken, ...(setupUndoMinutes != null && { setupUndoMinutes }), ...(account && { account }) }, 200);
  });

  const moveLimit = new RateLimiter(60, 15 * 60_000);
  app.post("/move", bodyLimit({ maxSize: 1024 }), async (c) => {
    if (!moveLimit.take(clientIp(c, ctx.cfg.TRUST_PROXY))) throw new HTTPException(429, { message: "too many moves" });
    try {
      await redeemMove(ctx, await body(c, redeemMoveInput));
      return c.body(null, 204);
    } catch (err) {
      if (err instanceof MoveError) return c.json({ error: err.message }, err.status);
      throw err;
    }
  });

  // --- Everything below needs the device token ------------------------------

  app.use("/*", async (c, next) => {
    const auth = c.req.header("authorization") ?? "";
    const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!token.startsWith(DEVICE_PREFIX)) throw new HTTPException(401, { message: "device token required" });
    const [phone] = await ctx.db.select().from(phones).where(eq(phones.deviceTokenHash, sha256(token)));
    if (!phone) throw new HTTPException(401, { message: "unknown device; pair again" });
    c.set("phone", phone);
    await next();
  });

  // Routes that live in their own files but need the device token check above.
  extra?.(app);
  deviceBillingRoutes(app, ctx);
  deviceSosRoutes(app, ctx);
  deviceMoreTimeRoutes(app, ctx);
  deviceIosSelectionRoutes(app, ctx);

  app.put("/contact-suggestions", bodyLimit({ maxSize: 4 * 1024 * 1024 }), async (c) => {
    const phone = c.get("phone");
    if (phone.profile !== "child") throw new HTTPException(404, { message: "not found" });
    if (!phone.suggestDeviceContacts) throw new HTTPException(403, { message: "contact suggestions are off" });
    if (!suggestionLimit.take(phone.id)) throw new HTTPException(429, { message: "too many suggestion uploads" });
    const accepted = await suggestContacts(ctx, phone.id, await body(c, suggestedContactsInput));
    if (!accepted) throw new HTTPException(403, { message: "contact suggestions are off" });
    return c.body(null, 204);
  });

  app.post("/self/favourites", async (c) => {
    const phone = c.get("phone");
    if (phone.profile !== "self") throw new HTTPException(404, { message: "not found" });
    if (!favouriteLimit.take(phone.id)) throw new HTTPException(429, { message: "too many favourite requests" });
    const { favourite, ...input } = await body(c, selfFavouriteInput);
    const [owner] = await ctx.db.select({ id: householdMembers.userId }).from(householdMembers)
      .where(and(eq(householdMembers.householdId, phone.householdId), eq(householdMembers.role, "owner")))
      .orderBy(householdMembers.userId);
    if (!owner) throw new HTTPException(404, { message: "not found" });
    const op = favourite ? { type: "contact.add" as const, ...input } : await ctx.db.select({ contactId: contacts.id })
      .from(contacts).where(and(eq(contacts.phoneId, phone.id), eq(contacts.number, input.number)))
      .then(([row]) => row ? { type: "contact.remove" as const, contactId: row.contactId } : null);
    if (!op) return c.body(null, 204);
    const result = await submitChange(ctx, phone, owner.id, op, true);
    return c.body(null, result.status === "applied" ? 204 : 202);
  });

  app.get("/move-rules", async (c) => {
    const phone = c.get("phone");
    if (!await canPreviewMove(ctx, phone)) return c.body(null, 409);
    const { body: rules, etag } = await respondWithRules(ctx, phone, []);
    c.header("Cache-Control", "no-store");
    c.header("ETag", etag);
    c.header("Content-Type", "application/json");
    return c.body(rules ?? "");
  });

  app.get("/rules", async (c) => {
    let phone = c.get("phone");
    if (await applyDueChanges(ctx, phone.id)) {
      const [fresh] = await ctx.db.select().from(phones).where(eq(phones.id, phone.id));
      // A delayed removal just took effect: the phone is gone.
      if (!fresh) throw new HTTPException(401, { message: "unknown device; pair again" });
      phone = fresh;
    }
    // The first authenticated sync proves the phone received and saved its token.
    if (!phone.pairedAt) {
      const deviceTokenHash = phone.deviceTokenHash;
      if (!deviceTokenHash) throw new HTTPException(401, { message: "unknown device; pair again" });
      const [activated] = await ctx.db.update(phones)
        .set({ pairedAt: sql`coalesce(${phones.pairedAt}, ${ctx.now().toISOString()}::timestamptz)`, awaitingServerMove: false })
        .where(and(eq(phones.id, phone.id), eq(phones.deviceTokenHash, deviceTokenHash)))
        .returning();
      if (!activated) throw new HTTPException(401, { message: "unknown device; pair again" });
      phone = activated;
    }
    if (!phone.lastSeenAt) {
      await ctx.db.update(pairings).set({ pendingDeviceToken: null })
        .where(and(eq(pairings.phoneId, phone.id), isNotNull(pairings.pendingDeviceToken)));
    }
    // Throttle last-seen writes to one a minute.
    await ctx.db
      .update(phones)
      .set({ lastSeenAt: ctx.now(), offlineAlertedAt: null })
      .where(
        and(
          eq(phones.id, phone.id),
          or(
            isNull(phones.lastSeenAt),
            lt(phones.lastSeenAt, new Date(ctx.now().getTime() - 60_000)),
            // Back after an offline alert: re-arm it at once.
            isNotNull(phones.offlineAlertedAt),
          ),
        ),
      );
    // Closes the timing of a wake-up the phone answered with this fetch (docs/latency.md).
    void finishWake(ctx, phone.id);
    // A first sync (pairing done) or one after an offline alert is news on the dashboard.
    if (!phone.lastSeenAt || phone.offlineAlertedAt) {
      publishLive(ctx, { type: "phone.status", householdId: phone.householdId, phoneId: phone.id });
    }
    const ifNoneMatch = c.req.header("if-none-match");
    const candidates = ifNoneMatch ? ifNoneMatch.split(",").map((t) => t.trim().replace(/^W\//, "")) : [];
    const { body: rules, etag, hasMove } = await respondWithRules(ctx, phone, candidates);
    // Count requests that actually serve release rules, including conditional fetches.
    // Tie each increment to this request so concurrent syncs cannot lose counts or update a new release.
    if (phone.releaseWarningsEnabled && phone.releaseRequestedAt && phone.releaseSyncCount < 3) {
      await ctx.db.update(phones)
        .set({ releaseSyncCount: sql`${phones.releaseSyncCount} + 1` })
        .where(and(
          eq(phones.id, phone.id),
          eq(phones.releaseRequestedAt, phone.releaseRequestedAt),
          eq(phones.releaseWarningsEnabled, true),
          eq(phones.deviceTokenHash, phone.deviceTokenHash!),
          lt(phones.releaseSyncCount, 3),
        ));
    }
    c.header("ETag", etag);
    c.header("Cache-Control", hasMove ? "no-store" : "private, no-cache");
    if (rules === null) return c.body(null, 304);
    c.header("Content-Type", "application/json");
    return c.body(rules);
  });

  app.get("/update-request", async (c) => {
    const after = z.coerce.number().int().nonnegative().safeParse(c.req.query("after"));
    if (!after.success) return c.json({ error: "invalid update timestamp" }, 400);
    const { id } = c.get("phone");
    c.header("Cache-Control", "no-store");
    const listener = updateWake.listen(id, c.req.raw.signal);
    if (!listener) return c.json({ error: "phone is already waiting" }, 409);
    try {
      // Read after subscribing so the parent cannot update the row between the read and the wait.
      const [p] = await ctx.db.select({ at: phones.updateRequestedAt }).from(phones).where(eq(phones.id, id));
      const stored = p?.at?.getTime() ?? 0;
      const requested = stored > after.data ? stored : await listener.result;
      if (requested && requested > after.data) return c.json({ requestedAtMs: requested });
      return c.body(null, 204);
    } finally {
      listener.cancel();
    }
  });

  for (const path of ["/released", "/undo-setup"] as const) {
    app.post(path, async (c) => {
      const phone = c.get("phone");
      const undo = path === "/undo-setup";
      const receivedAt = ctx.now().getTime();
      const result = await ctx.db.transaction(async (tx) => {
        // Only the request that deletes the authenticated pairing may queue the notice.
        const [fresh] = await tx.select().from(phones).where(eq(phones.id, phone.id)).for("update");
        if (!fresh || fresh.deviceTokenHash !== phone.deviceTokenHash) return { status: 401 as const };
        if (undo) {
          if (fresh.mode !== "light") return { status: 409 as const, error: "setup undo is only available in light mode" };
          await queueSetupUndoNotices(ctx, tx, fresh, setupUndoReportedLate(fresh, receivedAt));
        } else if (!fresh.releaseRequestedAt) {
          return { status: 409 as const, error: "this phone has not been asked to release" };
        }
        return { status: 204 as const, clientId: await deletePhone(tx, phone.id) };
      });
      if (result.status === 401) throw new HTTPException(401, { message: "unknown device; pair again" });
      if (result.status === 409) {
        return c.json({ error: result.error }, 409);
      }
      if (result.clientId) await retryDnsDeletions(ctx, [result.clientId]);
      return c.body(null, 204);
    });
  }

  app.post("/self-template", async (c) => {
    const phone = c.get("phone");
    if (!selfTemplateLimit.take(phone.id)) throw new HTTPException(429, { message: "too many setup templates" });
    const template = await shareSelfTemplate(ctx, phone);
    if (!template) return c.json({ error: "this phone cannot share a template right now" }, 409);
    c.header("Cache-Control", "no-store");
    return c.json(template, 201);
  });

  app.post("/trusted-invite", async (c) => {
    const phone = c.get("phone");
    const allowed = await isAllowed(planContext(ctx, c.req.header("X-Plainphone-Store")), phone.householdId, "trusted.add", { phoneId: phone.id });
    if (!allowed.ok) return c.json(planLimitBody(allowed), 402);
    const invite = await issueTrustedInvite(ctx, phone.id, { deviceHash: phone.deviceTokenHash });
    if (!invite) return c.json({ error: "this phone cannot invite a helper right now" }, 409);
    c.header("Cache-Control", "no-store");
    return c.json(invite, 201);
  });

  app.get("/approval-challenge", async (c) => {
    const phone = c.get("phone");
    if (phone.profile !== "self") throw new HTTPException(404, { message: "not found" });
    const rows = await ctx.db.select({ id: pendingChanges.id, op: pendingChanges.op,
      appLabel: sql<string | null>`coalesce(${phoneApps.label}, ${pendingChanges.op}->>'packageName')`,
    }).from(pendingChanges)
      .leftJoin(phoneApps, and(
        eq(phoneApps.phoneId, pendingChanges.phoneId),
        eq(phoneApps.packageName, sql`${pendingChanges.op}->>'packageName'`),
      ))
      .innerJoin(selfKeys, eq(selfKeys.phoneId, pendingChanges.phoneId))
      .where(and(
        eq(pendingChanges.phoneId, phone.id), eq(pendingChanges.status, "pending"),
        eq(pendingChanges.keyType, "trusted"), eq(selfKeys.keyType, "trusted"), isNotNull(selfKeys.trustedUserId),
      )).orderBy(pendingChanges.createdAt);
    c.header("Cache-Control", "no-store");
    const targets = rows.map((row) => ({ ...row, phoneId: phone.id, op: row.op as Op }));
    const state = await loadApprovalSummaries(ctx.db, targets);
    const bonusDate = approvalBonusDate(phone, ctx.now());
    return c.json({ changes: targets.map(({ id, op, appLabel }) => ({
      id, type: op.type, appLabel,
      summary: formatApprovalSummary(state, phone.id, op, { id, owner: true, bonusDate }),
    })) });
  });

  app.get("/approval-challenge/:changeId", async (c) => {
    const phone = c.get("phone");
    if (phone.profile !== "self") throw new HTTPException(404, { message: "not found" });
    const state = await phoneApprovalState(ctx, phone.id, param(c, "changeId"));
    if (!state) throw new HTTPException(404, { message: "not found" });
    c.header("Cache-Control", "no-store");
    return c.json({ state });
  });

  app.post("/approval-challenge", async (c) => {
    const phone = c.get("phone");
    const { changeId } = await body(c, z.object({ changeId: z.uuid() }));
    if (phone.profile !== "self") throw new HTTPException(404, { message: "not found" });
    const result = await ctx.db.transaction(async (tx) => {
      const [fresh] = await tx.select().from(phones).where(eq(phones.id, phone.id)).for("update");
      if (!fresh || fresh.deviceTokenHash !== phone.deviceTokenHash) return null;
      const [change] = await tx.select({
        id: pendingChanges.id, op: pendingChanges.op, helperId: selfKeys.trustedUserId,
        approvalFingerprintKey: pendingChanges.approvalFingerprintKey,
      }).from(pendingChanges)
        .innerJoin(selfKeys, eq(selfKeys.phoneId, pendingChanges.phoneId))
        .where(and(
          eq(pendingChanges.id, changeId), eq(pendingChanges.phoneId, phone.id),
          eq(pendingChanges.status, "pending"), eq(pendingChanges.keyType, "trusted"),
          eq(selfKeys.keyType, "trusted"), isNotNull(selfKeys.trustedUserId),
        ));
      if (!change?.helperId) return null;
      const op = change.op as Op;
      const state = await loadApprovalSummaries(tx, [{ phoneId: phone.id, op }]);
      const now = ctx.now();
      const options = { id: changeId, bonusDate: op.type === "timeLimit.bonus" ? approvalBonusDate(fresh, now) : undefined };
      const summary = formatApprovalSummary(state, phone.id, op, { ...options, owner: true });
      const revision = approvalRevision(change, state, phone.id, op, options.bonusDate);
      const challenge = issueApprovalChallenge(phone.id, changeId, now);
      await tx.update(pendingChanges).set({ approvalChallengeHash: approvalChallengeHash(challenge, change.helperId, revision) })
        .where(eq(pendingChanges.id, changeId));
      return { challenge, summary, url: `${ctx.cfg.PUBLIC_URL.replace(/\/$/, "")}/approvals#code=${challenge}` };
    });
    if (!result) throw new HTTPException(404, { message: "not found" });
    c.header("Cache-Control", "no-store");
    return c.json(result);
  });

  app.get("/setup-completion", (c) => {
    c.header("Cache-Control", "no-store");
    return c.json({ undoRemainingMs: setupUndoRemaining(c.get("phone"), ctx.now()) });
  });

  app.post("/setup-completion", async (c) => {
    const { elapsedMs, undoMinutes } = await body(c, z.object({
      elapsedMs: z.number().int().min(0).nullable(),
      undoMinutes: undoMinutesInput.optional(),
    }));
    const phone = c.get("phone");
    const remaining = await ctx.db.transaction(async (tx) => {
      const [fresh] = await tx.select().from(phones).where(eq(phones.id, phone.id)).for("update");
      if (!fresh || fresh.mode !== "light" || fresh.deviceTokenHash !== phone.deviceTokenHash) return 0;
      const now = ctx.now();
      if (fresh.setupCompletedAt) return setupUndoRemaining(fresh, now);
      if (elapsedMs === null) return 0;
      // First sync may be much later than local completion.
      const age = Math.min(elapsedMs, MAX_SETUP_COMPLETION_AGE_MS);
      const completedAt = new Date(Math.max(0, now.getTime() - age));
      const setupUndoMinutes = (fresh.profile === "self" ? undoMinutes : undefined) ??
        fresh.setupUndoMinutes ?? DEFAULT_SETUP_UNDO_MINUTES;
      const completion = { setupCompletedAt: completedAt, setupUndoMinutes };
      await tx.update(phones).set(completion).where(eq(phones.id, phone.id));
      return setupUndoRemaining({ ...fresh, ...completion }, now);
    });
    c.header("Cache-Control", "no-store");
    return c.json({ undoRemainingMs: remaining });
  });


  app.put("/apps", async (c) => {
    const phone = c.get("phone");
    const input = await body(
      c,
      z.object({
        apps: z
          .array(
            z.object({
              packageName,
              label: z.string().trim().min(1).max(100),
              core: z.boolean().default(false),
            }),
          )
          .max(1000),
      }),
    );
    const pack = starterPack(phone.timezone);
    await ctx.db.transaction(async (tx) => {
      await tx.select({ id: phones.id }).from(phones).where(eq(phones.id, phone.id)).for("update");
      // One statement per 500 apps, not one per app; a package listed twice counts once (the last one).
      const apps = [...new Map(input.apps.map((a) => [a.packageName, a])).values()];
      for (let from = 0; from < apps.length; from += 500) {
        await tx
          .insert(phoneApps)
          .values(apps.slice(from, from + 500).map((a) => ({
            phoneId: phone.id,
            packageName: a.packageName,
            label: a.label,
            core: a.core,
            // New apps are hidden unless the phone says they are core or they are in the starter pack.
            allowed: a.core || pack.has(a.packageName),
            installed: true,
            reportedAt: ctx.now(),
          })))
          .onConflictDoUpdate({
            target: [phoneApps.phoneId, phoneApps.packageName],
            set: { label: sql`excluded.label`, core: sql`excluded.core`, installed: true, reportedAt: ctx.now() },
          });
      }
      const names = input.apps.map((a) => a.packageName);
      await tx
        .update(phoneApps)
        .set({ installed: false })
        .where(
          and(eq(phoneApps.phoneId, phone.id), names.length ? notInArray(phoneApps.packageName, names) : undefined),
        );
    });
    return c.body(null, 204);
  });

  app.put("/location", async (c) => {
    const phoneId = c.get("phone").id;
    const input = await body(
      c,
      z.object({
        lat: z.number().min(-90).max(90),
        lon: z.number().min(-180).max(180),
        accuracyM: z.number().min(0).max(100_000).optional(),
        recordedAt: z.iso.datetime({ offset: true }),
        purpose: z.string().regex(/^(always|find:\d+|checkin:[0-9a-f-]{36})$/i).optional(),
      }),
    );
    const now = ctx.now();
    const { purpose } = input;
    const recordedAt = new Date(input.recordedAt);
    const values = { lat: input.lat, lon: input.lon, accuracyM: input.accuracyM ?? null, recordedAt, receivedAt: now };
    const result = await ctx.db.transaction(async (tx) => {
      const [phone] = await tx.select().from(phones).where(eq(phones.id, phoneId)).for("no key update");
      if (!phone || phone.locationMode === "off") {
        return { status: 409, error: "location is off for this phone" } as const;
      }
      const requestedAt = phone.locateRequestedAt;
      const [checkin] = purpose === undefined || purpose.startsWith("checkin:")
        ? await tx.select().from(safetyRequests).where(and(
            eq(safetyRequests.phoneId, phone.id),
            eq(safetyRequests.kind, "checkin"),
          ))
        : [];
      const taggedFind = requestedAt !== null && purpose === `find:${requestedAt.getTime()}` &&
        now.getTime() - requestedAt.getTime() < FIND_WINDOW_MS;
      const { forFind, forCheckin, always, clearFind } = purpose === undefined
        ? legacyUntaggedTargets(phone, checkin, now, recordedAt)
        : {
            forFind: taggedFind,
            forCheckin: checkin !== undefined && purpose === `checkin:${checkin.id}` &&
              checkinLocationDue(checkin, phone.locationMode, now),
            always: purpose === "always" && phone.locationMode === "always" &&
              phone.locationAlwaysUntil !== null && phone.locationAlwaysUntil > now,
            clearFind: taggedFind && recordedAt >= requestedAt,
          };
      if (!always && !forFind && !forCheckin) return { status: 409 } as const;
      if (recordedAt.getTime() > now.getTime() + 5 * 60_000) {
        return { status: 400, error: "recordedAt is in the future" } as const;
      }
      if (purpose !== undefined && forCheckin && checkin && recordedAt <= checkin.createdAt) {
        return { status: 400, error: "recordedAt must be after check-in creation" } as const;
      }
      if (purpose !== undefined && forCheckin && checkin && recordedAt < checkin.endsAt) {
        return { status: 400, error: "recordedAt must not be before the check-in deadline" } as const;
      }
      let staged = false;
      if (forCheckin && checkin && (purpose === undefined || recordedAt >= checkin.endsAt)) {
        // An answer or cancellation can still discard this fix before it becomes visible.
        const claimed = await tx
          .update(safetyRequests)
          .set({ pendingLocation: { ...values, recordedAt: recordedAt.toISOString(), receivedAt: now.toISOString() } })
          .where(and(
            eq(safetyRequests.id, checkin.id),
            isNull(safetyRequests.locatedAt),
            isNull(safetyRequests.pendingLocation),
            isNull(safetyRequests.answeredAt),
            isNull(safetyRequests.stoppedAt),
          ))
          .returning({ id: safetyRequests.id });
        staged = claimed.length > 0;
      }
      if (!always && !forFind && !staged) return { status: 409 } as const;
      if (clearFind && requestedAt !== null) {
        await tx
          .update(phones)
          .set({ locateRequestedAt: null })
          .where(and(eq(phones.id, phone.id), eq(phones.locateRequestedAt, requestedAt)));
      }
      if (always || forFind) await storeLatestLocation(tx, phone.id, values);
      return { status: 204, stored: always || forFind } as const;
    });
    if (result.status === 409) return c.json({ error: result.error ?? "no position was asked for" }, 409);
    if (result.status === 400) return c.json({ error: result.error }, 400);
    // A check-in's position waits for the sweeper (it may still be discarded), so only a stored one is news.
    if (result.stored) publishLive(ctx, { type: "location.updated", householdId: c.get("phone").householdId, phoneId });
    return c.body(null, 204);
  });

  // The phone reports what happened to a ring or an "Are you okay?" (docs/location.md).
  app.post("/safety/:rid", async (c) => {
    const phone = c.get("phone");
    const { event } = await body(c, z.object({ event: z.enum(["shown", "here", "ok", "call"]) }));
    const rid = z.uuid().safeParse(c.req.param("rid"));
    if (!rid.success) return c.json({ error: "not found" }, 404);
    const request = and(eq(safetyRequests.id, rid.data), eq(safetyRequests.phoneId, phone.id));
    const now = ctx.now();
    if (event === "shown") {
      const shown = await ctx.db
        .update(safetyRequests)
        .set({ shownAt: now })
        .where(and(request, isNull(safetyRequests.shownAt)))
        .returning({ id: safetyRequests.id });
      if (shown.length) {
        publishLive(ctx, { type: "safety.updated", householdId: phone.householdId, phoneId: phone.id });
        return c.body(null, 204);
      }
    } else {
      // Clear any unpublished fix in the same update that records the answer.
      const first = await ctx.db
        .update(safetyRequests)
        .set({ answeredAt: now, answer: event, pendingLocation: null, shownAt: sql`coalesce(${safetyRequests.shownAt}, ${now.toISOString()}::timestamptz)` })
        .where(and(request, eq(safetyRequests.kind, event === "here" ? "ring" : "checkin"), isNull(safetyRequests.answeredAt)))
        .returning({ stoppedAt: safetyRequests.stoppedAt });
      if (first.length) {
        if (!first[0]!.stoppedAt) await notifySafety(ctx, phone, event);
        return c.body(null, 204);
      }
    }
    const [req] = await ctx.db.select({ kind: safetyRequests.kind }).from(safetyRequests).where(request);
    if (!req) return c.json({ error: "not found" }, 404);
    if (event !== "shown" && (event === "here") !== (req.kind === "ring")) {
      return c.json({ error: `${event} does not answer a ${req.kind}` }, 400);
    }
    return c.body(null, 204);
  });

  app.put("/status", async (c) => {
    const phone = c.get("phone");
    const input = await body(
      c,
      z.object({
        appVersion: z.string().min(1).max(40),
        androidVersion: z.string().regex(/^\d{1,5}(?:\.\d{1,5}){0,3}$/).optional(),
        distribution: z.enum(DISTRIBUTIONS).optional(),
        appVersionCode: z.number().int().positive().optional(),
        update: z.object({
          state: z.enum(["upToDate", "available", "installing", "prompted", "refused", "failed"]),
          errorCode: z.enum(UPDATE_ERROR_CODES).optional(),
          detail: z.string().max(200).nullable(),
          checkedAt: z.iso.datetime({ offset: true }).nullable(),
          latestVersion: z.string().max(40).nullable(),
        }).optional(),
        batteryPct: z.number().int().min(0).max(100).nullable(),
        charging: z.boolean().nullable(),
        deviceOwner: z.boolean(),
        lockIntact: z.boolean(),
        maintenance: z.boolean(),
        pushProvider: z.enum(WAKE_PROVIDERS).optional(),
        failedPolicies: z.array(z.string().min(1).max(200)).max(50),
        liftedPolicies: z.array(z.object({ name: z.string().min(1).max(200), until: z.iso.datetime({ offset: true }) })).max(10).optional(),
        installOverrunSequence: z.number().int().positive().optional(),
        rulesEtag: z.string().max(100).nullable(),
        rulesReceiptConfirmed: z.boolean().optional(),
        webFilterActive: z.boolean().nullable().optional(),
        rulesAppliedAt: z.iso.datetime({ offset: true }).nullable(),
        dnsHost: z.string().max(253).nullable(),
        resetProtection: z.enum(["on", "off", "no-play-services", "failed"]).nullable().optional(),
        accountTypes: z.array(z.string().min(1).max(100)).max(20).nullable().optional(),
        callRoleActionNeeded: z.boolean().optional(),
        parallelAppsRemoved: z.boolean().optional(),
        parallelAppsRemovedId: z.uuid().optional(),
        lateGoogleAccountId: z.uuid().optional(),
        clockMovedId: z.uuid().optional(),
        mode: z.enum(["strong", "light"]).optional(),
        protections: protections.optional(),
        filterMethod: z.enum(FILTER_METHODS).optional(),
        filterWorking: z.boolean().optional(),
        filterIssue: z.enum(PRIVATE_DNS_ISSUES).optional(),
        timeUsed: z
          .record(limitTarget, z.number().int().min(0).max(1440))
          .refine((r) => Object.keys(r).length <= 200, "at most 200 entries")
          .optional(),
        appDataShared: z.boolean().optional(),
        callsAndTextsFiltered: z.boolean().optional(),
        // iPhones only (docs/ios/architecture.md, "Receipts and status").
        ios: iosStatusInput.optional(),
        appUpdates: z.object({
          id: z.string().min(1).max(64),
          trigger: z.enum(["night", "parent"]),
          openedAt: z.iso.datetime({ offset: true }).nullable(),
          closedAt: z.iso.datetime({ offset: true }).nullable(),
          updated: z.number().int().min(0).max(1000),
          caught: z.array(packageName).max(20),
          error: z.enum(["batteryExemption", "failed"]).optional(),
        }).optional(),
      }),
    );
    const appliedAt = input.rulesAppliedAt ? new Date(input.rulesAppliedAt) : null;
    // A light-mode phone (paired as light, or reporting light) is only intact when all six
    // light protections are on (fewer on the Play edition, see lightLock), no policy
    // failed and no maintenance unlock runs, whatever it says about lockIntact. The server only
    // ever makes this stricter.
    const p = input.protections;
    const iphone = phone.platform === "ios";
    // An iPhone has its own lock (Family Controls), not light mode's six protections.
    const light = !iphone && (phone.mode === "light" || input.mode === "light");
    // A lifted step that is overdue counts as failed, so the usual protection-lost alert fires.
    const overdue = applyOverdueLifted(input, ctx.now());
    const required = lightLock(input);
    const lockIntact = iphone ? iosLockIntact(input) :
      overdue.lockIntact &&
      (!light ||
        (p !== undefined &&
          required.every((k) => k === "vpn" && input.filterMethod === "privateDns"
            ? input.filterWorking === true : p[k] === true) && input.filterWorking !== false &&
          input.failedPolicies.length === 0 &&
          !input.maintenance));
    const { installOverrunSequence: sequence, parallelAppsRemoved, parallelAppsRemovedId,
      lateGoogleAccountId, clockMovedId, ...reportedStatus } = input;
    const status = { ...reportedStatus, lockIntact, failedPolicies: overdue.failedPolicies, rulesAppliedAt: appliedAt?.toISOString() ?? null };
    const reportsFilter = light && input.filterMethod !== undefined && input.filterWorking !== undefined;
    // Filter setup and inconclusive canaries should not mask losses of other light protections.
    const lockIntactWithoutFilter = reportsFilter
      ? !input.maintenance && required.every((k) => k === "vpn" || p?.[k] === true) &&
        overdue.failedPolicies.every((step) => LIGHT_FILTER_POLICIES.has(step))
      : undefined;
    const policy = input.failedPolicies.find(isInstallOverrun);
    const lost = await ctx.db.transaction(async (tx) => {
      // Serialize reports so retries keep the original expiry and only one report sees protection lost.
      const [prev] = await tx.select({
        status: phones.deviceStatus,
        attestation: phones.attestation,
        reportedAt: phones.statusReportedAt,
      }).from(phones).where(eq(phones.id, phone.id)).for("update");
      if (!prev) return null;
      const now = ctx.now();
      const previousOverrun = installOverrunFromStatus(prev.status, prev.reportedAt);
      const repeatedOverrun = policy && (sequence === undefined
        ? policy === previousOverrun?.policy && prev.status?.failedPolicies.includes(policy)
        : sequence === previousOverrun?.sequence);
      const installOverrun = policy && !repeatedOverrun
        ? { policy, sequence, receivedAt: now.toISOString() }
        : previousOverrun;
      const previousRemoval = parallelAppsRemovalFromStatus(prev.status, prev.reportedAt);
      const removalIsNew = parallelAppsRemovedId
        ? parallelAppsRemovedId !== previousRemoval?.id
        : parallelAppsRemoved && !previousRemoval;
      const parallelAppsRemovedNotice = removalIsNew
        ? { id: parallelAppsRemovedId, receivedAt: now.toISOString() }
        : previousRemoval;
      const previousLateAccount = prev.status?.lateGoogleAccountNotice;
      const lateGoogleAccountNotice = lateGoogleAccountId && lateGoogleAccountId !== previousLateAccount?.id
        ? { id: lateGoogleAccountId, receivedAt: now.toISOString() }
        : previousLateAccount;
      const previousClockMove = prev.status?.clockMovedNotice;
      const clockMovedNotice = clockMovedId && clockMovedId !== previousClockMove?.id
        ? { id: clockMovedId, receivedAt: now.toISOString() }
        : previousClockMove;
      // The first receipt is needed to detect an ahead phone clock even on later heartbeats.
      const previous = prev.status;
      const sameReceipt = previous?.rulesReceiptConfirmed === true &&
        previous?.rulesEtag === status.rulesEtag && previous?.rulesAppliedAt === status.rulesAppliedAt;
      const rulesReceiptReceivedAt = status.rulesReceiptConfirmed === true && status.rulesEtag && status.rulesAppliedAt
        ? (sameReceipt ? previous?.rulesReceiptReceivedAt ?? prev.reportedAt?.toISOString() : undefined) ?? now.toISOString()
        : undefined;
      const previousFilter = reportsFilter && prev.status?.filterMethod === input.filterMethod
        ? prev.status?.lastConfirmedFilterWorking ?? (prev.status?.filterWorking === true ? true : undefined)
        : undefined;
      const confirmedLoss = input.filterWorking === false && (input.filterMethod === "vpn" ||
        (input.filterMethod === "privateDns" &&
          (input.filterIssue === "off" || input.filterIssue === "automatic" || input.filterIssue === "wrongHost")));
      const lastConfirmedFilterWorking = !reportsFilter || input.maintenance ? previousFilter
        : input.filterWorking === true ? true : confirmedLoss ? false : previousFilter;
      await tx.update(phones).set({
        deviceStatus: {
          ...status, rulesReceiptReceivedAt, installOverrun, parallelAppsRemovedNotice, lateGoogleAccountNotice, clockMovedNotice,
          lastConfirmedFilterWorking, lockIntactWithoutFilter,
        },
        statusReportedAt: now,
      }).where(eq(phones.id, phone.id));
      await recordUsage(tx, phone, input.timeUsed, now);
      const filterLost = previousFilter === true && confirmedLoss && !input.maintenance;
      const lockLost = protectionLost(
        prev.status ? withAttestation({
          ...prev.status, lockIntact: prev.status.lockIntactWithoutFilter ?? prev.status.lockIntact,
        }, prev.attestation) : null,
        withAttestation({ ...status, lockIntact: lockIntactWithoutFilter ?? status.lockIntact }, prev.attestation),
      );
      return { reason: lockLost ?? (filterLost ? "lock" as const : null), filterLost, shown: statusVisiblyChanged(prev.status, status) };
    });
    if (lost?.shown) publishLive(ctx, { type: "phone.status", householdId: phone.householdId, phoneId: phone.id });
    if (lost?.reason) {
      const event = { type: "protection" as const, phoneId: phone.id, phoneName: phone.name, reason: lost.reason };
      await notifyHousehold(ctx, phone.id, event, { mailsAfterResponse: true });
      if (lost.filterLost && phone.profile === "self") {
        const household = ctx.db.select({ id: householdMembers.userId }).from(householdMembers)
          .where(eq(householdMembers.householdId, phone.householdId));
        const muted = ctx.db.select({ id: notificationMutes.userId }).from(notificationMutes)
          .where(eq(notificationMutes.phoneId, phone.id));
        const recipients = await ctx.db.select({ id: users.id, email: users.email, locale: users.locale })
          .from(selfKeys).innerJoin(users, eq(users.id, selfKeys.trustedUserId)).where(and(
            eq(selfKeys.phoneId, phone.id), eq(selfKeys.keyType, "trusted"),
            notInArray(selfKeys.trustedUserId, household), notInArray(selfKeys.trustedUserId, muted),
          ));
        await notifyAlertRecipients(ctx, recipients, { ...event, trusted: true }, { mailsAfterResponse: true });
      }
    }
    // New apps caught during an app update window become requests (docs/policies.md, "App updates").
    if (lost !== null) await recordAppUpdateWindow(ctx, phone, input.appUpdates);
    // A parent who answered "more time" from a notification hears when this report shows the phone applied it.
    await sendMoreTimeReceipts(ctx, phone.id);
    return c.body(null, 204);
  });

  // Requests from the person with the phone (spec 4 and 5). The phone shows the answers.
  app.post("/requests", async (c) => {
    const input = await body(
      c,
      z.discriminatedUnion("kind", [
        z.object({ kind: z.literal("app"), packageName }),
        z.object({ kind: z.literal("contact"), name: z.string().trim().min(1).max(60), number: phoneNumber }),
      ]),
    );
    try {
      const { request, created } = await createRequest(ctx, c.get("phone"), input);
      return c.json(requestJson(request), created ? 201 : 200);
    } catch (err) {
      if (err instanceof RequestError) return c.json({ error: err.message }, err.status);
      throw err;
    }
  });

  app.get("/requests", async (c) => c.json({ requests: await phoneRequestList(ctx, c.get("phone").id) }));

  // A parent next to the child approved a request on the phone with the parent PIN. The phone
  // checked the PIN; this is its report. The first answer wins, a repeat changes nothing.
  app.post("/requests/:rid/approve-on-phone", async (c) => {
    const rid = param(c, "rid");
    try {
      const { request, won } = await approveRequestOnPhone(ctx, c.get("phone"), rid);
      return c.json({ ...requestJson(request), won });
    } catch (err) {
      // Not an app or contact request: it may be a request for more time (docs/more-time.md).
      if (err instanceof RequestError && err.status === 404) {
        try {
          const more = await approveMoreTimeOnPhone(ctx, c.get("phone"), rid);
          if (more) return c.json({ ...moreTimeJson(more.request), won: more.won });
        } catch (moreErr) {
          if (moreErr instanceof MoreTimeError) return c.json({ error: moreErr.message }, moreErr.status);
          throw moreErr;
        }
      }
      if (err instanceof RequestError || err instanceof ChangeError) return c.json({ error: err.message }, err.status);
      throw err;
    }
  });

  // The phone opened an app with an emergency opening and reports it afterwards, maybe much later
  // (it works offline). The phone is the authority, so this never refuses: it records the opening
  // once per id and tells the trusted person.
  app.post("/emergency-openings", async (c) => {
    const report = await body(c, openingReport);
    await recordOpening(ctx, c.get("phone"), report);
    return c.body(null, 204);
  });

  app.put("/push-token", async (c) => {
    const { fcmToken = null, unifiedPushEndpoint = null } = await body(c, z.object({
      fcmToken: z.string().min(1).max(4096).nullable().optional(),
      unifiedPushEndpoint: z.string().min(1).max(2048).nullable().optional(),
    }));
    const phone = c.get("phone");
    if (fcmToken && (!ctx.push.fcmAvailable || phone.preferUnifiedPush)) {
      return c.json({ error: "FCM wakeups unavailable" }, 409);
    }
    if (unifiedPushEndpoint && (fcmToken || !ctx.push.acceptsEndpoint?.(unifiedPushEndpoint))) {
      return c.json({ error: "unsupported wakeup endpoint" }, 400);
    }
    if ((fcmToken || unifiedPushEndpoint) && !phone.pushWakeups) {
      return c.json({ error: "wakeups disabled" }, 409);
    }
    const validationKey = fcmToken ? fcmValidationKey(ctx.push) : null;
    const sameToken = fcmToken === phone.fcmToken;
    if (sameToken && validationKey === phone.fcmValidationKey &&
        unifiedPushEndpoint === phone.unifiedPushEndpoint) return c.body(null, 204);
    const unchanged = and(eq(phones.id, phone.id), eq(phones.pushWakeups, phone.pushWakeups),
      eq(phones.preferUnifiedPush, phone.preferUnifiedPush),
      phone.fcmToken === null ? isNull(phones.fcmToken) : eq(phones.fcmToken, phone.fcmToken),
      phone.fcmValidationKey === null ? isNull(phones.fcmValidationKey) : eq(phones.fcmValidationKey, phone.fcmValidationKey),
      phone.unifiedPushEndpoint === null ? isNull(phones.unifiedPushEndpoint) : eq(phones.unifiedPushEndpoint, phone.unifiedPushEndpoint));
    if (fcmToken && ctx.push.validateFcmToken) {
      const outcome = await ctx.push.validateFcmToken(fcmToken);
      if (outcome === "gone") {
        if (sameToken) await ctx.db.update(phones).set({ fcmToken: null, fcmValidationKey: null }).where(unchanged);
        return c.json({ error: "FCM token rejected" }, 422);
      }
      if (outcome !== "sent") return c.json({ error: "FCM validation unavailable" }, 503);
    }
    const updated = await ctx.db.update(phones)
      .set({ fcmToken, fcmValidationKey: validationKey, unifiedPushEndpoint })
      .where(unchanged)
      .returning({ id: phones.id });
    if (!updated.length) return c.json({ error: "wakeups changed" }, 409);
    return c.body(null, 204);
  });

  return app;
}
