// SPDX-License-Identifier: Apache-2.0
import { readFile } from "node:fs/promises";
import { eq, sql } from "drizzle-orm";
import { afterEach, describe, expect, it, vi } from "vitest";
import { phones } from "../src/db/schema.js";
import { HttpDnsProvider } from "../src/providers/dns.js";
import { markUnconfirmedDnsDirty } from "../src/services/dns.js";
import { sweep } from "../src/services/sweeper.js";
import { Client, pairPhone, signIn, useHarness } from "./harness.js";

const h = useHarness();

const report = (over: Record<string, unknown> = {}) => ({
  appVersion: "0.4.0",
  batteryPct: 64,
  charging: true,
  deviceOwner: true,
  lockIntact: true,
  maintenance: false,
  failedPolicies: [] as string[],
  rulesEtag: '"abc123"',
  rulesAppliedAt: "2026-11-16T11:59:00Z",
  dnsHost: "k3m2x7q9p4r8t6w2y5z3.dns.plainphone.org",
  ...over,
});

describe("rule confirmations", () => {
  it("only confirms the current ETag, including edits to the filter's domain list", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    const initial = await device.get("/api/device/rules");
    const firstEtag = initial.headers.get("etag");
    const appliedAt = h.clock.now.toISOString();
    expect(initial.json).toMatchObject({ changeReceiptsEnabled: true, healthBoardEnabled: true });
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBeNull();
    await device.put("/api/device/status", report({ rulesEtag: firstEtag, rulesAppliedAt: appliedAt }));
    expect((await parent.get(path)).json.ruleReceipt).toMatchObject({ appliedAt: null, needsUpdate: true });
    await device.put("/api/device/status", report({
      rulesEtag: firstEtag, rulesAppliedAt: appliedAt, rulesReceiptConfirmed: true,
    }));
    expect((await parent.get(path)).json.ruleReceipt).toMatchObject({ appliedAt, needsUpdate: false });

    expect((await parent.post(`${path}/dns/block`, { domain: "example.org" })).status).toBe(200);
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBeNull();
    const updated = await device.get("/api/device/rules", { "if-none-match": firstEtag! });
    expect(updated.status).toBe(200);
    const confirmedAt = h.clock.now.toISOString();
    const skewedTime = new Date(h.clock.now.getTime() + 10 * 60_000).toISOString();
    const secondEtag = updated.headers.get("etag");
    expect(secondEtag).not.toBe(firstEtag);

    await device.put("/api/device/status", report({
      rulesEtag: secondEtag, rulesAppliedAt: appliedAt, rulesReceiptConfirmed: false,
    }));
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBeNull();
    await device.put("/api/device/status", report({
      rulesEtag: secondEtag, rulesAppliedAt: skewedTime, rulesReceiptConfirmed: true, webFilterActive: false,
    }));
    h.clock.now = new Date(h.clock.now.getTime() + 15 * 60_000);
    await device.put("/api/device/status", report({
      rulesEtag: secondEtag, rulesAppliedAt: skewedTime, rulesReceiptConfirmed: true, webFilterActive: false,
    }));
    expect((await parent.get(path)).json).toMatchObject({
      ruleReceipt: { appliedAt: skewedTime, confirmedAt },
      status: { webFilterActive: false },
    });
  });

  it("requires a fresh receipt after a domain edit is undone offline", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    const firstEtag = (await device.get("/api/device/rules")).headers.get("etag")!;
    const acknowledge = (etag: string) => device.put("/api/device/status", report({
      rulesEtag: etag, rulesAppliedAt: h.clock.now.toISOString(), rulesReceiptConfirmed: true,
    }));
    await acknowledge(firstEtag);
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBe(h.clock.now.toISOString());

    h.clock.now = new Date(h.clock.now.getTime() + 60 * 60_000);
    expect((await parent.post(`${path}/dns/block`, { domain: "example.org" })).status).toBe(200);
    expect((await parent.del(`${path}/dns/block/example.org`)).status).toBe(200);
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBeNull();

    const changed = await device.get("/api/device/rules", { "if-none-match": firstEtag });
    expect(changed.status).toBe(200);
    await acknowledge(changed.headers.get("etag")!);
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBe(h.clock.now.toISOString());
  });

  it("waits for the resolver on DNS edits and confirms a later bedtime during the outage", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    const acknowledgeCurrent = async () => {
      const rules = await device.get("/api/device/rules");
      await device.put("/api/device/status", report({
        rulesEtag: rules.headers.get("etag"), rulesAppliedAt: h.clock.now.toISOString(), rulesReceiptConfirmed: true,
      }));
    };
    h.dns.failNext = 1;
    expect((await parent.post(`${path}/dns/block`, { domain: "example.org" })).status).toBe(200);
    await acknowledgeCurrent();
    expect((await parent.get(path)).json).toMatchObject({ dnsSynced: false, ruleReceipt: { appliedAt: null } });

    expect((await parent.post(`${path}/schedules`, {
      kind: "bedtime", days: [1, 2, 3, 4, 5, 6, 7], startMinute: 1260, endMinute: 420, allowedPackages: [],
    })).status).toBe(200);
    await acknowledgeCurrent();
    const receipt = { appliedAt: h.clock.now.toISOString() };
    expect((await parent.get(path)).json).toMatchObject({ dnsSynced: false, ruleReceipt: receipt });
    await sweep(h.ctx);
    expect((await parent.get(path)).json).toMatchObject({ dnsSynced: true, ruleReceipt: receipt });
  });

  it("wakes a phone that confirmed the waiting state when the resolver retry succeeds", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    expect((await parent.patch(path, { pushWakeups: true })).status).toBe(200);
    await device.put("/api/device/push-token", { fcmToken: "dns-wake" });
    h.dns.failNext = 1;
    expect((await parent.post(`${path}/dns/block`, { domain: "example.org" })).status).toBe(200);
    const waiting = (await device.get("/api/device/rules")).headers.get("etag")!;
    await device.put("/api/device/status", report({
      rulesEtag: waiting, rulesAppliedAt: h.clock.now.toISOString(), rulesReceiptConfirmed: true,
    }));
    h.push.sent.length = 0;
    await sweep(h.ctx);
    expect(h.push.sent).toEqual([{ token: "dns-wake", reason: "rules" }]);
    // The retry changed the ETag, and the phone has not confirmed the new one yet.
    expect((await parent.get(path)).json).toMatchObject({ dnsSynced: true, ruleReceipt: { appliedAt: null } });
    const final = (await device.get("/api/device/rules", { "if-none-match": waiting })).headers.get("etag")!;
    expect(final).not.toBe(waiting);
    await device.put("/api/device/status", report({
      rulesEtag: final, rulesAppliedAt: h.clock.now.toISOString(), rulesReceiptConfirmed: true,
    }));
    expect((await parent.get(path)).json.ruleReceipt.appliedAt).toBe(h.clock.now.toISOString());
  });

  it("syncs both per-phone preferences without changing the other phone", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const second = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    expect((await parent.patch(path, { pushWakeups: true })).status).toBe(200);
    await device.put("/api/device/push-token", { fcmToken: "pref-test" });
    h.push.sent.length = 0;
    expect((await parent.patch(path, { changeReceiptsEnabled: false })).json).toMatchObject({
      changeReceiptsEnabled: false, healthBoardEnabled: true, ruleReceipt: null,
    });
    expect((await parent.patch(path, { healthBoardEnabled: false })).json).toMatchObject({
      changeReceiptsEnabled: false, healthBoardEnabled: false,
    });
    expect(h.push.sent).toEqual([{ token: "pref-test", reason: "rules" }, { token: "pref-test", reason: "rules" }]);
    expect((await device.get("/api/device/rules")).json).toMatchObject({
      changeReceiptsEnabled: false, healthBoardEnabled: false,
    });
    expect((await second.device.get("/api/device/rules")).json).toMatchObject({
      changeReceiptsEnabled: true, healthBoardEnabled: true,
    });
    expect((await parent.patch(path, { changeReceiptsEnabled: true, healthBoardEnabled: true })).json).toMatchObject({
      changeReceiptsEnabled: true, healthBoardEnabled: true,
    });
  });
});

