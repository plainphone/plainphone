// SPDX-License-Identifier: Apache-2.0
//
// Billing in the store app (docs/billing.md): nothing at all while billing is off; with billing on
// a read-only plan, the "Offer early unlock" switch on the delay key, and a bought early unlock's
// state with the withdrawal control. Only configured store builds sell Plus.
import * as SecureStore from "expo-secure-store";
import { AccessibilityInfo } from "react-native";
import { fireEvent, renderRouter, screen, waitFor } from "expo-router/testing-library";
import { makeT } from "@plainphone/i18n/translate";
import { formatDateTime } from "@plainphone/shared/format";
import { fakeApi, ME, PHONE } from "../test/fakeApi";

const routes = "./src/app";
const t = makeT("en");
const HID = ME.households[0].id;
const SELF_ID = "22222222-2222-4222-8222-222222222222";
const SELF = { ...PHONE, id: SELF_ID, name: "Mine", profile: "self", mode: "light" };
const KEY_PATH = `/phones/${SELF_ID}/key`;
const FUTURE = "2026-11-21T12:00:00Z";
const PURCHASE_ID = "33333333-3333-4333-8333-333333333333";

const key = {
  keyType: "delay", delayHours: 24, trustedEmail: null, payUnlockEnabled: false, payUnlockAmount: 500,
  payUnlockRecipient: "plainphone", trustedAccepted: false, payUnlockCurrency: "DKK", level: "firm",
};
const off = {
  billing: false, plan: "unlimited", source: null, until: null, limits: { phones: null, trusted: null },
  usage: { phones: 2, trusted: 1 }, prioritySupport: false, prices: { currency: "DKK", plus: 2900, earlyUnlock: 1000 },
  channels: { stripe: false, play: false }, canManage: false,
};
const free = { ...off, billing: true, plan: "free", limits: { phones: 1, trusted: 1 }, usage: { phones: 1, trusted: 0 }, channels: { stripe: true, play: true } };
const purchase = {
  id: PURCHASE_ID, status: "scheduled", channel: "stripe", amount: 1000, currency: "DKK", consentAt: "2026-11-20T11:50:00Z",
  paidAt: "2026-11-20T11:55:00Z", unlockAt: "2026-11-20T12:05:00Z", deliveredAt: null, withdrawnAt: null, refundedAt: null, canWithdraw: true,
};

function api(plan: unknown, extra: Parameters<typeof fakeApi>[0] = {}) {
  return fakeApi({
    "GET /me": { body: ME },
    [`GET /households/${HID}/plan`]: { body: plan },
    [`GET /households/${HID}/members`]: { body: { members: [{ id: "u1", email: "parent@example.org", role: "owner" }], invites: [] } },
    [`GET /households/${HID}/reset-protection`]: { body: { available: false, accounts: [] } },
    [`GET /phones/${SELF_ID}`]: { body: SELF },
    [`GET /phones/${SELF_ID}/changes`]: { body: { changes: [] } },
    [`GET /phones/${SELF_ID}/apps`]: { body: { apps: [] } },
    [`GET ${KEY_PATH}`]: { body: key },
    [`GET /phones/${SELF_ID}/emergency-openings`]: { body: { enabled: false, allowance: 3, minutes: 15, used: { month: "2026-11", count: 0 }, openings: [] } },
    [`PUT ${KEY_PATH}`]: { body: { status: "applied" } },
    ...extra,
  });
}

beforeEach(async () => {
  jest.useFakeTimers({
    now: new Date("2026-11-20T12:00:00Z"),
    doNotFake: ["nextTick", "setImmediate", "setTimeout", "setInterval", "clearTimeout", "clearInterval", "clearImmediate", "queueMicrotask", "performance", "requestAnimationFrame", "cancelAnimationFrame", "requestIdleCallback", "cancelIdleCallback", "hrtime"],
  });
  await SecureStore.setItemAsync("pp.session", "pp_s_saved");
});
afterEach(() => jest.useRealTimers());

describe("billing off", () => {
  it("shows no plan in the household", async () => {
    api(off);
    await renderRouter(routes, { initialUrl: "/household" });
    expect(await screen.findByText(/parent@example.org/)).toBeTruthy();
    expect(screen.queryByTestId("plan-card")).toBeNull();
    expect(screen.queryByText(t("plan.title"))).toBeNull();
  });

  it("shows no early unlock switch and no pay-to-unlock leftovers on the key screen", async () => {
    const fake = api(off);
    await renderRouter(routes, { initialUrl: `/phones/${SELF_ID}/key` });
    expect(await screen.findByTestId("key-levels")).toBeTruthy();
    expect(screen.queryByTestId("key-early-unlock")).toBeNull();
    expect(screen.queryByText(/Pay to unlock|Money goes to|Plainphone project/)).toBeNull();
    await fireEvent.press(screen.getByTestId("key-save"));
    expect(await screen.findByText("Saved.")).toBeTruthy();
    expect(fake.calls.find((c) => c.method === "PUT")!.body).toMatchObject({ payUnlockEnabled: false });
  });
});

