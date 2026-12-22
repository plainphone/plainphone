// SPDX-License-Identifier: Apache-2.0
// Shown where a phone is added: a free household that is full gets a calm explanation and, in a
// store build, the Familie offer (docs/billing.md). The server still decides.
import { phonesFull } from "@plainphone/shared/billing";
import type { Plan } from "../api/models";
import { useI18n } from "../i18n/I18n";
import { Familie } from "../purchases/Familie";
import { storeKey } from "../purchases/products";
import { Card, Text } from "./ui";

export function PhoneLimit({ hid, plan, refused, reload }: {
  hid?: string;
  plan: Plan | null | undefined;
  /** The server answered 402 for this household's phones. */
  refused: number | null;
  reload: () => Promise<void>;
}) {
  const { t } = useI18n();
  const full = plan ? phonesFull(plan) : false;
  // A plan that says there is room (Familie just started) wins over an earlier refusal.
  if (!full && (refused === null || (plan && plan.plan !== "free"))) return null;
  const max = plan?.limits.phones ?? refused ?? 1;
  return (
    <Card testID="phone-limit">
      <Text>{t("plan.limitPhones", { max })}</Text>
      <Text>{t("plan.freeNever")}</Text>
      {hid && storeKey() && plan?.revenueCat ? <Familie key={hid} hid={hid} reload={reload} /> : null}
    </Card>
  );
}
