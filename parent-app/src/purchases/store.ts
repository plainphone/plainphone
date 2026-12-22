// SPDX-License-Identifier: Apache-2.0
import { client, unwrap } from "../api/client";
import type { Plan } from "../api/models";
import { Platform } from "react-native";
import sdk, { type PurchasesPackage } from "react-native-purchases";
import { entitlement, products, storeKey } from "./products";

type SDK = typeof sdk;
let queue = Promise.resolve();
let configured = false;

// Serialize identity changes with purchases, including while a store sheet is open.
function withFamily<T>(hid: string, operation: (sdk: SDK) => Promise<T>) {
  const task = queue.then(async () => {
    const apiKey = storeKey();
    if (!apiKey || !hid) throw new Error("Store unavailable");
    if (!configured) {
      sdk.configure({ apiKey, appUserID: hid, deviceIdentifierCollectionMode: sdk.DEVICE_IDENTIFIER_COLLECTION_MODE.MANUAL_ONLY });
      configured = true;
    }
    await sdk.logIn(hid);
    return operation(sdk);
  });
  queue = task.then(() => undefined, () => undefined);
  return task;
}

export function offers(hid: string) {
  return withFamily(hid, async (sdk) => {
    const list = (await sdk.getOfferings()).all.default?.availablePackages ?? [];
    const platform = Platform.OS === "ios" ? "ios" : "android";
    return list.filter((p) => Object.entries(products).some(([id, ids]) =>
      id === p.identifier && ids[platform] === p.product.identifier && p.product.priceString));
  });
}

export function purchase(hid: string, pkg?: PurchasesPackage) {
  return withFamily(hid, async (sdk) => {
    if (pkg) {
      const current = await unwrap<Plan>(client.GET("/households/{hid}/plan", { params: { path: { hid } } }));
      if (current.plan === "plus") return true;
      if (!current.billing || !current.revenueCat || current.plan !== "free") throw new Error("Plan unavailable");
    }
    const info = pkg ? (await sdk.purchasePackage(pkg)).customerInfo : await sdk.restorePurchases();
    return Boolean(info.entitlements.active[entitlement]);
  });
}