describe("billing on", () => {
  it("shows the plan read-only, with no upgrade and no price", async () => {
    api(free);
    await renderRouter(routes, { initialUrl: "/household" });
    expect(await screen.findByTestId("plan-card")).toBeTruthy();
    expect(screen.getByText(t("plan.now.free"))).toBeTruthy();
    expect(screen.getByText(`${t("plan.usage.phones")}: ${t("plan.usage.of", { used: 1, max: 1 })}`)).toBeTruthy();
    expect(screen.getByText(t("plan.freeNever"))).toBeTruthy();
    expect(screen.queryByText(t("plan.upgrade"))).toBeNull();
    expect(screen.queryByText(t("plan.plusTitle"))).toBeNull();
    expect(screen.queryByText(/29|DKK|kr\./)).toBeNull();
  });

  it("says a plan paid through Google Play is paid there", async () => {
    api({ ...free, plan: "plus", source: "play", until: "2026-12-20T00:00:00Z", limits: { phones: null, trusted: null } });
    await renderRouter(routes, { initialUrl: "/household" });
    expect(await screen.findByText(t("plan.playShort"))).toBeTruthy();
    expect(screen.getByText(t("plan.now.plus"))).toBeTruthy();
  });

  it("offers early unlock on the delay key and saves it with the key", async () => {
    const fake = api(free);
    await renderRouter(routes, { initialUrl: `/phones/${SELF_ID}/key` });
    const sw = await screen.findByTestId("key-early-unlock");
    expect(screen.getByText(t("early.switchHelpApp"))).toBeTruthy();
    await fireEvent(sw, "valueChange", true);
    await fireEvent.press(screen.getByTestId("key-save"));
    expect(await screen.findByText("Saved.")).toBeTruthy();
    expect(fake.calls.find((c) => c.method === "PUT")!.body).toMatchObject({ keyType: "delay", payUnlockEnabled: true, payUnlockAmount: 500 });
  });

  it("hides the switch for a trusted person key", async () => {
    api(free);
    await renderRouter(routes, { initialUrl: `/phones/${SELF_ID}/key` });
    expect(await screen.findByTestId("key-early-unlock")).toBeTruthy();
    await fireEvent.press(screen.getByTestId("key-level-strict"));
    expect(screen.queryByTestId("key-early-unlock")).toBeNull();
  });
});

describe("early unlock on a waiting change", () => {
  const change = (earlyUnlock?: unknown) => ({
    id: "c1", op: { type: "app.set", packageName: "com.example.insta", allowed: true }, keyType: "delay", effectiveAt: FUTURE,
    ...(earlyUnlock ? { earlyUnlock } : {}),
  });
  const offer = { available: true, reason: null, price: 1000, currency: "DKK", unlockMinutes: 10, nextAvailableAt: null, purchase: null };

  it("never offers to buy, even when the server has an offer", async () => {
    api(free, { [`GET /phones/${SELF_ID}/changes`]: { body: { changes: [change(offer)] } } });
    await renderRouter(routes, { initialUrl: `/phones/${SELF_ID}` });
    expect(await screen.findByTestId("pending-c1")).toBeTruthy();
    expect(screen.queryByTestId("early-unlock-c1")).toBeNull();
    expect(screen.queryByText(t("early.open"))).toBeNull();
  });

  it("shows a scheduled unlock and withdraws from the contract with confirm: true", async () => {
    const fake = api(off, {
      [`GET /phones/${SELF_ID}/changes`]: { body: { changes: [change({ ...offer, available: false, reason: "inProgress", purchase })] } },
      [`POST /early-unlocks/${PURCHASE_ID}/withdraw`]: { body: { ...purchase, status: "refund_due", canWithdraw: false } },
    });
    await renderRouter(routes, { initialUrl: `/phones/${SELF_ID}` });
    expect(await screen.findByText(t("early.scheduled", { time: formatDateTime(purchase.unlockAt, "en") }))).toBeTruthy();
    await fireEvent.press(screen.getByTestId("early-withdraw"));
    expect(screen.getByText(t("early.withdrawContract", { id: PURCHASE_ID }))).toBeTruthy();
    expect(screen.getByText(t("early.withdrawReceipt", { email: ME.user.email }))).toBeTruthy();
    expect(fake.calls.some((c) => c.path.endsWith("/withdraw"))).toBe(false);
    await fireEvent.press(screen.getByTestId("early-withdraw-confirm"));
    await waitFor(() => expect(fake.calls.find((c) => c.path.endsWith("/withdraw"))?.body).toEqual({ confirm: true }));
    expect(await screen.findByText(t("early.withdrawDone"))).toBeTruthy();
  });
});

