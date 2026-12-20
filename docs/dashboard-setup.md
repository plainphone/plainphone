# Dashboard setup for Android

The public guide and **Add phone** in the dashboard start with the same choice. For a new or
reset phone, choose strong mode so Android lets Plainphone protect more settings. For a phone
already in use, choose light mode to keep its data. Both start with a name in the dashboard. Choose the parent PIN in the dashboard
for strong mode and on the phone for light mode.

## Where parents can get stuck

| Point in the flow | What the setup now says or does |
| --- | --- |
| Choosing a mode | Ask about the phone's current state. The strong-mode guide explains backup and reset before any data is erased. The light-mode guide goes straight to its own dashboard flow. |
| Where the rules start (Child phones) | An optional step after the name and profile: pick an age, or "No preset", and keep or switch off the "review the rules" reminder (every 3 months by default). The step says what the age sets before anything is changed; nothing is locked. See [age-presets.md](age-presets.md). |
| Family agreement (Child phones) | An optional, skippable step: a few lines in the child's words and, if the family wants, rules for the adults. Shown on the child's phone. See [family-agreement.md](family-agreement.md). |
| Household time zone | Choose the time zone where the phone will be used before generating the QR code. The list starts with this browser's zone and the zones of Denmark, Sweden, Norway, Germany, Austria, Switzerland and the UK, each shown as a city and its UTC offset. The dashboard uses it for schedules and includes it in the Android setup code. This step is in the browser for both parent apps. |
| Household name | A new household has no name of its own: the dashboards call it "Household" and the phone shows only the parent's masked address when it connects. A parent can name it at any time on the Household page in the browser or the app, and the phone then shows that name too. "Home" is the marker for an unnamed household, so the name form asks for another name, and the server refuses it too (`PATCH /households/{hid}` answers 400 with `code` `household_name_reserved`). |
| Choosing the language | In strong mode, choose the language before generating the QR code. From the parent app, save the choice and continue to the browser to create the QR code. On a Child phone, Android uses the chosen language during setup. **Lock Android language** is on by default and can be changed later. **Use phone language** leaves Android’s setup language in place. |
| Choosing a PIN | Explain what the PIN is for. In strong mode, enter it twice in the dashboard. The salted hash is in the provisioning QR code. In light mode, enter it twice on the phone, where Plainphone hashes it locally. |
| Strong mode and the first Android screen | Ask parents to stop at the first welcome screen and tap the same spot six times. The guide shows the spot and explains Android's organisation-management prompt. |
| Strong mode and Wi-Fi | Offer Wi-Fi in the code or use Android's network picker. Hidden networks, WPA3-only networks and networks with sign-in pages need a separate connection. The QR code includes any entered password, so keep it private. |
| Strong mode and updates | On the phone, tap **Continue** and allow Plainphone to run in the background so it can update itself safely. If skipped, the step appears again the next time Plainphone opens. |
| Strong mode on Android 10–13 | Explain when to choose Plainphone as the default phone app and how to open the app again if the dialog was dismissed. |
| Light mode and APK installation | The QR and link go to a page with the latest APK and Android's **Allow from this source** instructions. After installing, return to the same Chrome tab and use **Open Plainphone** on that page to pass the token to the app. The page still works if Chrome reloads it. Choose who uses the phone, check the masked account and household, then choose and confirm the maintenance PIN. |
| Light mode and Android prompts | Phone, messages and the web filter explain why Android asks. Each required permission has one primary action. Plainphone rechecks after the system screen closes. |
| Light mode and restricted settings | On Android 13+, the default phone app, SMS app and guard steps link to Plainphone’s App info when Android did not grant access. Use **⋮ → Allow restricted settings**, then return and retry. |
| Background operation, location and always-on filter | Put these after the required permissions, with a single action to continue without extras. Battery exemption uses the Android prompt. OnePlus and Xiaomi point to their battery controls in App info. Samsung opens Never sleeping apps when its settings app supports that link. |
| Handoff, weak Wi-Fi and an expired link | The dashboard waits for the phone. In light mode the phone offers a retry if enrollment or the first rules fetch fails, or asks for a new link when the server rejects an unused token. It shows the finish screen after storing the first rules. The dashboard checks expiry locally, including when offline, and shows the first instruction above the code and offers a visible link or copy action where a link exists. When the code runs out, one button makes a new code in place for the same phone (strong mode reuses the PIN already entered). A new link replaces the pending token and PIN after confirmation on a phone that has not paired. |
| After connecting | Offer three direct links for contacts, catalog apps and school hours. |

## When setup settings change

