// SPDX-License-Identifier: Apache-2.0
//
// "Rate the app" and "Share the app" in Settings (docs/parent-app.md, "Store links").
// Both are buttons the parent taps. The app never asks for a review on its own: no pop-up, no
// prompt after an action, so there is no count of how often it asked.
import Constants from "expo-constants";
import { Linking, Platform } from "react-native";

/** Plainphone for parents in the App Store. */
export const APP_STORE_ID = "6836060652";
/** Plainphone for parents on Google Play. The phone app (org.plainphone.app) is not linked here. */
export const PLAY_PACKAGE = "org.plainphone.parent";

/**
 * Whether the store page is live. Switch a platform on only when its page answers 200, so the app
 * never links to a 404. Checked 2026-12-20: https://apps.apple.com/app/id6836060652 and
 * https://play.google.com/store/apps/details?id=org.plainphone.parent both answered 200.
 */
export const STORE_PAGE_LIVE: Readonly<Record<StoreOs, boolean>> = Object.freeze({ ios: true, android: true });

export type StoreOs = "ios" | "android";

export interface StoreLinks {
  /** Opens the store's own review page. */
  review: string;
  /** For when the store app is missing (an Android phone without Play, the iOS simulator). */
  reviewFallback: string;
  /** The public store page, for sharing. */
  page: string;
}

/**
 * The links for this platform, or null when there is nothing to link to: the web, a page that is
 * not live yet, or a self-built copy with its own bundle ID or package (it is not our store entry).
 */
export function storeLinks(
  os: string,
  official: Partial<Record<StoreOs, boolean>> | undefined,
  live: Readonly<Record<StoreOs, boolean>> = STORE_PAGE_LIVE,
): StoreLinks | null {
  if (os !== "ios" && os !== "android") return null;
  if (!live[os] || official?.[os] !== true) return null;
  if (os === "ios") {
    // No country in the path: the store opens in the parent's own storefront and language.
    const page = `https://apps.apple.com/app/id${APP_STORE_ID}`;
    return { review: `itms-apps://apps.apple.com/app/id${APP_STORE_ID}?action=write-review`, reviewFallback: `${page}?action=write-review`, page };
  }
  const page = `https://play.google.com/store/apps/details?id=${PLAY_PACKAGE}`;
  return { review: `market://details?id=${PLAY_PACKAGE}`, reviewFallback: page, page };
}

/** The links for the running build. */
export const STORE_LINKS = storeLinks(
  Platform.OS,
  Constants.expoConfig?.extra?.officialStore as Partial<Record<StoreOs, boolean>> | undefined,
);

/** Opens the review page in the store app, or in the browser when the store app cannot open it. */
export async function openReview(links: StoreLinks, open: (url: string) => Promise<unknown> = (url) => Linking.openURL(url)): Promise<void> {
  try {
    await open(links.review);
  } catch {
    await open(links.reviewFallback);
  }
}