it("uses the household and localized store prices, then waits for the server", async () => {
  const sdk = jest.requireMock("react-native-purchases").default;
  const monthly = { identifier: "$rc_monthly", product: { identifier: "plainphone_plus_monthly", priceString: "store price" } };
  sdk.getOfferings.mockResolvedValue({ all: { default: { availablePackages: [monthly] } } });
  sdk.restorePurchases.mockResolvedValue({ entitlements: { active: {} } });
  sdk.purchasePackage.mockResolvedValue({ customerInfo: { entitlements: { active: { plus: {} } } } });
  const old = process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
  process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = "test";
  try {
    await SecureStore.setItemAsync("pp.beforePlus", "no");
    api({ ...free, revenueCat: true });
    await renderRouter(routes, { initialUrl: "/household" });
    await screen.findByText(t("plan.restore"));
    expect(await screen.findByText(/store price/)).toBeTruthy();
    expect(sdk.logIn).toHaveBeenCalledWith(HID);
    await fireEvent.press(screen.getByText(t("plan.restore")));
    expect(await screen.findByText(t("plan.empty"))).toBeTruthy();
    await fireEvent.press(screen.getByText(/store price/));
    expect(sdk.purchasePackage).toHaveBeenCalledWith(monthly);
    expect(await screen.findByText(t("plan.waiting"))).toBeTruthy();
    expect(screen.getByText(t("plan.now.free"))).toBeTruthy();
  } finally {
    if (old === undefined) delete process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
    else process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = old;
  }
});

it("remembers a pre-existing installation before the first plan request", async () => {
  const old = process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
  process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = "test";
  try {
    api({ ...free, revenueCat: true });
    await renderRouter(routes, { initialUrl: "/household" });
    expect(await screen.findByTestId("plan-card")).toBeTruthy();
    expect(await SecureStore.getItemAsync("pp.beforePlus")).toBe("yes");
    expect(screen.queryByText(t("plan.restore"))).toBeNull();
  } finally {
    if (old === undefined) delete process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
    else process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = old;
  }
});

it.each(["plus", "offline"])("rechecks the plan before opening checkout (%s)", async (state) => {
  const sdk = jest.requireMock("react-native-purchases").default;
  sdk.purchasePackage.mockClear();
  sdk.getOfferings.mockResolvedValue({ all: { default: { availablePackages: [
    { identifier: "$rc_monthly", product: { identifier: "plainphone_plus_monthly", priceString: "store price" } },
  ] } } });
  const old = process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
  process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = "test";
  try {
    await SecureStore.setItemAsync("pp.beforePlus", "no");
    let stale = false;
    api(free, { [`GET /households/${HID}/plan`]: () => stale && state === "offline"
      ? { status: 503 } : { body: { ...free, revenueCat: true, plan: stale ? "plus" : "free" } } });
    await renderRouter(routes, { initialUrl: "/household" });
    const button = await screen.findByText(/store price/);
    stale = true;
    await fireEvent.press(button);
    expect(sdk.purchasePackage).not.toHaveBeenCalled();
    expect(await screen.findByText(t(state === "offline" ? "plan.failed" : "plan.now.plus"))).toBeTruthy();
  } finally {
    if (old === undefined) delete process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
    else process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = old;
  }
});