Changing the language or time zone invalidates any unused setup QR code or link for that
phone immediately, even if the dashboard cannot create its replacement yet. An open
dashboard page hides the old code on its next check and offers to make a new one. The
parent app shows a reminder after saving a language change and can open replacement setup
for either mode in the browser. If a strong-mode phone has already scanned a QR code
that the server rejects, the phone asks the parent for a new code and a factory reset
before scanning it during Android setup. This also applies if the server no longer
recognizes the token.

The server binds each token to the server-controlled QR values, including the Android
locale, time zone, calling code and provisioning DNS host. A server configuration
change that makes the saved values stale also hides the QR on the dashboard. Generating a
replacement invalidates the earlier token. The maintenance PIN hash and optional Wi-Fi details
stay in the browser and on the setup phone. Unused QR codes issued before this change
also need to be regenerated. If the server already accepted a code and only its response
was lost, the same phone can still recover the connection during the usual retry window.

## Previous setup walkthrough

The figures below predate phone-side role selection and account review.

Counts come from the screens and their actions. The Android tap counts are walkthrough estimates.
For the strong-mode comparison, start with a new phone on Android 14 or newer and an already
signed-in parent on the public guide. In light mode, the prior public site had no route for phones
already in use, so the prior count starts at the APK download and uses the manual pairing path.
Tap counts include focusing fields and going back from Settings. They exclude typing, sign-in,
scrolling, selecting the default Child profile and vendor-specific extra dialogs.

| Measure | Before | After |
| --- | --- | --- |
| Strong mode, parent screens from dashboard | 3 before connection | 4 from dashboard. From the site the choice is carried through and the dashboard still shows 3. |
| Strong mode, taps from site with Android Wi-Fi selection | About 17 | About 17. The Wi-Fi QR moves the network selection to the parent device. Opening the optional form, focusing two fields and applying it takes 4 taps in place of about 3 on the phone. |
| Light mode, taps to skip all optional steps | 3 | 1 |
| Strong mode, Android confirmation | 6 welcome taps, then Wi-Fi and Android's setup confirmation. On Android 10–13 the default phone app adds another dialog. | Same Android requirements. If the QR supplies compatible Wi-Fi credentials, Android can skip its network picker. |
| Light mode, Android setup screens | 11 steps including 3 optional, plus finish | 11 screens with all options: link and PIN confirmation, 6 required permission steps, 3 optional steps and automatic connection. A finish screen follows. One tap skips the three optional steps. |
| Light mode, required permission taps on Android | About 22 | About 21–22, depending on whether Android accepts the app-specific usage access link. Android still owns both default-app dialogs and the web-filter confirmation. |
| Light mode, download, PIN and pairing actions outside those permissions | About 16, including 7 to install/open, 3 for the PIN and 6 to show, enter and claim the pairing code. | About 16, including 4 on the site/dashboard, 1 to open the scanned link, 6 to install, 2 to return to Chrome and open Plainphone, and 3 to focus both PIN fields and confirm. |
| Light mode, total taps through connection with optional settings skipped | About 41 | About 38–39, including 1 tap to skip the optional steps. The parent chooses and confirms the PIN on the phone, which connects automatically. |
| Dashboard wait after the server marks the phone paired | Strong setup polled every 4 s. The seeded strong-mode transition appeared after 4.31–4.32 s. Manual pairing sent the parent to the phone page after claiming, while the phone polled separately. | Both flows poll every 4 s while visible. Seeded Playwright transitions appeared after 3.80–3.81 s in strong mode and 3.33–3.83 s in light mode. These timings depend on when the fixture changes relative to a poll. |
| Full elapsed time from the public guide | Unmeasured | Targets are under 5 minutes for light mode and under 10 minutes for strong mode. Both await physical-device measurements. |

Always include APK download, install and returns from Settings when timing a real phone. For a reset
phone, log the reset separately as well as the total. For light mode, record whether Chrome already
has installation permission and whether Android asks for restricted settings, since these can add
several taps. Repeat with TalkBack and large text on real Android hardware.

## Screenshots and release checks

Before/after captures of the label, first-instruction and expiry changes (390 px, light and dark, synthetic fixtures) are in [screenshots/ux-setup-handoff](screenshots/ux-setup-handoff/); `capture.mjs` there regenerates them.

