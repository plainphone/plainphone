// SPDX-License-Identifier: Apache-2.0
import { describe, expect, it } from "vitest";
import { appleAppSiteAssociation, assetLinks } from "../src/app.js";
import { loadConfig } from "../src/config.js";
import { Client, PUBLIC_URL, pairPhone, signIn, useHarness } from "./harness.js";

const h = useHarness();

describe("accounts", () => {
  it("signs in with a magic link, once, and creates a household", async () => {
    const c = new Client(h);
    expect((await c.post("/api/auth/request", { email: "Parent@Example.org", locale: "da" })).status).toBe(202);
    const mail = h.mail.outbox[0]!;
    expect(mail.to).toBe("parent@example.org");
    expect(mail.subject).toBe("Dit login til Plainphone");
    expect(mail.html).toContain(`${PUBLIC_URL}/mail/lockup@2x.png`);
    expect(mail.text).toContain(`${PUBLIC_URL}/auth/callback#token=`);
    const token = decodeURIComponent(/#token=(\S+)/.exec(mail.text)![1]!);

    const v = await c.post("/api/auth/verify", { token });
    expect(v.status).toBe(200);
    const cookie = v.headers.get("set-cookie")!;
    expect(cookie).toMatch(/pp_session=.*HttpOnly.*Secure.*SameSite=Strict/i);
    // The PWA never sees the token in JavaScript; only native apps ask for it.
    expect(v.json.sessionToken).toBeUndefined();
    expect((await c.post("/api/auth/verify", { token })).status).toBe(400); // single use

    c.token = /pp_session=([^;]+)/.exec(cookie)![1];
    const me = await c.get("/api/me");
    expect(me.json.user.email).toBe("parent@example.org");
    expect(me.json.households).toHaveLength(1);
    expect(me.json.households[0].role).toBe("owner");
  });

  it("gives native apps a link the app opens, and still a token only on request", async () => {
    const c = new Client(h);
    await c.post("/api/auth/request", { email: "app@example.org", client: "native" });
    const text = h.mail.outbox[0]!.text;
    expect(text).toContain(`${PUBLIC_URL}/auth/app#token=`);
    expect(text).not.toContain("/auth/callback");
    const token = decodeURIComponent(/#token=(\S+)/.exec(text)![1]!);
    const v = await c.post("/api/auth/verify", { token, client: "native" });
    expect(v.status).toBe(200);
    expect(v.json.sessionToken).toMatch(/^pp_s_/);
    const app = new Client(h);
    app.token = v.json.sessionToken;
    expect((await app.get("/api/me")).json.user.email).toBe("app@example.org");
  });

  it("rejects expired links", async () => {
    const c = new Client(h);
    await c.post("/api/auth/request", { email: "late@example.org" });
    const token = decodeURIComponent(/#token=(\S+)/.exec(h.mail.outbox[0]!.text)![1]!);
    h.clock.advance(16 * 60_000);
    expect((await c.post("/api/auth/verify", { token })).status).toBe(400);
  });

  it("needs a session for the parent API and logs out", async () => {
    const anon = new Client(h);
    expect((await anon.get("/api/phones")).status).toBe(401);
    const c = await signIn(h, "a@example.org");
    expect((await c.get("/api/phones")).status).toBe(200);
    expect((await c.post("/api/auth/logout")).status).toBe(204);
    expect((await c.get("/api/phones")).status).toBe(401);
  });

  it("says whether there is a session without a 401 (#288)", async () => {
    const anon = new Client(h);
    const out = await anon.get("/api/session");
    expect(out.status).toBe(200);
    expect(out.json).toEqual({ signedIn: false });
    expect(out.headers.get("cache-control")).toBe("no-store");
    // /me keeps its 401 for the parent app and older dashboards.
    expect((await anon.get("/api/me")).status).toBe(401);

    const stale = new Client(h);
    stale.token = "pp_s_not-a-real-session";
    expect((await stale.get("/api/session")).json).toEqual({ signedIn: false });

    const c = await signIn(h, "a@example.org");
    const signedIn = await c.get("/api/session");
    expect(signedIn.status).toBe(200);
    expect(signedIn.json).toEqual({ signedIn: true, me: (await c.get("/api/me")).json });
    expect(signedIn.json.me.user.email).toBe("a@example.org");
    // The PWA sends the HttpOnly cookie, not a bearer token.
    const viaCookie = await new Client(h).call("GET", "/api/session", undefined, { cookie: `pp_session=${c.token}` });
    expect(viaCookie.json.signedIn).toBe(true);

    expect((await c.post("/api/auth/logout")).status).toBe(204);
    expect((await c.get("/api/session")).json).toEqual({ signedIn: false });
  });

  it("refuses cross-site writes made with the session cookie", async () => {
    const c = await signIn(h, "a@example.org");
    const cookie = `pp_session=${c.token}`;
    const bare = new Client(h);
    const evil = await bare.call("PATCH", "/api/me", { locale: "da" }, { cookie, origin: "https://evil.example" });
    expect(evil.status).toBe(403);
    const ok = await bare.call("PATCH", "/api/me", { locale: "da" }, { cookie, origin: PUBLIC_URL });
    expect(ok.status).toBe(204);
    expect((await bare.call("GET", "/api/me", undefined, { cookie })).status).toBe(200);
  });

  it("sends nothing without a mail provider and says so", async () => {
    const { NoMailProvider } = await import("../src/providers/mail.js");
    h.ctx.mail = new NoMailProvider();
    const { createApp } = await import("../src/app.js");
    h.app = createApp(h.ctx);
    const r = await new Client(h).post("/api/auth/request", { email: "x@example.org" });
    expect(r.status).toBe(202);
    expect(r.json.mailEnabled).toBe(false);
  });

  it("invites a second parent who then sees the same phones", async () => {
    const mum = await signIn(h, "mum@example.org");
    const hid = (await mum.get("/api/me")).json.households[0].id;
    const { phoneId } = await pairPhone(h, mum);

    const inv = await mum.post(`/api/households/${hid}/invites`, { email: "dad@example.org" });
    expect(inv.status).toBe(201);
    const inviteMail = h.mail.outbox.at(-1)!;
    expect(inviteMail.to).toBe("dad@example.org");
    const token = decodeURIComponent(/invite#token=(\S+)/.exec(inviteMail.text)![1]!);

    const dad = await signIn(h, "dad@example.org");
    expect((await dad.get(`/api/phones/${phoneId}`)).status).toBe(404);
    expect((await dad.post("/api/invites/accept", { token })).status).toBe(200);
    expect((await dad.post("/api/invites/accept", { token })).status).toBe(400);
    expect((await dad.get(`/api/phones/${phoneId}`)).status).toBe(200);
    const members = await mum.get(`/api/households/${hid}/members`);
    expect(members.json.members.map((m: any) => m.email).sort()).toEqual(["dad@example.org", "mum@example.org"]);
  });
});

describe("pairing", () => {
  it("recovers the same device token until the first rules sync", async () => {
    const parent = await signIn(h, "p@example.org");
    const device = new Client(h);
    const start = await device.post("/api/device/pairings", { mode: "strong" });
    expect(start.status).toBe(201);
    expect(start.json.code).toMatch(/^[2-9A-HJKMNP-Z]{4}-[2-9A-HJKMNP-Z]{4}$/);
    expect(start.json.qrUrl).toBe(`${PUBLIC_URL}/pair?code=${encodeURIComponent(start.json.code)}`);
    const poll = (secret = start.json.pollSecret) =>
      device.get(`/api/device/pairings/${start.json.pairingId}`, { "x-poll-secret": secret });

    expect((await poll()).status).toBe(202);
    expect((await poll("wrong")).status).toBe(404);

    // Typed in lower case with a space: still matches.
    const typed = start.json.code.toLowerCase().replace("-", " ");
    const claim = await parent.post("/api/phones/claim", { code: typed, name: "Alma", profile: "child" });
    expect(claim.status).toBe(201);
    // The mock resolver never confirms an address, so the summary does not show one.
    expect(claim.json.dnsHost).toBeNull();

    const got = await poll();
    expect(got.status).toBe(200);
    expect(got.json.deviceToken).toMatch(/^pp_d_/);
    h.clock.advance(16 * 60_000);
    const retry = await poll();
    expect(retry.status).toBe(200);
    expect(retry.json).toEqual(got.json);
    expect((await poll("wrong")).status).toBe(404);
    expect((await parent.post("/api/phones/claim", { code: typed, name: "Again", profile: "child" })).status).toBe(404);

    device.token = got.json.deviceToken;
    expect((await device.get("/api/device/rules")).status).toBe(200);
    expect((await poll()).status).toBe(410);
    // A device token cannot use the parent API.
    expect((await device.get("/api/phones")).status).toBe(403);
    // The phone was registered with the DNS service with every category blocked.
    const host = (await device.get("/api/device/rules")).json.dns.host as string;
    expect(host).toMatch(/^[a-z2-7]{20}\.dns\.plainphone\.org$/);
    const dnsClient = h.dns.clients.get(host.split(".")[0]!)!;
    expect(dnsClient.profile).toBe("child");
    expect(dnsClient.blockedCategories).toHaveLength(6);
  });

  it("never shows a claimed pairing as expired to the polling phone", async () => {
    const parent = await signIn(h, "p@example.org");
    const device = new Client(h);
    const start = await device.post("/api/device/pairings", {});
    const poll = () =>
      device.get(`/api/device/pairings/${start.json.pairingId}`, { "x-poll-secret": start.json.pollSecret });
    const [claim, first] = await Promise.all([
      parent.post("/api/phones/claim", { code: start.json.code, name: "A", profile: "child" }),
      poll(),
    ]);
    expect(claim.status).toBe(201);
    expect([200, 202]).toContain(first.status);
    if (first.status === 202) expect((await poll()).status).toBe(200);
  });

  it("does not ask for confirmation on the phone when there is nothing left to confirm", async () => {
    const parent = await signIn(h, "p@example.org");
    // A strong phone paired by code has nothing to confirm.
    const strong = new Client(h);
    const sStart = await strong.post("/api/device/pairings", { mode: "strong" });
    const sClaim = await parent.post("/api/phones/claim", { code: sStart.json.code, name: "A", profile: "child" });
    expect(sClaim.status).toBe(201);
    const sAgain = await parent.post(`/api/phones/${sClaim.json.id}/enrollment`);
    expect(sAgain.status).toBe(409);
    expect(sAgain.json.error).not.toMatch(/confirm/i);

    // A light phone that confirmed but has not synced yet has already confirmed.
    const light = new Client(h);
    const lStart = await light.post("/api/device/pairings", { mode: "light", profile: "child", confirmOnPhone: true });
    const path = `/api/device/pairings/${lStart.json.pairingId}`;
    const headers = { "x-poll-secret": lStart.json.pollSecret };
    const lClaim = await parent.post("/api/phones/claim", { code: lStart.json.code, name: "B", profile: "child" });
    expect(lClaim.status).toBe(201);
    const waiting = await parent.post(`/api/phones/${lClaim.json.id}/enrollment`);
    expect(waiting.status).toBe(409);
    expect(waiting.json.error).toMatch(/confirm the account on the phone/i);
    expect((await light.call("POST", path, { action: "confirm" }, headers)).status).toBe(200);
    const confirmed = await parent.post(`/api/phones/${lClaim.json.id}/enrollment`);
    expect(confirmed.status).toBe(409);
    expect(confirmed.json.error).not.toMatch(/confirm/i);
  });

  it("limits invitations per recipient", async () => {
    const a = await signIn(h, "a@example.org");
    const hid = (await a.get("/api/me")).json.households[0].id;
    for (let i = 0; i < 3; i++) {
      expect((await a.post(`/api/households/${hid}/invites`, { email: "x@example.org" })).status).toBe(201);
    }
    expect((await a.post(`/api/households/${hid}/invites`, { email: "x@example.org" })).status).toBe(429);
  });

  describe("an invitation is for the invited address only", () => {
    const invite = async (to: string) => {
      const mum = await signIn(h, "mum@example.org");
      const hid = (await mum.get("/api/me")).json.households[0].id;
      await mum.post(`/api/households/${hid}/invites`, { email: to });
      const token = decodeURIComponent(/invite#token=(\S+)/.exec(h.mail.outbox.at(-1)!.text)![1]!);
      return { mum, hid, token };
    };

    it("lets the invited account in, whatever the case of the invited address", async () => {
      const { token, hid, mum } = await invite("  Dad@Example.ORG ");
      const dad = await signIn(h, "dad@example.org");
      expect((await dad.post("/api/invites/accept", { token })).status).toBe(200);
      const members = await mum.get(`/api/households/${hid}/members`);
      expect(members.json.members.map((m: any) => m.email).sort()).toEqual(["dad@example.org", "mum@example.org"]);
    });

    it("answers 403 to another account and keeps the invitation for the right one", async () => {
      const { token, hid, mum } = await invite("dad@example.org");
      const other = await signIn(h, "other@example.org");
      const refused = await other.post("/api/invites/accept", { token });
      expect(refused.status).toBe(403);
      expect(refused.json.code).toBe("invite_email_mismatch");
      expect(JSON.stringify(refused.json)).not.toContain("dad@example.org");
      expect((await mum.get(`/api/households/${hid}/members`)).json.members).toHaveLength(1);
      expect((await mum.get(`/api/households/${hid}/members`)).json.invites).toHaveLength(1);

      const dad = await signIn(h, "dad@example.org");
      expect((await dad.post("/api/invites/accept", { token })).status).toBe(200);
    });

    it("says expired, not mismatch, for an expired invitation", async () => {
      const { token } = await invite("dad@example.org");
      h.clock.advance(8 * 86_400_000);
      const other = await signIn(h, "other@example.org");
      expect((await other.post("/api/invites/accept", { token })).status).toBe(400);
      const dad = await signIn(h, "dad@example.org");
      expect((await dad.post("/api/invites/accept", { token })).status).toBe(400);
    });
  });

  it("keeps an owner when the owner leaves", async () => {
    const mum = await signIn(h, "mum@example.org");
    const hid = (await mum.get("/api/me")).json.households[0].id;
    await mum.post(`/api/households/${hid}/invites`, { email: "dad@example.org" });
    const token = decodeURIComponent(/invite#token=(\S+)/.exec(h.mail.outbox.at(-1)!.text)![1]!);
    const dad = await signIn(h, "dad@example.org");
    await dad.post("/api/invites/accept", { token });
    const mumId = (await mum.get("/api/me")).json.user.id;
    expect((await mum.del(`/api/households/${hid}/members/${mumId}`)).status).toBe(204);
    const members = await dad.get(`/api/households/${hid}/members`);
    expect(members.json.members).toEqual([expect.objectContaining({ email: "dad@example.org", role: "owner" })]);
  });

  it("expires codes after 15 minutes", async () => {
    const parent = await signIn(h, "p@example.org");
    const device = new Client(h);
    const start = await device.post("/api/device/pairings", {});
    h.clock.advance(16 * 60_000);
    expect(
      (await parent.post("/api/phones/claim", { code: start.json.code, name: "A", profile: "child" })).status,
    ).toBe(404);
    const poll = await device.get(`/api/device/pairings/${start.json.pairingId}`, {
      "x-poll-secret": start.json.pollSecret,
    });
    expect(poll.status).toBe(410);
  });

  it("keeps households apart", async () => {
    const a = await signIn(h, "a@example.org");
    const b = await signIn(h, "b@example.org");
    const { phoneId } = await pairPhone(h, a);
    expect((await b.get(`/api/phones/${phoneId}`)).status).toBe(404);
    expect((await b.get(`/api/phones/${phoneId}/contacts`)).status).toBe(404);
    expect((await b.post(`/api/phones/${phoneId}/contacts`, { name: "x", number: "+4512345678" })).status).toBe(404);
    expect((await b.get("/api/phones")).json.phones).toHaveLength(0);
  });

  it("removes a phone and its DNS client; the old device token stops working", async () => {
    const a = await signIn(h, "a@example.org");
    const { phoneId, device } = await pairPhone(h, a);
    expect(h.dns.clients.size).toBe(1);
    expect((await a.del(`/api/phones/${phoneId}`)).json).toEqual({ status: "applied" });
    expect(h.dns.clients.size).toBe(0);
    expect((await device.get("/api/device/rules")).status).toBe(401);
  });
});

describe("app links", () => {
  it("serves the iOS association for the parent app's paths", async () => {
    const res = await new Client(h).get("/.well-known/apple-app-site-association");
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toMatch(/application\/json/);
    expect(res.json.applinks.details[0].appIDs).toEqual(["P7698GU4AV.org.plainphone.app"]);
    expect(res.json.applinks.details[0].components.map((c: { "/": string }) => c["/"])).toEqual(["/auth/app", "/pair", "/invite"]);
  });

  it("serves no Android statement until a certificate fingerprint is configured", async () => {
    const res = await new Client(h).get("/.well-known/assetlinks.json");
    expect(res.status).toBe(200);
    expect(res.json).toEqual([]);
    const cfg = loadConfig({ DATABASE_URL: "x", ANDROID_APP_CERT_SHA256: "aa:bb, CC:DD" });
    expect(assetLinks(cfg)).toEqual([
      {
        relation: ["delegate_permission/common.handle_all_urls"],
        target: { namespace: "android_app", package_name: "org.plainphone.parent", sha256_cert_fingerprints: ["AA:BB", "CC:DD"] },
      },
    ]);
    expect(appleAppSiteAssociation({ APPLE_APP_IDS: "" }).applinks.details).toEqual([]);
  });
});
