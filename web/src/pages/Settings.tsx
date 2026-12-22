// SPDX-License-Identifier: Apache-2.0
import { type FormEvent, useState } from "react";
import { Link, useNavigate } from "react-router";
import { Field, errorMessage, LiveStatus, type Notice, PageTitle } from "../components/ui";
import { useI18n } from "../i18n/I18n";
import { api, ApiError, type Phone } from "../lib/api";
import { clearAccountState, useMe, useSession } from "../lib/session";
import { disablePush } from "../lib/push";
import { LiveSettings } from "../components/LiveSettings";
import { WeeklySummarySettings } from "../components/WeeklySummarySettings";
import { NotificationsSection } from "./Notifications";
import { planNowKey } from "@plainphone/shared/billing";
import { usePlan } from "./Plan";

export function SettingsPage() {
  const { t } = useI18n();
  const plan = usePlan();
  const now = plan?.billing ? planNowKey(plan) : null;
  return (
    <>
      <PageTitle>{t("settings.title")}</PageTitle>
      <NotificationsSection />
      <LiveSettings />
      <WeeklySummarySettings />
      {now ? (
        // Only while the server has billing on: the plan replaces the old "free for now" promise.
        <section className="section" aria-labelledby="plan-h">
          <h2 id="plan-h">{t("plan.settingsTitle")}</h2>
          <p>{t(now)}</p>
          <p><Link to="/plan">{t("plan.settingsLink")}</Link></p>
        </section>
      ) : (
        <section className="section" aria-labelledby="free-promise-h">
          <h2 id="free-promise-h">{t("settings.freeTitle")}</h2>
          <p>{t("settings.freePromise")}</p>
        </section>
      )}
      <AccountSection />
    </>
  );
}

function AccountSection() {
  const { t } = useI18n();
  const me = useMe();
  const { refresh } = useSession();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [email, setEmail] = useState("");
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<Notice | null>(null);
  const [blocking, setBlocking] = useState<Phone[]>([]);
  const matches = email.trim().toLowerCase() === me.user.email;

  async function del(e: FormEvent) {
    e.preventDefault();
    if (!matches) return;
    setBusy(true);
    setNotice(null);
    setBlocking([]);
    try {
      await api.del("/me", { confirmEmail: email.trim() });
      // The server dropped the subscription rows; the browser's own subscription goes too. Only
      // after the delete went through, so a refused delete (409) keeps SOS notifications on.
      await disablePush(null).catch(() => undefined);
      clearAccountState();
      // Leave the protected page before the session state turns anonymous.
      navigate("/login", { replace: true, state: { deleted: true } });
      await refresh();
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        // Name the phones that stand in the way, with a link to each.
        const ids = new Set(err.data?.selfPhoneIds ?? []);
        const { phones } = await api.get<{ phones: Phone[] }>("/phones").catch(() => ({ phones: [] as Phone[] }));
        setBlocking(phones.filter((p) => ids.has(p.id)));
        setNotice({ tone: "error", text: t("settings.deleteSelfFirst") });
      } else {
        setNotice({ tone: "error", text: errorMessage(err, t) });
      }
      setBusy(false);
    }
  }

  return (
    <section className="section" aria-labelledby="account-h">
      <h2 id="account-h">{t("settings.account")}</h2>
      <p>{t("settings.signedInAs", { email: me.user.email })}</p>
      <div className="danger-zone">
        {open ? (
          <form onSubmit={del} noValidate className="stack-sm">
            <ul>
              <li>{t("settings.deleteAccount")}</li>
              <li>{t("settings.deleteShared")}</li>
              <li>{t("settings.deletePhones")}</li>
              <li>{t("settings.deleteSubscription")}</li>
            </ul>
            <Field label={t("settings.deleteConfirmLabel")}>
              {(p) => (
                <input
                  {...p}
                  type="email"
                  inputMode="email"
                  autoComplete="off"
                  spellCheck={false}
                  autoFocus
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                />
              )}
            </Field>
            <LiveStatus notice={notice} onClose={() => setNotice(null)} />
            {blocking.length > 0 && (
              <ul className="plain-list">
                {blocking.map((p) => (
                  <li key={p.id}>
                    <Link to={`/phones/${p.id}`}>{p.name}</Link>
                  </li>
                ))}
              </ul>
            )}
            <div className="actions">
              <button type="submit" className="btn btn-danger" disabled={busy || !matches}>
                {t("settings.deleteYes")}
              </button>
              <button type="button" className="btn btn-secondary" onClick={() => setOpen(false)} disabled={busy}>
                {t("app.cancel")}
              </button>
            </div>
          </form>
        ) : (
          <button type="button" className="btn-link btn-link-danger" onClick={() => setOpen(true)}>
            {t("settings.delete")}
          </button>
        )}
      </div>
    </section>
  );
}