[Web screenshots](img/setup/) use a local frontend with synthetic responses. QR codes are covered, and the light-mode screenshots predate the move to on-phone PIN entry. The examples cover the
mode choice, name, PIN, each QR handoff, Wi-Fi, install help, the connected page, and the guides in
light and dark mode, including the previous strong-mode QR screen for comparison. On Android each permission screen uses the app's light or dark theme, a short
instruction, a small settings illustration and a button to open the system prompt or Settings.
The connection screen has a check-mark illustration and shows either progress, retry or renewal.
On Android 11 and newer, background location is granted from App info, as described in the
[Android background location documentation](https://developer.android.com/develop/sensors-and-location/location/permissions/background).
Android system dialogs and the app screens were described from the code. Capture them during
physical-device testing.

Strong mode starts inside Android's provisioning screens. Plainphone cannot report download or
installation progress before it runs. The dashboard waits for an actual enrollment and then shows
the connection. The QR scan confirms the dashboard profile and account. Plainphone applies
policies during provisioning and pairs automatically. Check the informational account screen
when the connection is ready. If the account is wrong, use the maintenance PIN or dashboard
release. On Android 10–13, also confirm the default phone-app dialog and check the phone's
reported lock status. Both parent apps show the app installation warning even when the lock is
intact. Open **Show technical details** to see how long the installation window overran.
On the web filter screen, **What the filter can and can’t do** explains false positives and
exceptions even when the DNS settings fail to load.

When pairing with a code shown on the phone, a lost token response can be retried for up to
24 hours after the server first issues it, until the first rules sync. If light-mode code pairing
expires before the phone connects, remove its entry under **This phone** and pair again with a new code.

Light-mode setup can be undone locally for ten minutes after permissions are finished.
Rebooting closes the window. Test offline undo on a physical phone, then reconnect and check
that the phone disappears from the dashboard and the household gets one notice.

The server applies migration `0013_pairing_confirmation` at startup. This flow requires no
new environment variables. Release an APK containing the
browser-to-app handoff before publishing the light-mode guide and dashboard flow. Test Chrome to
APK to Chrome to Plainphone on Android 10 and Android 13 or newer, including OnePlus, Xiaomi and
Samsung battery settings where available. Use the scripts and manual steps in
[setup-test-phone.md](setup-test-phone.md) for strong-mode hardware checks, and try both a regular
Wi-Fi network from the picker and Wi-Fi in the QR code.

## Battery settings for updates

Strong mode requires Android's battery exemption to update safely. If the dashboard shows
the exemption is missing, open Plainphone on the phone or tap the update notification,
then allow it to run in the background. Once the permission is granted, choose **Update now**
again in the dashboard or parent app.

Some manufacturers apply additional restrictions. If updates still do not run, check how
to allow background activity for Plainphone on [OnePlus](https://dontkillmyapp.com/oneplus),
[Oppo](https://dontkillmyapp.com/oppo), or [Xiaomi](https://dontkillmyapp.com/xiaomi).
On [Samsung](https://dontkillmyapp.com/samsung), check whether Plainphone is on a sleeping
or deep sleeping apps list. The exact settings vary by model and Android version.

## Weekly summary

In **Settings**, **Weekly summary** sends one mail and/or notification a week with, for each
phone, screen time, requests, rule changes and protection news. The last 8 weeks are on the
**Summary** page. Everything can be switched off: the summary, mail, notification and
**Only alert me when I must act**, and each phone has its own **Weekly summary** switch under
**What to show for this phone** (in the dashboard behind **More settings** on the phone's page). The default is Sunday 18:00 in the household's time zone.
Screen time appears for phones that have a time limit. See [docs/weekly-summary.md](weekly-summary.md).

## Rule confirmations and phone health

Open a phone to see **Current rules**. The confirmation time comes from the phone
when it has applied the rules that match the dashboard. The web rule screens also
show this confirmation. A phone that has been silent for longer than its offline
alert time (24 hours by default) appears offline. A phone seen since then
without a confirmation still shows that it is waiting. Changes saved between syncs can be applied together and share a time.
An edit that undoes an earlier change still gets a fresh confirmation. A web
filter change waits for the resolver too. The filter screen shows whether its
settings reached the resolver.
A light phone that confirmed its set-up but never connected has no last contact, so it
gets one reminder (push and mail) two days after it was added, unless offline alerts are off
for the phone. The reminder asks the parent to open Plainphone on the phone or remove it from
the list.
Only the current rules have a confirmation. The dashboard keeps Self changes
waiting for approval visible in their own list.

**Phone health** shows the lock, web filter, default phone app, last contact,
app version and individual Light mode checks. The web filter row distinguishes
server setup from what the phone observed about its own network routing. That
observation cannot confirm which websites are blocked. If the phone has not
reported a check recently, the dashboard says the current state is unknown.
When a problem is confirmed, follow the instructions on the card.

Both features start on. In **What to show for this phone**, switch either one
off in the web dashboard (behind **More settings** on the phone's page) or parent app. The phone picks up the preferences on
its next sync. The rule confirmation switch stops acknowledgment of applied
rules. The health switch hides the additional checks and stops reporting the
extra filter and usage access observations. Phone updates and existing alerts
are still available under **Phone status**. Update the phone app for the new
checks and for the phone to honor the reporting switches.
