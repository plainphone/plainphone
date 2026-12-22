// SPDX-License-Identifier: Apache-2.0
//
// The Familie subscription (docs/billing.md): the free plan holds one phone in store builds, both
// ways of adding a phone answer the same, and the web stays free.
import { expect, it } from "vitest";
import { enableBilling, RTDN_TOKEN } from "./billing-helpers.js";
import { Client, pairPhone, signIn, useHarness } from "./harness.js";

const h = useHarness();
const store = { "X-Plainphone-Store": "revenuecat" };
const limit = { error: "plan_limit", limit: "phones", max: 1 };

async function familyWithOnePhone() {
  enableBilling(h, { REVENUECAT_WEBHOOK_SECRET: RTDN_TOKEN });
  const parent = await signIn(h, "parent@example.org");
  await pairPhone(h, parent, { name: "One" });
  const phone = new Client(h);
  const start = (await phone.post("/api/device/pairings", { mode: "strong", deviceInfo: { model: "Test" } })).json;
  const poll = () => phone.call("GET", `/api/device/pairings/${start.pairingId}`, undefined, { "x-poll-secret": start.pollSecret });
  const claim = (headers = {}) => parent.call("POST", "/api/phones/claim", { code: start.code, name: "Two", profile: "child" }, headers);
  const enroll = (headers = {}) => parent.call("POST", "/api/phones/enroll", { name: "Two", profile: "child" }, headers);
  return { claim, enroll, poll };
}

it("refuses a second phone to a free store household on claim and enroll, and tells the waiting phone", async () => {
  const { claim, enroll, poll } = await familyWithOnePhone();
  expect((await poll()).json).toEqual({ status: "waiting" });
  expect(await claim(store)).toMatchObject({ status: 402, json: limit });
  expect(await poll()).toMatchObject({ status: 202, json: { status: "waiting", reason: "plan_limit" } });
  expect(await enroll(store)).toMatchObject({ status: 402, json: limit });
});

it("lets the same claim and enroll through without the store header", async () => {
  const { claim, enroll, poll } = await familyWithOnePhone();
  expect((await claim()).status).toBe(201);
  expect((await poll()).json.status).toBe("paired");
  expect((await enroll()).status).toBe(201);
});
