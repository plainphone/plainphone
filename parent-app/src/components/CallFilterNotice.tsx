// SPDX-License-Identifier: Apache-2.0
import { BLOCK_UNKNOWN_STEPS, callsUnfiltered } from "@plainphone/shared/call-filter";
import { useI18n } from "../i18n/I18n";
import { Disclosure } from "./parts";
import { Notice, Stack, Text } from "./ui";

/** Anyone can call and text this child (Play edition): said plainly, with what the phone itself may be able to do. */
export function CallFilterNotice({ phone, page }: { phone: Parameters<typeof callsUnfiltered>[0]; page: "pair" | "phone" | "contacts" }) {
  const { t } = useI18n();
  if (!callsUnfiltered(phone)) return null;
  return (
    <Stack>
      <Notice tone="warn" text={`${t("callFilter.line")} ${t(`callFilter.${page}`)}`} />
      <Disclosure title={t("callFilter.blockTitle")}>
        {BLOCK_UNKNOWN_STEPS.map((key, i) => <Text key={key}>{`${i + 1}. ${t(key)}`}</Text>)}
        <Text>{t("callFilter.blockNote")}</Text>
      </Disclosure>
    </Stack>
  );
}