describe("phone update requests", () => {
  it("delivers a parent request in the rules and returns the phone's outcome", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    const outsider = await signIn(h, "outsider@example.org");
    expect((await outsider.post(`${path}/update`)).status).toBe(404);
    const before = await device.get("/api/device/rules");
    const waiting = device.get("/api/device/update-request?after=0");
    expect(before.json.update.requestedAt).toBeNull();
    expect((await parent.patch(path, { pushWakeups: true })).status).toBe(200);
    await device.put("/api/device/push-token", { fcmToken: "update-test" });
    expect((await parent.post(`${path}/update`)).status).toBe(202);
    expect(h.push.sent).toEqual([{ token: "update-test", reason: "update" }]);
    expect(await waiting).toMatchObject({ status: 200, json: { requestedAtMs: h.clock.now.getTime() } });
    const rules = await device.get("/api/device/rules", { "if-none-match": before.headers.get("etag")! });
    expect(rules.status).toBe(200);
    expect(rules.json.update.requestedAt).toBe(h.clock.now.toISOString());
    const update = {
      state: "failed",
      detail: "download interrupted",
      checkedAt: h.clock.now.toISOString(),
      latestVersion: "0.4.1",
    };
    expect((await device.put("/api/device/status", report({ appVersionCode: 42, update }))).status).toBe(204);
    expect((await parent.get(path)).json.status).toMatchObject({ appVersion: "0.4.0", appVersionCode: 42, update });

    const codedUpdate = { ...update, errorCode: "network" };
    expect((await device.put("/api/device/status", report({ appVersionCode: 42, update: codedUpdate }))).status).toBe(204);
    expect((await parent.get(path)).json.status.update).toEqual(codedUpdate);
  });

  it("refuses an update request for a Play phone, which Google Play updates", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    expect((await device.put("/api/device/status", report({ distribution: "play" }))).status).toBe(204);
    const refused = await parent.post(`${path}/update`);
    expect(refused.status).toBe(409);
    expect(refused.json.error).toBe("a Play phone is updated by Google Play");
    expect((await device.get("/api/device/rules")).json.update.requestedAt).toBeNull();
    expect((await device.put("/api/device/status", report({ distribution: "github" }))).status).toBe(204);
    expect((await parent.post(`${path}/update`)).status).toBe(202);
  });
});

