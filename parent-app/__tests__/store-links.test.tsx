// SPDX-License-Identifier: Apache-2.0
//
// "Rate the app" and "Share the app" in Settings (docs/parent-app.md, "Store links").
import * as SecureStore from "expo-secure-store";
import { fireEvent, renderRouter, screen, waitFor } from "expo-router/testing-library";
import { Linking as NativeLinking, Share } from "react-native";
import { openReview, STORE_LINKS, storeLinks } from "../src/lib/store";
import { fakeApi, ME } from "../test/fakeApi";

jest.mock("expo-linking", () => {
  const actual = jest.requireActual("expo-linking");
  return { ...actual, getInitialURL: jest.fn(async () => null), useLinkingURL: jest.fn(() => null) };
});
// The official build, as app.config.ts marks it (tested in app-config.test.ts).
jest.mock("expo-constants", () => {
  const actual = jest.requireActual("expo-constants");
  const C = actual.default ?? actual;
  return { __esModule: true, default: { ...C, expoConfig: { ...C.expoConfig, extra: { ...C.expoConfig?.extra, officialStore: { ios: true, android: true } } } } };
});

const official = { ios: true, android: true };
const live = { ios: true, android: true };

describe("store links", () => {
  it("opens the App Store review page and shares the page without a country", () => {
    expect(storeLinks("ios", official, live)).toEqual({
      review: "itms-apps://apps.apple.com/app/id6836060652?action=write-review",
      reviewFallback: "https://apps.apple.com/app/id6836060652?action=write-review",
      page: "https://apps.apple.com/app/id6836060652",
    });
  });

  it("opens Google Play for the parent app, never the phone app or an old package", () => {
    const links = storeLinks("android", official, live);
    expect(links).toEqual({
      review: "market://details?id=org.plainphone.parent",
      reviewFallback: "https://play.google.com/store/apps/details?id=org.plainphone.parent",
      page: "https://play.google.com/store/apps/details?id=org.plainphone.parent",
    });
    expect(JSON.stringify(links)).not.toMatch(/org\.plainphone\.app|roadfable|timetrack|timewren|snakkespil/);
  });

  it("links nowhere while a store page is not live", () => {
    expect(storeLinks("ios", official, { ios: false, android: true })).toBeNull();
    expect(storeLinks("android", official, { ios: true, android: false })).toBeNull();
  });

  it("links nowhere from a self-built copy or the web", () => {
    expect(storeLinks("ios", { ios: false, android: true }, live)).toBeNull();
    expect(storeLinks("android", { ios: true, android: false }, live)).toBeNull();
    expect(storeLinks("android", undefined, live)).toBeNull();
    expect(storeLinks("web", official, live)).toBeNull();
  });

  it("falls back to the web page when the store app cannot open the link", async () => {
    const links = storeLinks("android", official, live)!;
    const opened: string[] = [];
    await openReview(links, async (url) => {
      opened.push(url);
      if (url.startsWith("market:")) throw new Error("No Play Store");
    });
    expect(opened).toEqual([links.review, links.reviewFallback]);
  });
});

describe("settings", () => {
  beforeEach(async () => {
    await SecureStore.setItemAsync("pp.session", "pp_s_saved");
    fakeApi({
      "GET /me": { body: ME },
      "GET /health": { body: { ok: true, mail: "smtp" } },
      [`GET /households/${ME.households[0]!.id}/summary-settings`]: {
        body: { enabled: false, byMail: true, byPush: true, actNowOnly: true, day: 0, hour: 18, minute: 0, timeZone: "Europe/Copenhagen", mailEnabled: true },
      },
    });
  });
  afterEach(() => jest.restoreAllMocks());

  it("builds the links for the official iPhone build", () => {
    expect(STORE_LINKS?.review).toBe("itms-apps://apps.apple.com/app/id6836060652?action=write-review");
  });

  it("rates and shares the app from Settings", async () => {
    const open = jest.spyOn(NativeLinking, "openURL").mockResolvedValue(undefined);
    const share = jest.spyOn(Share, "share").mockResolvedValue({ action: "sharedAction", activityType: undefined });
    await renderRouter("./src/app", { initialUrl: "/settings" });
    expect(await screen.findByText("Tell others about Plainphone")).toBeTruthy();
    await fireEvent.press(screen.getByTestId("store-rate"));
    await waitFor(() => expect(open).toHaveBeenCalledWith("itms-apps://apps.apple.com/app/id6836060652?action=write-review"));
    await fireEvent.press(screen.getByTestId("store-share"));
    await waitFor(() => expect(share).toHaveBeenCalledWith({ message: "Plainphone for parents: https://apps.apple.com/app/id6836060652" }));
  });
});
