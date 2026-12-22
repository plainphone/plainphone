// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { Share } from "react-native";
import { useI18n } from "../i18n/I18n";
import { openReview, type StoreLinks } from "../lib/store";
import { Button, Card, LiveStatus, type NoticeValue, Text } from "./ui";

/** "Rate the app" and "Share the app" in Settings. Shown only when the store page is live. */
export function StoreCard({ links }: { links: StoreLinks }) {
  const { t } = useI18n();
  const [notice, setNotice] = useState<NoticeValue | null>(null);
  const rate = () => {
    setNotice(null);
    openReview(links).catch(() => setNotice({ tone: "error", text: t("store.rateError") }));
  };
  // Closing the share sheet resolves (dismissedAction), so only a real failure lands in catch.
  const share = () => {
    setNotice(null);
    Share.share({ message: t("store.shareMessage", { url: links.page }) })
      .catch(() => setNotice({ tone: "error", text: t("store.shareError", { url: links.page }) }));
  };
  return (
    <Card testID="store-card">
      <Text variant="heading">{t("store.title")}</Text>
      <Text variant="muted">{t("store.help")}</Text>
      <Button kind="secondary" title={t("store.rate")} testID="store-rate" onPress={rate} />
      <Button kind="secondary" title={t("store.share")} testID="store-share" onPress={share} />
      <LiveStatus notice={notice} onClose={() => setNotice(null)} />
    </Card>
  );
}