it("hides an install overrun from an old status snapshot", async () => {
  const parent = await signIn(h, "parent@example.org");
  const { phoneId, device } = await pairPhone(h, parent);
  const failedPolicies = ["install window overran: 45s", "another policy failed"];
  expect((await device.put("/api/device/status", report({ failedPolicies }))).status).toBe(204);
  const path = `/api/phones/${phoneId}`;
  expect((await parent.get(path)).json.status.failedPolicies).toEqual(failedPolicies);
  await h.ctx.db.update(phones)
    .set({
      deviceStatus: report({ failedPolicies }),
      statusReportedAt: new Date(h.clock.now.getTime() - 7 * 24 * 60 * 60_000),
    })
    .where(eq(phones.id, phoneId));
  expect((await parent.get(path)).json.status.failedPolicies).toEqual(["another policy failed"]);
});

it("keeps the acknowledged install overrun through later reports until its original expiry", async () => {
  const parent = await signIn(h, "parent@example.org");
  const { phoneId, device } = await pairPhone(h, parent);
  const path = `/api/phones/${phoneId}`;
  const notice = "install window overran: 45s";
  const firstReport = h.clock.now.getTime();
  expect((await device.put("/api/device/status", report({ failedPolicies: [notice] }))).status).toBe(204);
  h.clock.now = new Date(firstReport + 6 * 24 * 60 * 60_000);
  expect((await device.put("/api/device/status", report({ failedPolicies: [notice] }))).status).toBe(204);
  expect((await device.put("/api/device/status", report({ failedPolicies: ["another policy failed"] }))).status).toBe(204);
  const { status } = (await parent.get(path)).json;
  expect(status.failedPolicies).toEqual([notice, "another policy failed"]);
  expect(status.reportedAt).toBe(h.clock.now.toISOString());
  h.clock.now = new Date(firstReport + 7 * 24 * 60 * 60_000);
  expect((await parent.get(path)).json.status.failedPolicies).toEqual(["another policy failed"]);
});

it("keeps the install overrun when a negative attestation adds a failure", async () => {
  const parent = await signIn(h, "parent@example.org");
  const { phoneId, device } = await pairPhone(h, parent);
  const notice = "install window overran: 45s";
  const failedPolicies = Array.from({ length: 49 }, (_, index) => `failed step ${index}`);
  expect((await device.put("/api/device/status", report({ failedPolicies: [notice] }))).status).toBe(204);
  expect((await device.put("/api/device/status", report({ failedPolicies }))).status).toBe(204);
  await h.ctx.db.update(phones).set({
    attestation: {
      state: "unlocked", deviceLocked: false, verifiedBootState: "unverified",
      securityLevel: "tee", revocationChecked: true, osPatchLevel: null,
    },
  }).where(eq(phones.id, phoneId));

  const { status } = (await parent.get(`/api/phones/${phoneId}`)).json;
  expect(status.lockIntact).toBe(false);
  expect(status.failedPolicies).toEqual([notice, ...failedPolicies, "hardware attestation: unlocked"]);
});

