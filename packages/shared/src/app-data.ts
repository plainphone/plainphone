// SPDX-License-Identifier: Apache-2.0
import type { T } from "@plainphone/i18n/translate";

type AppDataPhone = { status?: { appDataShared?: boolean } | null };

/** The child has not said yes to sharing the list of apps and the minutes (Play edition). */
export function appDataWithheld(phone: AppDataPhone): boolean {
  return phone.status?.appDataShared === false;
}

/** What is missing, what still works on this page, and where it is changed. Null when it is shared or never asked. */
export function appDataNotice(phone: AppDataPhone, page: "phone" | "apps" | "time", t: T): string | null {
  if (!appDataWithheld(phone)) return null;
  return [t("appData.off"), t(`appData.${page}`), t("appData.how")].join(" ");
}