describe("adding a phone to a full free household", () => {
  const full = { ...free, revenueCat: true };
  const room = { ...full, usage: { phones: 0, trusted: 0 } };
  const refused = { status: 402, body: { error: "plan_limit", limit: "phones", max: 1 } };
  const PAIR = "/pair?profile=self&code=K7MP-4QXR";
  const sdk = jest.requireMock("react-native-purchases").default;
  let old: string | undefined;

  beforeEach(async () => {
    old = process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
    process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = "test";
    await SecureStore.setItemAsync("pp.beforePlus", "no");
    sdk.getOfferings.mockResolvedValue({ all: { default: { availablePackages: [
      { identifier: "$rc_monthly", product: { identifier: "plainphone_plus_monthly", priceString: "store price" } },
    ] } } });
  });
  afterEach(() => {
    if (old === undefined) delete process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY;
    else process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY = old;
  });

  /** There was room when the screen loaded; another parent filled it before this attempt. */
  function filledMeanwhile(extra: Parameters<typeof api>[1]) {
    let loads = 0;
    return api(room, { ...extra, [`GET /households/${HID}/plan`]: () => ({ body: loads++ ? full : room }) });
  }

  async function submit() {
    await fireEvent.changeText(await screen.findByTestId("pair-name"), "Two");
    await waitFor(() => expect(screen.getByTestId("pair-submit")).toBeEnabled());
    await fireEvent.press(screen.getByTestId("pair-submit"));
  }

  it("offers Plus before anything is submitted", async () => {
    const fake = api(full);
    await renderRouter(routes, { initialUrl: PAIR });
    expect(await screen.findByText(t("plan.limitPhones", { max: 1 }))).toBeTruthy();
    expect(await screen.findByText(/store price/)).toBeTruthy();
    expect(fake.calls.some((c) => c.path === "/phones/claim")).toBe(false);
  });

  it("answers a 402 from claim with the offer, not an error", async () => {
    filledMeanwhile({ "POST /phones/pairing-profile": { body: {} }, "POST /phones/claim": refused });
    await renderRouter(routes, { initialUrl: PAIR });
    await screen.findByTestId("pair-name");
    expect(screen.queryByTestId("phone-limit")).toBeNull();
    await submit();
    expect(await screen.findByTestId("phone-limit")).toBeTruthy();
    expect(await screen.findByText(/store price/)).toBeTruthy();
    // In the card and again by the button, which is at the bottom of a long screen.
    expect(screen.getAllByText(t("plan.limitPhones", { max: 1 }))).toHaveLength(2);
    expect(screen.queryByText(t("error.generic"))).toBeNull();
  });

  it("does the same on the strong setup screen", async () => {
    filledMeanwhile({ "POST /phones/enroll": refused, "GET /age-presets": { body: { presets: [] } } });
    await renderRouter(routes, { initialUrl: "/strong-setup" });
    await fireEvent.changeText(await screen.findByLabelText(t("pair.name")), "Mine");
    await fireEvent.press(screen.getByText(t("profile.self")));
    await fireEvent.press(screen.getByText(t("phoneLanguage.browser")));
    expect(await screen.findByTestId("phone-limit")).toBeTruthy();
    expect(screen.getAllByText(t("plan.limitPhones", { max: 1 }))).toHaveLength(2);
  });

  it("answers a press by the button even when the card was already there", async () => {
    const announce = jest.spyOn(AccessibilityInfo, "announceForAccessibility");
    api(full, { "POST /phones/pairing-profile": { body: {} }, "POST /phones/claim": refused });
    await renderRouter(routes, { initialUrl: PAIR });
    await screen.findByTestId("phone-limit");
    await submit();
    await waitFor(() => expect(screen.getAllByText(t("plan.limitPhones", { max: 1 }))).toHaveLength(2));
    expect(announce).toHaveBeenCalledWith(t("plan.limitPhones", { max: 1 }));
    announce.mockRestore();
  });

  it("drops an earlier refusal once a newer plan has room", async () => {
    let loads = 0;
    api(room, {
      "POST /phones/pairing-profile": { body: {} }, "POST /phones/claim": refused,
      [`GET /households/${HID}/plan`]: () => { loads++; return { body: room }; },
    });
    await renderRouter(routes, { initialUrl: PAIR });
    await screen.findByTestId("pair-name");
    await submit();
    await waitFor(() => expect(loads).toBe(2));
    await waitFor(() => expect(screen.queryByTestId("phone-limit")).toBeNull());
  });

  it.each([PAIR, "/strong-setup"])("says nothing with billing off, however many phones there are (%s)", async (initialUrl) => {
    let loads = 0;
    api(off, {
      "GET /age-presets": { body: { presets: [] } },
      [`GET /households/${HID}/plan`]: () => { loads++; return { body: { ...off, usage: { phones: 5, trusted: 0 } } }; },
    });
    await renderRouter(routes, { initialUrl });
    expect(await screen.findByLabelText(t("pair.name"))).toBeTruthy();
    await waitFor(() => expect(loads).toBeGreaterThan(0));
    expect(screen.queryByTestId("phone-limit")).toBeNull();
    expect(screen.queryByText(/store price|plan/i)).toBeNull();
  });

  it("says nothing about a plan while there is room", async () => {
    api(room);
    await renderRouter(routes, { initialUrl: PAIR });
    expect(await screen.findByTestId("pair-name")).toBeTruthy();
    expect(screen.queryByTestId("phone-limit")).toBeNull();
  });

  it("says that the phones work as before when Plus has ended", async () => {
    api({ ...full, usage: { phones: 3, trusted: 0 } });
    await renderRouter(routes, { initialUrl: "/household" });
    expect(await screen.findByText(t("plan.over", { used: 3, max: 1 }))).toBeTruthy();
    expect(await screen.findByText(/store price/)).toBeTruthy();
  });

  it("says the same on the add-phone screen when over the limit", async () => {
    api({ ...full, usage: { phones: 3, trusted: 0 } });
    await renderRouter(routes, { initialUrl: PAIR });
    expect(await screen.findByText(t("plan.over", { used: 3, max: 1 }))).toBeTruthy();
    expect(screen.queryByText(t("plan.limitPhones", { max: 1 }))).toBeNull();
  });
});