it("reserves a slot for the install overrun when a later report lists 50 failures", async () => {
  const parent = await signIn(h, "parent@example.org");
  const { phoneId, device } = await pairPhone(h, parent);
  const notice = "install window overran: 45s";
  const failedPolicies = Array.from({ length: 50 }, (_, index) => `failed step ${index}`);
  expect((await device.put("/api/device/status", report({ failedPolicies: [notice] }))).status).toBe(204);
  expect((await device.put("/api/device/status", report({ failedPolicies }))).status).toBe(204);
  const shown = (await parent.get(`/api/phones/${phoneId}`)).json.status.failedPolicies;
  expect(shown).toEqual([notice, ...failedPolicies.slice(0, 49)]);
});

it("gives equal-duration overruns separate expiries without extending retries", async () => {
  const parent = await signIn(h, "parent@example.org");
  const { phoneId, device } = await pairPhone(h, parent);
  const path = `/api/phones/${phoneId}`;
  const failedPolicies = ["install window overran: 45s"];
  const day = 24 * 60 * 60_000;
  const firstReport = h.clock.now.getTime();
  expect((await device.put("/api/device/status", report({ failedPolicies, installOverrunSequence: 1 }))).status).toBe(204);
  h.clock.now = new Date(firstReport + 6 * day);
  expect((await device.put("/api/device/status", report({ failedPolicies, installOverrunSequence: 2 }))).status).toBe(204);
  h.clock.now = new Date(firstReport + 7 * day);
  expect((await parent.get(path)).json.status.failedPolicies).toEqual(failedPolicies);
  expect((await device.put("/api/device/status", report())).status).toBe(204);
  expect((await device.put("/api/device/status", report({ failedPolicies, installOverrunSequence: 2 }))).status).toBe(204);
  h.clock.now = new Date(firstReport + 13 * day);
  expect((await parent.get(path)).json.status.failedPolicies).toEqual([]);
});

