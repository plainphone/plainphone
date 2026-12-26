// SPDX-License-Identifier: Apache-2.0
import { eq } from "drizzle-orm";
import { households, selfKeys } from "../src/db/schema.js";
import { expect, it } from "vitest";
import { enableBilling, RTDN_TOKEN } from "./billing-helpers.js";
import { Client, pairPhone, signIn, useHarness } from "./harness.js";

const h = useHarness();
const native = { "X-Plainphone-Store": "revenuecat" };

it("shares only authenticated Plus events across the household and keeps web free", async () => {
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN });
  const parent = await signIn(h, "parent@example.org");
  const hid = (await parent.get("/api/me")).json.households[0].id;
  const { device } = await pairPhone(h, parent, { name: "One" });
  const url = `/api/households/${hid}/plan`;
  const plan = async () => (await parent.get(url, native)).json;
  const now = h.clock.now.getTime();
  const post = (id: string, extra = {}, token = RTDN_TOKEN) => h.app.request("/api/billing/revenuecat/webhook", {
    method: "POST", headers: { authorization: `Bearer ${token}`, "content-type": "application/json" },
    body: JSON.stringify({ event: {
      id, type: "INITIAL_PURCHASE", environment: "PRODUCTION", app_user_id: hid, app_id: "app1",
      original_transaction_id: "order", entitlement_ids: ["plus"], product_id: "plus_household:monthly",
      event_timestamp_ms: now, expiration_at_ms: now + 86400000, ...extra,
    } }),
  });
  expect((await post("1", {}, "wrong")).status).toBe(401);
  expect((await post("sandbox", { environment: "SANDBOX" })).status).toBe(200);
  await post("other", { entitlement_ids: ["something_else"] });
  expect(await plan()).toMatchObject({ plan: "free", revenueCat: true });
  expect((await parent.get(url)).json.plan).toBe("unlimited");
  const addPhone = (headers = {}) => parent.call("POST", "/api/phones/enroll", { name: "Two", profile: "child" }, headers);
  expect((await addPhone(native)).status).toBe(402);
  expect((await addPhone()).status).toBe(201);
  expect((await post("1")).status).toBe(200);
  expect(await plan()).toMatchObject({ plan: "plus", source: "revenuecat" });
  expect((await addPhone(native)).status).toBe(201);
  expect((await device.get("/api/device/billing")).json).toMatchObject({ plan: "plus", accountId: hid });
  await post("2", { type: "CANCELLATION", event_timestamp_ms: now + 1 });
  expect((await plan()).plan).toBe("plus");
  await post("3", { type: "EXPIRATION", event_timestamp_ms: now + 3 });
  await post("4", { type: "RENEWAL", event_timestamp_ms: now + 2 });
  await post("1", { event_timestamp_ms: now + 4 });
  expect((await plan()).plan).toBe("free");
  await post("5", { type: "RENEWAL", product_id: "plainphone_plus_yearly", event_timestamp_ms: now + 5 });
  expect((await plan()).plan).toBe("plus");
  h.clock.advance(86400001);
  expect((await plan()).plan).toBe("free");
});

it("keeps the master switch and household cutoff authoritative", async () => {
  const secret = { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN };
  enableBilling(h, { ...secret, BILLING_ENABLED: "false" });
  expect((await h.app.request("/api/billing/revenuecat/webhook", { method: "POST" })).status).toBe(404);
  enableBilling(h, { ...secret, BILLING_GRANDFATHER_BEFORE: "2099-01-01T00:00:00Z" });
  const parent = await signIn(h, "early@example.org");
  const hid = (await parent.get("/api/me")).json.households[0].id;
  expect((await parent.get(`/api/households/${hid}/plan`, native)).json.plan).toBe("grandfathered");
  expect((await parent.post(`/api/households/${hid}/plan/checkout`)).status).toBe(404);
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: "short" });
  expect(h.ctx.cfg.BILLING_ENABLED).toBe(false);
});

