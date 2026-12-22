// SPDX-License-Identifier: Apache-2.0
import { Platform } from "react-native";
import { HOSTED_SERVER, SERVER_URL } from "../lib/config";
import { getItem, setItem } from "../lib/storage";

export const entitlement = "familie";
export const products = {
  $rc_monthly: { ios: "plainphone_familie_monthly", android: "familie:monthly" },
  $rc_annual: { ios: "plainphone_familie_yearly", android: "familie:yearly" },
};

let existing = false;
export async function rememberInstallation() {
  const key = "pp.beforePlus";
  const flag = await getItem(key);
  existing = flag === null ? Boolean(await getItem("pp.session")) : flag === "yes";
  if (flag === null) await setItem(key, existing ? "yes" : "no");
}

export function storeKey() {
  if (SERVER_URL !== HOSTED_SERVER || existing) return;
  if (Platform.OS === "ios") return process.env.EXPO_PUBLIC_REVENUECAT_IOS_KEY?.trim();
  if (Platform.OS === "android") return process.env.EXPO_PUBLIC_REVENUECAT_ANDROID_KEY?.trim();
}
