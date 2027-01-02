// SPDX-License-Identifier: Apache-2.0
import { BLOCK_UNKNOWN_STEPS, callsUnfiltered } from "@plainphone/shared/call-filter";
import { useI18n } from "../i18n/I18n";

/** Anyone can call and text this child (Play edition): said plainly, with what the phone itself may be able to do. */
export function CallFilterNotice({ phone, page }: { phone: Parameters<typeof callsUnfiltered>[0]; page: "pair" | "phone" | "contacts" }) {
  const { t } = useI18n();
  if (!callsUnfiltered(phone)) return null;
  return (
    <aside className="notice notice-warn">
      <div>
        <p className="row-title">{t("callFilter.line")}</p>
        <p>{t(`callFilter.${page}`)}</p>
        <details className="details">
          <summary>{t("callFilter.blockTitle")}</summary>
          <ol>{BLOCK_UNKNOWN_STEPS.map((key) => <li key={key}>{t(key)}</li>)}</ol>
          <p>{t("callFilter.blockNote")}</p>
        </details>
      </div>
    </aside>
  );
}