it.each([[0, false], [1, false], [0, true], [1, true]])(
  "keeps grace through billing cancellation (offset %i, reversed %s)", async (offset, reversed) => {
    enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN });
    const parent = await signIn(h, "grace@example.org");
    const hid = (await parent.get("/api/me")).json.households[0].id;
    const plan = async () => (await parent.get(`/api/households/${hid}/plan`, native)).json;
    const now = h.clock.now.getTime();
    const send = async (type: string, delta: number, extra = {}) => {
      const result = await h.app.request("/api/billing/revenuecat/webhook", {
        method: "POST", headers: { authorization: `Bearer ${RTDN_TOKEN}`, "content-type": "application/json" },
        body: JSON.stringify({ event: {
          id: type, type, environment: "PRODUCTION", app_user_id: hid, app_id: "app1",
          original_transaction_id: "order", entitlement_ids: ["plus"], product_id: "plus_household:monthly",
          event_timestamp_ms: now + delta, expiration_at_ms: now - 1, ...extra,
        } }),
      });
      expect(result.status).toBe(200);
    };
    const issue = () => send("BILLING_ISSUE", 0, { grace_period_expiration_at_ms: now + 60000 });
    const cancel = () => send("CANCELLATION", Number(offset), { cancel_reason: "BILLING_ERROR" });
    for (const event of reversed ? [cancel, issue] : [issue, cancel]) await event();
    expect(await plan()).toMatchObject({ plan: "plus", until: new Date(now + 60000).toISOString() });
    await send("EXPIRATION", 2);
    expect((await plan()).plan).toBe("free");
    await send("RENEWAL", 3, { expiration_at_ms: now + 120000 });
    expect(await plan()).toMatchObject({ plan: "plus", until: new Date(now + 120000).toISOString() });
  },
);

it("limits device helper invitations only for participating store installations", async () => {
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN, BILLING_FREE_TRUSTED: "0" });
  const parent = await signIn(h, "helper@example.org");
  const { device } = await pairPhone(h, parent, { name: "One", profile: "self" });
  await h.ctx.db.update(selfKeys).set({ keyType: "trusted" });
  const path = "/api/device/trusted-invite";
  const invite = () => device.call("POST", path, {}, native);
  expect(await invite()).toMatchObject({ status: 402, json: { limit: "trusted", max: 0 } });
  expect((await device.post(path)).status).toBe(201);
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN, BILLING_FREE_TRUSTED: "0", BILLING_GRANDFATHER_BEFORE: "2099-01-01T00:00:00Z" });
  expect((await invite()).status).toBe(201);
});

it("stops telling a waiting phone about the limit once the household has a paid plan", async () => {
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN });
  const parent = await signIn(h, "waiting@example.org");
  const hid = (await parent.get("/api/me")).json.households[0].id;
  await pairPhone(h, parent, { name: "One" });
  const device = new Client(h);
  const { pairingId, pollSecret, code } = (await device.post("/api/device/pairings", { mode: "light" })).json;
  const poll = async () => (await device.get(`/api/device/pairings/${pairingId}`, { "x-poll-secret": pollSecret })).json;
  expect((await parent.call("POST", "/api/phones/claim", { code, name: "Two", profile: "child" }, native)).status).toBe(402);
  expect(await poll()).toMatchObject({ reason: "plan_limit" });
  await h.ctx.db.update(households).set({ plan: "plus", planSource: "manual" }).where(eq(households.id, hid));
  expect(await poll()).toEqual({ status: "waiting" });
});

it("gives the same plan for the planned Familie products, each only with its own entitlement", async () => {
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN });
  const parent = await signIn(h, "names@example.org");
  const hid = (await parent.get("/api/me")).json.households[0].id;
  const plan = async () => (await parent.get(`/api/households/${hid}/plan`, native)).json.plan;
  let clock = h.clock.now.getTime();
  const send = (type: string, entitlement: string, product: string) => h.app.request("/api/billing/revenuecat/webhook", {
    method: "POST", headers: { authorization: `Bearer ${RTDN_TOKEN}`, "content-type": "application/json" },
    body: JSON.stringify({ event: {
      id: `${++clock}`, type, environment: "PRODUCTION", app_user_id: hid, app_id: "app1",
      original_transaction_id: "order", entitlement_ids: [entitlement], product_id: product,
      event_timestamp_ms: clock, expiration_at_ms: clock + 86_400_000,
    } }),
  });
  for (const [entitlement, product] of [["plus", "familie:monthly"], ["familie", "plus_household:monthly"], ["plus", "toString"]] as const) {
    expect((await send("INITIAL_PURCHASE", entitlement, product)).status).toBe(200);
    expect(await plan(), `${entitlement} ${product}`).toBe("free");
  }
  for (const [entitlement, product] of [
    ["plus", "plus_household:monthly"], ["plus", "plus_household:yearly"],
    ["plus", "plainphone_plus_monthly"], ["plus", "plainphone_plus_yearly"],
    ["familie", "familie:monthly"], ["familie", "familie:yearly"],
    ["familie", "plainphone_familie_monthly"], ["familie", "plainphone_familie_yearly"],
  ] as const) {
    await send("RENEWAL", entitlement, product);
    expect(await plan(), product).toBe("plus");
    await send("EXPIRATION", entitlement, product);
    expect(await plan(), product).toBe("free");
  }
});
