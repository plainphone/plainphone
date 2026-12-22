// SPDX-License-Identifier: Apache-2.0
// Shown where a phone is added: a free household that is full gets a calm explanation and, in a
// store build, the Familie offer (docs/billing.md). The server still decides.
import { overPhoneLimit, phonesFull } from "@plainphone/shared/billing";
import { useMemo, useState } from "react";
import type { Plan } from "../api/models";
import { useI18n } from "../i18n/I18n";
import { Familie } from "../purchases/Familie";
import { storeKey } from "../purchases/products";
import { useHouseholdPlan } from "./Billing";
import { Card, type NoticeValue, Text } from "./ui";

/**
 * The phone limit of one household, for a screen that adds phones: `line` is what to say when it is
 * full, and `status` repeats it next to the button once the server has refused an attempt.
 */
export function usePhoneLimit(hid: string | undefined) {
  const { t } = useI18n();
  const { data: plan, reloadQuiet: reload } = useHouseholdPlan(hid);
  // A refusal counts until a newer plan arrives; from then on the plan itself answers.
  const [refusal, setRefusal] = useState<{ max: number; seen: Plan | null | undefined } | null>(null);
  const refused = refusal !== null && (!plan || plan === refusal.seen);
  const over = plan ? overPhoneLimit(plan) : null;
  let line: string | null = null;
  if (over) line = t("plan.over", over);
  else if (refused || (plan && phonesFull(plan))) line = t("plan.limitPhones", { max: plan?.limits.phones ?? refusal?.max ?? 1 });
  // A new object for every refusal, so a screen reader hears each one.
  const status = useMemo<NoticeValue | null>(() => refusal && line ? { tone: "warn", text: line } : null, [refusal, line]);
  return {
    plan,
    line,
    status,
    reload,
    clear: () => setRefusal(null),
    refuse: (max: number) => {
      setRefusal({ max, seen: plan });
      void reload();
    },
  };
}

export function PhoneLimit({ hid, limit }: { hid?: string; limit: ReturnType<typeof usePhoneLimit> }) {
  const { t } = useI18n();
  const { plan, line, reload } = limit;
  if (!line) return null;
  return (
    <Card testID="phone-limit">
      <Text>{line}</Text>
      <Text>{t("plan.freeNever")}</Text>
      {hid && storeKey() && plan?.revenueCat ? <Familie key={hid} hid={hid} reload={reload} /> : null}
    </Card>
  );
}