describe("DNS readiness", () => {
  function useHttpDns() {
    h.ctx.cfg.DNS_PROVIDER = "http";
    h.ctx.cfg.DNS_API_URL = "https://resolver.example.test";
    h.ctx.dns = new HttpDnsProvider(h.ctx.cfg.DNS_API_URL, "test-token");
    return vi.spyOn(globalThis, "fetch").mockImplementation(async () => new Response(null, { status: 204 }));
  }

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it("keeps the phone's ClientID out of the server log when the DNS service fails", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId } = await pairPhone(h, parent);
    const [row] = await h.ctx.db.select({ clientId: phones.dnsClientId }).from(phones).where(eq(phones.id, phoneId));
    const request = useHttpDns();
    const log = vi.spyOn(console, "error").mockImplementation(() => undefined);
    request.mockResolvedValue(new Response(null, { status: 503 }));
    await sweep(h.ctx);
    expect(log.mock.calls.length).toBeGreaterThan(0);
    expect(JSON.stringify(log.mock.calls)).not.toContain(row!.clientId);
    // The status code stays: it is what makes the line useful.
    expect(JSON.stringify(log.mock.calls)).toContain("503");
  });

  it("provisions a clean mock-confirmed phone after switching to HTTP", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}/dns`;
    expect((await parent.get(path)).json.synced).toBe(true);
    const request = useHttpDns();

    expect((await parent.get(path)).json.host).toBeNull();
    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    await sweep(h.ctx);
    expect(request).toHaveBeenCalledTimes(1);
    expect((await parent.get(path)).json).toMatchObject({ host: null, synced: false });
    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(false);

    request.mockResolvedValueOnce(new Response(null, { status: 404 }));
    await sweep(h.ctx);
    expect(request).toHaveBeenCalledTimes(3);
    expect(request.mock.calls[2]?.[1]?.method).toBe("POST");
    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(true);
    expect((await parent.get(path)).json).toMatchObject({
      host: (await device.get("/api/device/rules")).json.dns.host,
      synced: true,
    });
  });

  it.each(["DNS_API_URL", "DNS_HOST_SUFFIX"] as const)(
    "reprovisions a clean HTTP-confirmed phone when %s changes",
    async (setting) => {
      const request = useHttpDns();
      const parent = await signIn(h, "parent@example.org");
      const { phoneId, device } = await pairPhone(h, parent);
      const path = `/api/phones/${phoneId}/dns`;
      const before = (await parent.get(path)).json;
      expect(before.host).toBeTruthy();

      h.ctx.cfg[setting] = setting === "DNS_API_URL" ? "https://new-resolver.example.test" : "dot.example.test";
      h.ctx.dns = new HttpDnsProvider(h.ctx.cfg.DNS_API_URL!, "test-token");
      request.mockClear();

      expect((await parent.get(path)).json.host).toBeNull();
      expect((await device.get("/api/device/rules")).json.dns.ready).toBe(true);
      await markUnconfirmedDnsDirty(h.ctx);
      expect((await parent.get(path)).json.synced).toBe(false);

      await sweep(h.ctx);
      expect(request).toHaveBeenCalledTimes(1);
      expect(String(request.mock.calls[0]?.[0])).toContain(h.ctx.cfg.DNS_API_URL);
      const { dns } = (await device.get("/api/device/rules")).json;
      expect(dns.ready).toBe(true);
      expect(dns.host).toBe(`${before.host.split(".")[0]}.${h.ctx.cfg.DNS_HOST_SUFFIX}`);
      expect((await parent.get(path)).json).toMatchObject({ host: dns.host, synced: true });
    },
  );

  it("hides the dashboard host when the mock provider accepts the profile", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);

    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(true);
    expect((await parent.get(`/api/phones/${phoneId}`)).json).toMatchObject({
      dnsConfigured: false,
      dnsReady: false,
    });
    expect(h.dns.clients.size).toBe(1);
    const response = await parent.get(`/api/phones/${phoneId}/dns`);
    expect(response.status).toBe(200);
    expect(response.json.host).toBeNull();
  });

  it.each([null, "http"])("marks legacy confirmation %s dirty at startup", async (tag) => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}/dns`;
    await h.ctx.db.update(phones).set({ dnsConfirmedProvider: tag }).where(eq(phones.id, phoneId));
    const request = useHttpDns();

    await markUnconfirmedDnsDirty(h.ctx);
    expect((await parent.get(path)).json).toMatchObject({ host: null, synced: false });
    await sweep(h.ctx);
    expect(request).toHaveBeenCalledTimes(1);
    expect((await parent.get(path)).json.host).toMatch(/\.dns\.plainphone\.org$/);
  });

  it("preserves DNS on every confirmed phone across migration 0015 and a retry", async () => {
    const request = useHttpDns();
    const parent = await signIn(h, "parent@example.org");
    const existing: { phoneId: string; device: Client; dns: { host: string; ready: boolean } }[] = [];
    for (const name of ["Alma", "Bo"]) {
      const { phoneId, device } = await pairPhone(h, parent, { name });
      const { dns } = (await device.get("/api/device/rules")).json;
      expect(dns.ready).toBe(true);
      existing.push({ phoneId, device, dns });
    }

    const migration = await readFile(new URL("../drizzle/0015_dns_confirmation_provider.sql", import.meta.url), "utf8");
    await h.ctx.db.transaction(async (tx) => {
      await tx.execute(sql`alter table phones drop column dns_confirmed_provider`);
      await tx.execute(sql.raw(migration));
    });

    const originalClientUrls = request.mock.calls.map(([url]) => String(url));
    request.mockClear();
    const expectLegacyRules = async () => {
      for (const { device, dns } of existing) {
        expect((await device.get("/api/device/rules")).json.dns).toEqual(dns);
      }
    };
    await expectLegacyRules();
    await markUnconfirmedDnsDirty(h.ctx);
    expect(request).not.toHaveBeenCalled();
    for (const { phoneId } of existing) {
      expect((await parent.get(`/api/phones/${phoneId}/dns`)).json)
        .toMatchObject({ host: null, synced: false });
    }
    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    await sweep(h.ctx);
    await expectLegacyRules();
    // One client failed to update. Both keep their rules while that client retries.
    const rows = await h.ctx.db.select().from(phones);
    expect(rows.filter((row) => row.dnsConfirmedProvider === null)).toHaveLength(1);
    for (const row of rows) {
      const path = `/api/phones/${row.id}/dns`;
      if (row.dnsConfirmedProvider === null) {
        expect(row.dnsConfirmedAt).toEqual(h.clock.now);
        expect((await parent.get(path)).json).toMatchObject({ host: null, synced: false });
      }
    }

    await sweep(h.ctx);
    await expectLegacyRules();
    expect(request.mock.calls.map(([, init]) => init?.method)).toEqual(["PATCH", "PATCH", "PATCH"]);
    expect(new Set(request.mock.calls.map(([url]) => String(url)))).toEqual(new Set(originalClientUrls));
    for (const { phoneId, dns } of existing) {
      expect(await h.ctx.db.query.phones.findFirst({ where: eq(phones.id, phoneId) }))
        .toMatchObject({ dnsConfirmedProvider: expect.stringMatching(/^http:/), dnsDirty: false });
      expect((await parent.get(`/api/phones/${phoneId}/dns`)).json)
        .toMatchObject({ host: dns.host, synced: true });
    }
  });

  it("returns the configured DoT host only to household members after provisioning", async () => {
    const request = useHttpDns();
    const parent = await signIn(h, "parent@example.org");
    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}/dns`;

    expect((await parent.get(path)).json.host).toBeNull();
    await sweep(h.ctx);
    const ready = await parent.get(path);
    expect(ready.status).toBe(200);
    expect(ready.json.host).toBe((await device.get("/api/device/rules")).json.dns.host);
    expect(ready.headers.get("cache-control")).toBe("no-store");

    const outsider = await signIn(h, "outsider@example.org");
    expect((await outsider.get(path)).status).toBe(404);
    expect((await new Client(h).get(path)).status).toBe(401);
  });

  it("keeps the real confirmation after a transient sync failure", async () => {
    const request = useHttpDns();
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}/dns`;
    const { host } = (await parent.get(path)).json;
    expect(host).toMatch(/\.dns\.plainphone\.org$/);

    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    await parent.put(`${path}/categories/games`, { blocked: false });
    expect((await parent.get(path)).json).toMatchObject({ host, synced: false });
    expect((await device.get("/api/device/rules")).json.dns).toMatchObject({ host, ready: true });
  });

  it("is false until the DNS service accepted the ClientID, and never goes back", async () => {
    const parent = await signIn(h, "parent@example.org");
    const request = useHttpDns();
    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    const { phoneId, device } = await pairPhone(h, parent);

    const before = await device.get("/api/device/rules");
    expect(before.json.dns.ready).toBe(false);
    expect(before.json.dns.host).toMatch(/\.dns\.plainphone\.org$/);
    const summary = (await parent.get(`/api/phones/${phoneId}`)).json;
    expect(summary.dnsReady).toBe(false);
    expect(summary.dnsSynced).toBe(false);

    // The sweeper retries and the phone is told it may switch.
    await sweep(h.ctx);
    const after = await device.get("/api/device/rules");
    expect(after.json.dns.ready).toBe(true);
    expect(after.headers.get("etag")).not.toBe(before.headers.get("etag"));
    expect((await parent.get(`/api/phones/${phoneId}`)).json.dnsReady).toBe(true);

    // A later failed sync leaves the phone dirty but still ready: it already uses its DNS.
    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    await parent.put(`/api/phones/${phoneId}/dns/categories/games`, { blocked: false });
    const dirty = (await parent.get(`/api/phones/${phoneId}`)).json;
    expect(dirty.dnsSynced).toBe(false);
    expect(dirty.dnsReady).toBe(true);
    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(true);
  });

  it("is true at once when the first sync works", async () => {
    useHttpDns();
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(true);
    expect((await parent.get(`/api/phones/${phoneId}`)).json.dnsReady).toBe(true);
  });

  it("tells a legacy-confirmed phone apart from one still waiting, and only shows the address once re-tagged", async () => {
    const request = useHttpDns();
    const parent = await signIn(h, "parent@example.org");
    request.mockResolvedValueOnce(new Response(null, { status: 503 }));
    const waiting = await pairPhone(h, parent);
    const waitingSummary = (await parent.get(`/api/phones/${waiting.phoneId}`)).json;
    expect(waitingSummary).toMatchObject({ dnsReady: false, rulesDnsReady: false, dnsHost: null });
    expect((await parent.get(`/api/phones/${waiting.phoneId}/dns`)).json).toMatchObject({ host: null, rulesReady: false });

    // Confirmed before the confirmation was tagged with the resolver: the phone is filtered already.
    const { phoneId } = await pairPhone(h, parent);
    await h.ctx.db.update(phones).set({ dnsConfirmedProvider: "http" }).where(eq(phones.id, phoneId));
    const legacy = (await parent.get(`/api/phones/${phoneId}`)).json;
    expect(legacy).toMatchObject({ dnsReady: false, rulesDnsReady: true, dnsHost: null });
    expect((await parent.get(`/api/phones/${phoneId}/dns`)).json).toMatchObject({ host: null, rulesReady: true });

    await sweep(h.ctx);
    const tagged = (await parent.get(`/api/phones/${phoneId}`)).json;
    expect(tagged).toMatchObject({ dnsReady: true, rulesDnsReady: true });
    expect(tagged.dnsHost).toMatch(/\.dns\.plainphone\.org$/);
  });

  it("keeps the first confirmation time when later syncs succeed", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId } = await pairPhone(h, parent);
    const first = (await h.ctx.db.select().from(phones).where(eq(phones.id, phoneId)))[0]!.dnsConfirmedAt;
    expect(first).toEqual(h.clock.now);

    h.clock.advance(60 * 60_000);
    await parent.put(`/api/phones/${phoneId}/dns/categories/games`, { blocked: false });
    const later = (await h.ctx.db.select().from(phones).where(eq(phones.id, phoneId)))[0]!.dnsConfirmedAt;
    expect(later).toEqual(first);
  });

  it("syncs phones that were synced before the flag existed", async () => {
    useHttpDns();
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    await h.ctx.db.update(phones).set({ dnsDirty: false, dnsConfirmedAt: null }).where(eq(phones.id, phoneId));
    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(false);

    await sweep(h.ctx);
    expect((await device.get("/api/device/rules")).json.dns.ready).toBe(true);
    expect((await parent.get(`/api/phones/${phoneId}`)).json.dnsSynced).toBe(true);
  });
});

