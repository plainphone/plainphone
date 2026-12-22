// SPDX-License-Identifier: Apache-2.0
import { useState } from "react";
import { errorMessage, PageTitle, Switch } from "../components/ui";
import { AppUpdates } from "../components/AppUpdates";
import { ServerMoveToggle } from "../components/ServerMoveToggle";
import { useI18n } from "../i18n/I18n";
import { api, type Phone } from "../lib/api";
import { PhoneDisplayPreferences, usePhone } from "./Phone";
import { PhoneSupport } from "./PhoneSupport";

/**
 * The phone's less frequent settings, off the overview so a new phone's page stays short (#289):
 * app updates, what to show, faster rule updates, help and support, and moving to another server.
 */
export function PhoneMorePage() {
  const { t } = useI18n();
  const { phone, setPhone, notify } = usePhone();
  return (
    <>
      <PageTitle sub={t("phone.moreIntro")}>{t("phone.more")}</PageTitle>
      {phone.pairedAt && <AppUpdates phone={phone} setPhone={setPhone} notify={notify} />}
      <PhoneDisplayPreferences />
      <PushWakeups />
      <PhoneSupport phone={phone} setPhone={setPhone} notify={notify} />
      {phone.pairedAt && <ServerMoveToggle />}
    </>
  );
}

/** How the server wakes the phone for a rule change: a push, or the phone's own polling. */
function PushWakeups() {
  const { t } = useI18n();
  const { phone, setPhone, notify } = usePhone();
  const [changing, setChanging] = useState(false);
  if (phone.pushWakeups === undefined || phone.releaseRequestedAt) return null;

  async function change(settings: { pushWakeups: boolean } | { preferUnifiedPush: boolean }) {
    setChanging(true);
    try {
      setPhone(await api.patch<Phone>(`/phones/${phone.id}`, settings));
    } catch (err) {
      notify({ tone: "error", text: errorMessage(err, t) });
    } finally {
      setChanging(false);
    }
  }

  return (
    <section className="section stack-sm" aria-label={t("phone.pushWakeups")}>
      <Switch checked={phone.pushWakeups} busy={changing}
        label={t("phone.pushWakeups")} description={t("phone.pushWakeupsHelp")}
        onChange={(enabled) => void change({ pushWakeups: enabled })} />
      {phone.pushWakeups && phone.preferUnifiedPush !== undefined ? (
        <Switch checked={phone.preferUnifiedPush} busy={changing}
          label={t("phone.pushGoogleFree")} description={t("phone.pushGoogleFreeHelp")}
          onChange={(enabled) => void change({ preferUnifiedPush: enabled })} />
      ) : null}
      <p className="muted">{t(!phone.pushWakeups ? "phone.pushPolling" : phone.status?.pushProvider === "fcm"
        ? "phone.pushFcm" : phone.status?.pushProvider === "unifiedpush" ? "phone.pushUnified"
        : phone.status?.pushProvider === "none" ? "phone.pushPolling" : "phone.pushWaiting")}</p>
    </section>
  );
}
