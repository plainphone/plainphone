// SPDX-License-Identifier: Apache-2.0
import { eq } from "drizzle-orm";
import { afterEach, describe, expect, it, vi } from "vitest";
import { loadConfig } from "../src/config.js";
import { households, users } from "../src/db/schema.js";
import { HttpRevenueCat, type RevenueCatApi } from "../src/providers/revenuecat.js";
import { buildRevenueCat } from "../src/services/providers.js";
import { type Client, PUBLIC_URL, signIn, useHarness } from "./harness.js";

const h = useHarness();

class FakeRevenueCat implements RevenueCatApi {
  deleted: string[] = [];
  fail = false;
  async deleteCustomer(appUserId: string) {
    if (this.fail) throw new Error("revenuecat customer delete failed with 503");
    this.deleted.push(appUserId);
  }
}

const hidOf = async (c: Client) => (await c.get("/api/me")).json.households[0].id as string;
const deleteMe = (c: Client, confirmEmail: string) => c.call("DELETE", "/api/me", { confirmEmail });

function useRevenueCat() {
  const rc = new FakeRevenueCat();
  h.ctx.revenuecat = rc;
  return rc;
}

afterEach(() => {
  delete h.ctx.revenuecat;
  vi.restoreAllMocks();
});

describe("deleting a household deletes its RevenueCat customer", () => {
  it("deletes the customer (the household id) when the last member deletes their account", async () => {
    const rc = useRevenueCat();
    const mum = await signIn(h, "mum@example.org");
    const hid = await hidOf(mum);
    const r = await deleteMe(mum, "mum@example.org");
    expect(r.status).toBe(200);
    expect(r.json.householdsDeleted).toBe(1);
    expect(rc.deleted).toEqual([hid]);
  });

  it("keeps the customer while another parent stays in the household", async () => {
    const rc = useRevenueCat();
    const mum = await signIn(h, "mum@example.org");
    const hid = await hidOf(mum);
    const inv = await mum.post(`/api/households/${hid}/invites`, { email: "dad@example.org" });
    expect(inv.status).toBe(201);
    const token = decodeURIComponent(/invite#token=(\S+)/.exec(h.mail.outbox.at(-1)!.text)![1]!);
    const dad = await signIn(h, "dad@example.org");
    expect((await dad.post("/api/invites/accept", { token })).status).toBe(200);

    // Dad's own sign-in household (he is its only member) goes; the shared one stays.
    const dadOwn = (await dad.get("/api/me")).json.households.map((x: { id: string }) => x.id).filter((id: string) => id !== hid);
    expect((await deleteMe(dad, "dad@example.org")).status).toBe(200);
    expect(rc.deleted).toEqual(dadOwn);
    expect(rc.deleted).not.toContain(hid);
    expect(await h.ctx.db.select().from(households).where(eq(households.id, hid))).toHaveLength(1);
    rc.deleted = [];
    // The household itself is kept, and only the last member's deletion removes the customer.
    expect((await deleteMe(mum, "mum@example.org")).json.householdsDeleted).toBe(1);
    expect(rc.deleted).toEqual([hid]);
  });

  it("deletes the account even when RevenueCat fails, and logs without the household id", async () => {
    const rc = useRevenueCat();
    rc.fail = true;
    const errors = vi.spyOn(console, "error").mockImplementation(() => {});
    const mum = await signIn(h, "mum@example.org");
    const hid = await hidOf(mum);
    const r = await deleteMe(mum, "mum@example.org");
    expect(r.status).toBe(200);
    expect(await h.ctx.db.select().from(users).where(eq(users.email, "mum@example.org"))).toHaveLength(0);
    expect(await h.ctx.db.select().from(households).where(eq(households.id, hid))).toHaveLength(0);
    const logged = errors.mock.calls.map((c) => c.join(" ")).join("\n");
    expect(logged).toContain("revenuecat: could not delete the customer");
    expect(logged).not.toContain(hid);
    expect(logged).not.toContain("mum@example.org");
  });

  it("deletes the account without a RevenueCat key", async () => {
    const mum = await signIn(h, "mum@example.org");
    expect((await deleteMe(mum, "mum@example.org")).status).toBe(200);
  });
});

describe("HttpRevenueCat", () => {
  const call = (status: number) => {
    const http = vi.fn(async () => new Response(null, { status }));
    return { http, api: new HttpRevenueCat("sk_test_synthetic", "proj0ab59a6e", http as unknown as typeof fetch) };
  };

  it("sends DELETE for the customer in the project with the secret key", async () => {
    const { http, api } = call(204);
    await api.deleteCustomer("6f1c9a2e-1111-4222-8333-444455556666");
    expect(http).toHaveBeenCalledTimes(1);
    const [url, init] = http.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe("https://api.revenuecat.com/v2/projects/proj0ab59a6e/customers/6f1c9a2e-1111-4222-8333-444455556666");
    expect(init.method).toBe("DELETE");
    expect((init.headers as Record<string, string>).authorization).toBe("Bearer sk_test_synthetic");
  });

  it("treats an unknown customer as deleted and throws on other errors", async () => {
    await expect(call(404).api.deleteCustomer("x")).resolves.toBeUndefined();
    await expect(call(500).api.deleteCustomer("x")).rejects.toThrow("failed with 500");
    await expect(call(403).api.deleteCustomer("x")).rejects.toThrow("failed with 403");
  });
});

describe("buildRevenueCat", () => {
  const cfg = (env: Record<string, string>) => loadConfig({ DATABASE_URL: "unused", PUBLIC_URL, NODE_ENV: "test", ...env });

  it("is off without settings, and reports a missing key when RevenueCat webhooks are on", () => {
    const reasons: string[] = [];
    expect(buildRevenueCat(cfg({}), (r) => reasons.push(r))).toBeUndefined();
    expect(reasons).toEqual([]);
    expect(buildRevenueCat(cfg({ REVENUECAT_WEBHOOK_SECRET: "w".repeat(32) }), (r) => reasons.push(r))).toBeUndefined();
    expect(reasons).toEqual(["revenuecat: REVENUECAT_API_KEY missing, customers are not deleted with their household"]);
  });

  it("needs both a secret key and a project id", () => {
    const reasons: string[] = [];
    expect(buildRevenueCat(cfg({ REVENUECAT_API_KEY: "sk_synthetic" }), (r) => reasons.push(r))).toBeUndefined();
    expect(buildRevenueCat(cfg({ REVENUECAT_API_KEY: "pk_synthetic", REVENUECAT_PROJECT_ID: "proj0ab59a6e" }), (r) => reasons.push(r))).toBeUndefined();
    expect(reasons).toHaveLength(2);
    expect(buildRevenueCat(cfg({ REVENUECAT_API_KEY: "sk_synthetic", REVENUECAT_PROJECT_ID: "proj0ab59a6e" }), () => {})).toBeInstanceOf(HttpRevenueCat);
  });
});