describe("PUT /device/status", () => {
  async function setup() {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    return { parent, phoneId, device };
  }

  it("needs a device token", async () => {
    await setup();
    const anon = new Client(h);
    expect((await anon.put("/api/device/status", report())).status).toBe(401);
    const wrong = new Client(h);
    wrong.token = "pp_d_not-a-real-token";
    expect((await wrong.put("/api/device/status", report())).status).toBe(401);
    const parentToken = new Client(h);
    parentToken.token = (await signIn(h, "other@example.org")).token;
    expect((await parentToken.put("/api/device/status", report())).status).toBe(401);
  });

  it("rejects invalid bodies", async () => {
    const { parent, phoneId, device } = await setup();
    const bad: [string, Record<string, unknown>][] = [
      ["battery over 100", report({ batteryPct: 101 })],
      ["battery below 0", report({ batteryPct: -1 })],
      ["battery not whole", report({ batteryPct: 50.5 })],
      ["51 failed policies", report({ failedPolicies: Array.from({ length: 51 }, (_, i) => `policy-${i}`) })],
      ["empty policy name", report({ failedPolicies: [""] })],
      ["policy name over 200", report({ failedPolicies: ["x".repeat(201)] })],
      ["empty app version", report({ appVersion: "" })],
      ["app version over 40", report({ appVersion: "v".repeat(41) })],
      ["etag over 100", report({ rulesEtag: "e".repeat(101) })],
      ["dns host over 253", report({ dnsHost: "h".repeat(254) })],
      ["applied time without a zone", report({ rulesAppliedAt: "2026-11-16T11:59:00" })],
      ["lockIntact as text", report({ lockIntact: "yes" })],
    ];
    for (const [name, body] of bad) {
      const r = await device.put("/api/device/status", body);
      expect(r.status, name).toBe(400);
    }
    const { lockIntact: _l, ...missing } = report();
    expect((await device.put("/api/device/status", missing)).status).toBe(400);

    // Nothing was stored.
    expect((await parent.get(`/api/phones/${phoneId}`)).json.status).toBeNull();
  });

  it("accepts a report and shows it to the parent", async () => {
    const { parent, phoneId, device } = await setup();
    expect((await parent.get(`/api/phones/${phoneId}`)).json.status).toBeNull();

    const r = await device.put("/api/device/status", report());
    expect(r.status).toBe(204);
    expect(r.json).toBeNull();

    const expected = {
      appVersion: "0.4.0",
      batteryPct: 64,
      charging: true,
      deviceOwner: true,
      lockIntact: true,
      maintenance: false,
      failedPolicies: [],
      rulesEtag: '"abc123"',
      rulesAppliedAt: "2026-11-16T11:59:00.000Z",
      dnsHost: "k3m2x7q9p4r8t6w2y5z3.dns.plainphone.org",
      reportedAt: "2026-11-16T12:00:00.000Z",
    };
    expect((await parent.get(`/api/phones/${phoneId}`)).json.status).toEqual(expected);
    const list = await parent.get("/api/phones");
    expect(list.json.phones[0].status).toEqual(expected);
  });

  it("takes the nullable fields as null and a time zone offset", async () => {
    const { parent, phoneId, device } = await setup();
    const r = await device.put(
      "/api/device/status",
      report({
        batteryPct: null,
        charging: null,
        rulesEtag: null,
        rulesAppliedAt: "2026-11-16T12:30:00+01:00", // 11:30 UTC
        dnsHost: null,
        lockIntact: false,
        failedPolicies: ["DISALLOW_SAFE_BOOT", "setUserControlDisabledPackages"],
        extra: "ignored",
      }),
    );
    expect(r.status).toBe(204);
    const status = (await parent.get(`/api/phones/${phoneId}`)).json.status;
    expect(status).toMatchObject({
      batteryPct: null,
      charging: null,
      rulesEtag: null,
      rulesAppliedAt: "2026-11-16T11:30:00.000Z",
      dnsHost: null,
      lockIntact: false,
      failedPolicies: ["DISALLOW_SAFE_BOOT", "setUserControlDisabledPackages"],
    });
    expect(status).not.toHaveProperty("extra");

    // Clock skew must not discard the phone's report.
    const skew = new Date(h.clock.now.getTime() + 10 * 60_000).toISOString();
    expect((await device.put("/api/device/status", report({ rulesAppliedAt: skew }))).status).toBe(204);
  });

  it("lets the second report replace the first", async () => {
    const { parent, phoneId, device } = await setup();
    await device.put("/api/device/status", report({ failedPolicies: ["a", "b"], lockIntact: false }));

    h.clock.advance(5 * 60_000);
    await device.put(
      "/api/device/status",
      report({ batteryPct: 12, charging: false, maintenance: true, failedPolicies: [], lockIntact: false }),
    );
    const status = (await parent.get(`/api/phones/${phoneId}`)).json.status;
    expect(status.batteryPct).toBe(12);
    expect(status.charging).toBe(false);
    expect(status.maintenance).toBe(true);
    expect(status.failedPolicies).toEqual([]);
    expect(status.reportedAt).toBe("2026-11-16T12:05:00.000Z");
  });

  it("only touches the phone that owns the token", async () => {
    const { parent, phoneId, device } = await setup();
    const other = await pairPhone(h, parent, { name: "Bo" });
    await device.put("/api/device/status", report());
    expect((await parent.get(`/api/phones/${phoneId}`)).json.status).not.toBeNull();
    expect((await parent.get(`/api/phones/${other.phoneId}`)).json.status).toBeNull();
  });
});

