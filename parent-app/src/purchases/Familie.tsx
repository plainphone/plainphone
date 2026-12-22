// SPDX-License-Identifier: Apache-2.0
import { useEffect, useRef, useState } from "react";
import type { PurchasesPackage } from "react-native-purchases";
import { Button, Text, useLoad } from "../components/ui";
import { useI18n } from "../i18n/I18n";
import { offers, purchase } from "./store";

export function Familie({ hid, reload }: { hid: string; reload: () => Promise<void> }) {
  const { t } = useI18n();
  const packages = useLoad(() => offers(hid), [hid]);
  const pending = useRef(false);
  const [status, setStatus] = useState<"busy" | "waiting" | "empty" | "failed" | null>(null);
  useEffect(() => {
    if (status !== "waiting") return;
    const timers = [1000, 3000, 8000, 20000].map((ms) => setTimeout(() => void reload(), ms));
    return () => timers.forEach(clearTimeout);
  }, [status, reload]);

  async function submit(pkg?: PurchasesPackage) {
    if (pending.current) return;
    pending.current = true;
    setStatus("busy");
    try {
      const active = await purchase(hid, pkg);
      setStatus(active || pkg ? "waiting" : "empty");
      await reload();
    } catch (e) {
      setStatus((e as { userCancelled?: boolean })?.userCancelled ? null : "failed");
    } finally {
      pending.current = false;
    }
  }

  const disabled = status === "busy" || status === "waiting";
  return (
    <>
      {packages.data?.length ? <>
        <Text variant="heading">{t("plan.plusTitle")}</Text>
        <Text>{[t("plan.plusPhones"), t("plan.plusTrusted"), t("plan.plusSupport")].join(". ")}</Text>
        <Text variant="small">{t("plan.autoRenew")}</Text>
        {packages.data.map((pkg) => (
          <Button key={pkg.identifier} disabled={disabled}
            title={t(pkg.identifier === "$rc_monthly" ? "plan.monthly" : "plan.yearly", { price: pkg.product.priceString })}
            onPress={() => void submit(pkg)} />
        ))}
      </> : null}
      <Button kind="secondary" disabled={disabled} title={t("plan.restore")} onPress={() => void submit()} />
      {status ? <Text accessibilityLiveRegion="polite">{t(`plan.${status}`)}</Text> : null}
      {status === "waiting" ? <Button kind="secondary" title={t("plan.refresh")} onPress={() => void reload()} /> : null}
    </>
  );
}
