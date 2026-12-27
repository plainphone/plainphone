// SPDX-License-Identifier: Apache-2.0
import { createServer } from "node:http";
import type { AddressInfo } from "node:net";
import { afterAll, beforeAll, describe, expect, it } from "vitest";
import { createApp } from "../src/app.js";
import { loadConfig } from "../src/config.js";
import { HttpDnsProvider } from "../src/providers/dns.js";
import { PUBLIC_URL, useHarness } from "./harness.js";

const h = useHarness();

/** A stand-in for ppdns' /healthz that can be switched off. */
let up = true;
let url = "";
let body = "";
const ppdns = createServer((req, res) => {
  res.writeHead(req.url === "/healthz" && up ? 200 : 503).end(body);
});
beforeAll(async () => {
  await new Promise<void>((r) => ppdns.listen(0, "127.0.0.1", r));
  url = `http://127.0.0.1:${(ppdns.address() as AddressInfo).port}/`;
});
afterAll(() => new Promise<void>((r) => ppdns.close(() => r())));

async function health(dnsProvider: "mock" | "http") {
  const cfg = loadConfig({
    DATABASE_URL: "unused",
    PUBLIC_URL,
    NODE_ENV: "test",
    DNS_PROVIDER: dnsProvider,
    DNS_API_URL: url,
    DNS_API_TOKEN: "secret",
  });
  const dns = dnsProvider === "http" ? new HttpDnsProvider(url, "secret") : h.dns;
  const app = createApp({ ...h.ctx, cfg, dns });
  const res = await app.request("/api/health");
  return { status: res.status, json: (await res.json()) as Record<string, unknown> };
}

describe("/api/health", () => {
  it("says mock when no DNS service is configured", async () => {
    expect(await health("mock")).toEqual({ status: 200, json: { ok: true, compatibility: 1, db: "ok", mail: "memory", dns: "mock", botChallenge: "off", honeypot: true, push: { web: true, fcm: false, apns: false, unifiedpush: false, errors: [] }, errors: [] } });
  });

  it("reports whether the DNS service answers", async () => {
    up = true;
    expect((await health("http")).json.dns).toBe("ok");
    up = false;
    const down = await health("http");
    // A DNS outage is visible, but the server itself stays healthy.
    expect(down).toMatchObject({ status: 200, json: { ok: true, dns: "down" } });
    up = true;
  });

  it("shows whether the DNS service runs with the settings it should", async () => {
    // An install from before December 2026, then an upgraded one.
    body = JSON.stringify({ adguard: true, config_version: 1, upstreams_expected: false, selftest: null });
    expect((await health("http")).json.dnsState).toEqual({ configVersion: 1, upstreamsExpected: false, selftest: null });
    body = JSON.stringify({ adguard: true, config_version: 2, upstreams_expected: true, selftest: true });
    expect((await health("http")).json.dnsState).toEqual({ configVersion: 2, upstreamsExpected: true, selftest: true });
  });

  it("passes nothing else on from the DNS service", async () => {
    const unknown = { configVersion: null, upstreamsExpected: null, selftest: null };
    body = JSON.stringify({ config_version: "phone-1.example", upstreams_expected: "https://192.0.2.1/", selftest: { asked: "example.com" }, clients: ["phone-1"] });
    expect((await health("http")).json).toMatchObject({ dns: "ok", dnsState: unknown });
    expect(JSON.stringify(await health("http"))).not.toMatch(/phone-1|192\.0\.2\.1|example\.com/);
    // A DNS service from before these fields, and an answer that is not JSON.
    for (body of ['{"adguard": true}', "", "null"]) {
      expect((await health("http")).json).toMatchObject({ dns: "ok", dnsState: unknown });
    }
  });

  it("leaves the state out when the DNS service does not answer", async () => {
    const used = url;
    url = "http://127.0.0.1:1/";
    const { json } = await health("http");
    url = used;
    expect(json.dns).toBe("down");
    expect(json).not.toHaveProperty("dnsState");
  });
});