it("keeps acknowledged notices for seven days without extending expiry on retry", async () => {
  const parent = await signIn(h, "parent@example.org");
  const { phoneId, device } = await pairPhone(h, parent);
  const path = `/api/phones/${phoneId}`;
  const firstReport = h.clock.now.getTime();
  const notices = {
    parallelAppsRemoved: true,
    parallelAppsRemovedId: "4e2dfc0a-44b6-43f4-a9b2-20e2372840ae",
    lateGoogleAccountId: "133d1c12-3432-47ed-9ebb-967029aae50f",
    clockMovedId: "6f1c8a52-2b0e-4c6a-9d43-5a1f0e7b9c21",
  };
  expect((await device.put("/api/device/status", report(notices))).status).toBe(204);
  h.clock.now = new Date(firstReport + 6 * 24 * 60 * 60_000);
  expect((await device.put("/api/device/status", report(notices))).status).toBe(204);
  expect((await device.put("/api/device/status", report())).status).toBe(204);
  const { status } = (await parent.get(path)).json;
  expect(status).toMatchObject({ parallelAppsRemoved: true, lateGoogleAccount: true, clockMoved: true, lockIntact: true });
  expect(status).not.toHaveProperty("clockMovedId");
  expect(status).not.toHaveProperty("lateGoogleAccountId");
  h.clock.now = new Date(firstReport + 7 * 24 * 60 * 60_000);
  expect((await parent.get(path)).json.status).not.toHaveProperty("parallelAppsRemoved");
  expect((await parent.get(path)).json.status).not.toHaveProperty("lateGoogleAccount");
  expect((await parent.get(path)).json.status).not.toHaveProperty("clockMoved");
});

describe("apps and screen time that the child does not share (Play edition)", () => {
  it("tells the parent, drops the minutes and keeps the rules", async () => {
    const parent = await signIn(h, "parent@example.org");
    const { phoneId, device } = await pairPhone(h, parent);
    const path = `/api/phones/${phoneId}`;
    await parent.put(`${path}/time-limits/total`, { minutes: 60 });
    const play = { distribution: "play", mode: "light", deviceOwner: false };

    await device.put("/api/device/status", report({ ...play, appDataShared: true, timeUsed: { "*": 34 } }));
    expect((await parent.get(path)).json.status.appDataShared).toBe(true);
    expect((await parent.get(`${path}/time-limits`)).json.used).toEqual({ "*": 34 });

    await device.put("/api/device/status", report({ ...play, appDataShared: false }));
    expect((await parent.get(path)).json.status.appDataShared).toBe(false);
    const limits = (await parent.get(`${path}/time-limits`)).json;
    expect(limits.used).toBeNull();
    expect(limits.total.minutes).toBe(60);

    // A phone that does not ask says nothing about it.
    await device.put("/api/device/status", report());
    expect((await parent.get(path)).json.status.appDataShared).toBeUndefined();
  });
});
