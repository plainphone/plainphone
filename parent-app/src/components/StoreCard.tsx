// SPDX-License-Identifier: Apache-2.0
import { Share } from "react-native";
import { useI18n } from "../i18n/I18n";
import { openReview, type StoreLinks } from "../lib/store";
import { Button, Card, Text } from "./ui";

/** "Rate the app" and "Share the app" in Settings. Shown only when the store page is live. */
export function StoreCard({ links }: { links: StoreLinks }) {
  const { t } = useI18n();
  return (
    <Card testID="store-card">
      <Text variant="heading">{t("store.title")}</Text>
      <Text variant="muted">{t("store.help")}</Text>
      <Button kind="secondary" title={t("store.rate")} testID="store-rate"
        onPress={() => void openReview(links).catch(() => undefined)} />
      <Button kind="secondary" title={t("store.share")} testID="store-share"
        onPress={() => void Share.share({ message: t("store.shareMessage", { url: links.page }) }).catch(() => undefined)} />
    </Card>
  );
}
