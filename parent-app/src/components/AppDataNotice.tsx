// SPDX-License-Identifier: Apache-2.0
import { appDataNotice } from "@plainphone/shared/app-data";
import { useI18n } from "../i18n/I18n";
import { Notice } from "./ui";

/** The child does not share the list of apps and the minutes (Play edition): what is missing, and what still works. */
export function AppDataNotice({ phone, page }: { phone: Parameters<typeof appDataNotice>[0]; page: "phone" | "apps" | "time" }) {
  const { t } = useI18n();
  const text = appDataNotice(phone, page, t);
  return text === null ? null : <Notice tone="info" text={text} />;
}
