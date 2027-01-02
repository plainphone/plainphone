# Privacy

Plainphone keeps as little data as it can, for as short a time as it can
(decision D7 in the spec). This page says exactly what each part stores. It is
the technical basis for the [privacy policy](https://plainphone.org/privacy/) on plainphone.org,
which also covers the parent app and the server. Change the two together.

## The hosted test service during the alpha

`app.plainphone.org` is a test service while Plainphone is in alpha. Its data is kept
during the alpha, with the retention times below. It is never wiped without at least 30 days'
notice, by mail to every account holder and in
[Discussions → Announcements](https://github.com/plainphone/plainphone/discussions/categories/announcements).
The same applies if the test service closes. The notice says what will be deleted and when,
what happens to the phones and how to get out:

- A phone whose server record is gone gets `401 unknown device; pair again` on its next sync
  ([phone-sync.md](phone-sync.md#never-looser-because-of-an-error)). It keeps the last rules,
  including approved contacts and schedules, and 112 always works. The rules can no longer be
  changed remotely.
- Before a wipe: **Release the phone** in the dashboard. On a Myself phone the release waits
  for the key (a delay of up to 72 hours, or the trusted person), so the notice period has to
  cover it.
- After a wipe: Maintenance on the phone with the setup PIN (**Release Device Owner** in strong
  mode, **Switch Plainphone off** in light mode), or **Pair with a parent** for a new account.
  Otherwise a recovery reset, as in the [help pages](https://plainphone.org/help/#recovery).

The [terms of the test service](https://plainphone.org/terms/) say the same, in all six
languages (`site/content/terms.mjs`). Change the two together.

End-to-end encryption is under development. The hosted service is a test
version, and the application server can read the contents described below.
The [encryption specification](encryption.md) describes the planned storage
model and the metadata it will still expose.

## Your own phone: Plainphone Launcher and Plainphone on iPhone

Plainphone Launcher (Android, `org.plainphone.solo`, formerly Plainphone Solo) and the Myself role on
iPhone have no account, no server and no internet code. Android's `INTERNET` permission is not in the
launcher's manifest.

The launcher reads the list of installed apps, including work apps and second copies, to show, search
and open them. With usage access it sees which app is open and when, for pauses, daily limits, screen
time, unlocks and the order of search suggestions. Daily totals are kept for up to 30 days; the
suggestions read the last 14 days each time and store nothing. It checks whether a call is in progress
so the pause can wait, not who is calling.

For each app with a pause or limit it also stores the last opening after a pause and the last warning.
The answer to "Why are you opening this app?" is not stored. Old totals are only cleared while usage access is
on.

Everything chosen (paused apps, times, limits, favourites, folders, names, hidden apps, small errands,
suggestions for the pause, the line to remember, widgets and look) and the daily totals stay in the app's
private storage and are gone when the app is removed. A copy saved to a file holds the choices, with apps by
package name, small errands and the user's own suggestions. It does not hold screen time, widgets or the text
of the line to remember, and it stays where the user put it. Ticking it off deletes the text. Switching the
line off only hides it. Widgets belong to their own apps and may use the internet.

On iPhone the Screen Time numbers are drawn by
Apple's report extension and never reach the app, and the choices can be part of the user's own device
backup. A message to support is sent by the user's own mail app.

## Server and parent app (`app.plainphone.org`)

The server stores accounts, households and the rules for each phone in PostgreSQL.
Sign-in links, sessions and device tokens are stored only as SHA-256 hashes.
The sign-in request answers the same whether or not an address has an account, with one
exception: on the hosted service, when the daily cap on new households is full, a new
address is told to try again tomorrow while a known one gets a link
([operations.md](operations.md#daily-cap-on-new-households)). The same goes for a throwaway
address (a known disposable mail service), which cannot start a new household
([operations.md](operations.md#bot-and-spam-protection)).

| Data | For how long | Where it is set |
|---|---|---|
| Account (email address, language) | until the user deletes it (Settings) | `DELETE /api/me` |
| Rate-limit counters for sign-in, pairing and extended-family links: the limit's name, a keyed hash of the IP address (HMAC-SHA-256 with a server secret and the UTC date, so it changes every day; IPv6 cut to its /64 first), the window and a count. Never the address itself | until the window ends: at most 24 hours | `rate_limit_hits`, sweeper |
| Solved bot challenges: the signature only, so each is used once | 10 minutes, until the challenge expires | `bot_challenges_spent`, sweeper |
| Invitation mails per household: the household and the time, no address | 24 hours | `invite_mails`, sweeper |
| Household, phones and their rules, apps, contacts, schedules, filter settings, key | until the phone is removed or the household's last member deletes their account | `DELETE /api/phones/{pid}`, `DELETE /api/me` |
| The phone's latest status (battery, app version, lock state, DNS host) | each report replaces the last | `PUT /api/device/status` |
| Reset protection (numeric Google account ID per parent and household, and when it was linked) | until the parent disconnects it in Household settings, deletes their Plainphone account, or the household is deleted. A former member's ID is excluded from rules as soon as they leave. Google email addresses and OAuth tokens are not stored for this feature | `frp_accounts`, `DELETE /api/households/{hid}/reset-protection/mine` |
| Latest system check (verdict, hardware key security level, boot state, lock state, patch level and check time) | A negative finding and its timestamp survive an inconclusive check, whose timestamp is recorded separately, including when the server’s certificate verifier is temporarily unavailable. Removing the phone deletes the result and timestamps. An older positive result expires in the dashboard after 48 hours | `PUT /api/device/attestation`. Certificate chains are used in memory for verification and never stored in the database or logs |
| Latest position (one row per phone, no history) | until location is switched off or the phone is removed | `locations` |
| SOS kind, time, battery, delivery channel, acknowledgment and optional position | 30 days or until the phone is removed | `sos_events` |
| Which parent an SOS was sent to by push or mail (no content) | with the SOS event: 30 days or until the phone is removed | `sos_deliveries` |
| Approved SOS parent numbers and the child's SOS callback number | until removed or when the phone is removed | `contacts.sos_parent`, `phones.sos_callback_number` |
| How a hidden SOS was sent (power button, clock, code word) and the code word's text | with the SOS event: 30 days or until the phone is removed | `sos_events.trigger`, `sos_events.message` |
| Quick messages and the child's waiting suggestions | until removed or when the phone is removed | `quick_messages` |
| The id of a quick message sent online (no text, no recipient) | one day, to recognise a retry | `quick_message_sends` |
| The family inbox: quick messages and check-ins the child sent from it, parent replies with the name the parent signed with, delivery and device receipts | the newest 50 per phone, at most 30 days | `family_messages` |
| Extended family contacts: the name the parent typed, the contact group, the hashes of the single-use link and of the person's browser session, and when the child and the person said yes or no or the child blocked them ([extended-family.md](extended-family.md)) | until a parent removes the person or the person leaves; declined and expired invitations 30 days | `extended_contacts`, sweeper |
| Conversations between the child and an extended contact: the child's quick messages, the person's short replies, device receipts. Parents cannot read them; the server can | the newest 50 per person, at most 30 days, deleted with the person | `extended_messages` |
| A location snapshot the child chose to share: one position, the recipient and the end | one per phone, replaced by the next, deleted after one hour, when snapshots are switched off, or when its recipient is removed or blocked | `location_snapshots`, sweeper |
| Location mode (off, find, checkin, always) and the end of "always" | until the phone is removed; the end is cleared when "always" ends | `phones.location_mode`, `phones.location_always_until` |
| "Ring the phone" and "Are you okay?" (times, the answer, and for "Call me" an approved contact's number; one of each kind per phone) | replaced by the next one; deleted a day after it ended | `safety_requests`, sweeper |
| Pending changes on a Self phone | while pending, then 30 days | sweeper, `CHANGE_HISTORY_DAYS` |
| Address book suggestions from a Child phone (display names and international phone numbers) | pending names and numbers until review, removal from the synced address book, or the parent turning suggestions off. Reviewed numbers stay until the phone is removed to prevent repeat suggestions | `contact_suggestions`, `PUT /api/device/contact-suggestions` |
| Requests from a phone (an app package name, or a contact's name and number) | while open, then 30 days after they are decided. Only where the answer came from is added (`decided_via`: a parent, or the phone with the parent PIN). The PIN itself never leaves the phone | sweeper, `REQUEST_HISTORY_DAYS` |
| Requests for more time (the app or the daily limit, the day, the optional reason the child wrote, the answer and which parent gave it) | 30 days after they were asked, or until the phone is removed | `more_time_requests`, sweeper, `MORE_TIME_HISTORY_DAYS` |
| Push subscriptions (endpoint at the browser's push service, `p256dh` and `auth` keys, a label such as "Chrome · Android"; or an APNs/FCM token) | until the parent turns them off, removes the device or signs out on it, the push service answers 404/410, 20 sends in a row fail, or the account is deleted | `push_subscriptions`, `DELETE /api/notifications/subscriptions/{sid}` |
| Per parent and phone: notifications muted (one row when off) | until switched back on, the phone is removed or the account is deleted | `notification_mutes` |
| Per phone (shared by its parents): hours of silence before an alert, and when the last offline alert went out | until the phone is removed | `phones.offline_alert_hours`, `phones.offline_alerted_at` |
| Weekly summary input: minutes of use per app and day, and counts of protection, offline, check-in and rule-change events (no free text). Only for phones whose "Weekly summary" switch is on | 21 days, or until the phone is removed | `phone_usage_days`, `summary_events`, sweeper |
| Weekly summaries (per household and week: phone names, app labels and the counts above) | 8 weeks, or until the household is deleted. A removed phone's name and numbers stay in the summaries already built, until they expire | `household_summaries`, sweeper |
| Household invitations: the invited address, used to check that only an account with that address accepts it (another account is refused, and the invitation stays) | deleted when accepted; otherwise 1 day after they expire (7 days) | sweeper, `INVITE_GRACE_DAYS` |
| Login links | 1 day after they expire | sweeper |
| Sessions | until they expire (60 days) or the user logs out | sweeper |
| Pairings (holds a not yet collected device token in clear text) | 1 day | sweeper |
| ClientIDs the DNS filter must forget | until the DNS service confirms the delete | `dns_deletions`, sweeper |
| Database backups | 30 nightly copies on the hosted service; the sample `compose.yaml` keeps 14 daily and 8 weekly | Dokploy backup (hosted), `backup` service in `compose.yaml` |
| The server's own error log: no personal data. A failed database query is logged with its error code only, never its values, and email addresses in other error messages are replaced | the platform's log retention | `server/src/lib/log.ts` |

The Android call log and SMS/MMS history stay on the phone. Contact suggestions
are off for every Child phone until a parent turns them on in the dashboard.
When enabled, only names and international phone numbers are sent to the parents
in the household. Suggestions use the authenticated HTTPS API and PostgreSQL,
like existing approved contacts. This path does not use end-to-end encryption.
A successful read updates pending suggestions from up to 2,000 of the most
recently updated contacts. Turning suggestions off stops uploads and deletes
undecided names and numbers from the live database. Approved contacts and the
reviewed numbers used to prevent repeat suggestions remain. On Self phones,
the address book stays local and only numbers and names explicitly selected as
favourites are sent as rule changes.

Notifications go to the browser's push service (Google FCM, Apple, Mozilla or
Microsoft; only these hosts are accepted). The payload is encrypted for the
device (RFC 8291) and signed with our VAPID key (RFC 8292), so the push service
sees only the endpoint, the time and the size. Alerts about removed protection
and quiet phones also go out by email to every household member who has not
muted the phone.

While the dashboard or the parent app is open, it keeps a live connection to our server
([live-updates.md](live-updates.md)). The events on it hold only ids (which phone, which SOS,
request or message), never names, texts or positions, and they are not logged or stored; the
last few minutes of them sit in memory so a dropped connection can catch up.

IP addresses are never stored. Rate limits that must survive a restart keep a keyed hash
that changes every day (above); the others hold addresses in memory only. The bot challenge
on the sign-in form is a small puzzle the dashboard or the app solves itself: no third party,
no cookie, nothing about the device. The full rules for deletion,
including what happens to a household with two parents, are in
[account-deletion.md](account-deletion.md).

## DNS filter (`dns.plainphone.org`)

Every web address a phone looks up passes through the filter. That is
sensitive, so the filter is set up to forget it.

| Data | Stored? | For how long | Where it is set |
|---|---|---|---|
| Which domains a phone looked up (query log) | **No.** The query log is switched off, and every phone is also excluded from it (`ignore_querylog`) in case it is switched on by mistake | not kept | `querylog.enabled: false`, `file_enabled: false`, `size_memory: 0` |
| The phone's IP address | **No.** AdGuard Home anonymizes client IPs (cuts off the host part) before they reach its statistics or logs | not kept | `dns.anonymize_client_ip: true` |
| Counters (number of queries, number blocked, top domains, top ClientIDs) | Yes, as totals only, without IP addresses | 24 hours, then deleted | `statistics.interval: 24h` |
| The phone's ClientID and profile (child or self, adult content on/off, its own allowed and blocked domains) | Yes. This is the filter's configuration | until the phone is removed | `AdGuardHome.yaml`, backups below |
| Backups of that configuration | Yes | the last 14 daily copies, so a removed phone is gone from backups after 14 days | ppdns backup, in the server's data volume and in object storage in the EU (Hetzner, Helsinki) |
| Server logs | Only start-up, errors and list updates. ppdns logs API calls without the ClientID. AdGuard Home's verbose log, which would contain queries, is off | the platform's log retention | `log.verbose: false` |

The ClientID is a random 20-character string. It is not derived from a phone
number, a name or a device id, and the filter has no way to link it to a
person. Only the Plainphone server knows which ClientID belongs to which
account.

What the filter sends onwards:

- **Upstream DNS.** Allowed lookups are resolved through [Quad9](https://quad9.net/privacy/policy/) (Switzerland; no logging of IP addresses) over encrypted DNS-over-HTTPS, with Cloudflare as a fallback. They see the domain and the filter server's address, never the phone's. EDNS Client Subnet is off, so no part of the phone's IP address is passed on.
- **No lookups by AdGuard.** AdGuard Home's safe-browsing and parental-control services (which ask AdGuard's servers about hashed domains) are off. Reverse DNS, WHOIS and ARP lookups of clients are off.
- **Blocklists** are downloaded from GitHub and oisd.nl. That request contains nothing about phones.

Hosting: one server at Hetzner in Germany (Nuremberg). The admin interface and
the management API are not reachable from the internet, only over a private
network (Tailscale).

If you run the filter yourself ([self-hosting-dns.md](self-hosting-dns.md)),
these settings come with the first configuration ppdns writes.

## The website (`plainphone.org`)

The website sets no cookies. It counts visits with our own Umami at `stats.mahoje.dk`, on a server
in the EU. No other part of Plainphone is counted.

| Data | Stored? |
|---|---|
| Page address with its query string (including campaign tags) and title, referring address, browser, operating system, device type, screen size, language, approximate location (country, region, city), time | Yes |
| IP address | **Not in the statistics.** Used for the location and, hashed with the browser's user agent and a secret, for a session id. Umami's [database schema](https://github.com/umami-software/umami/blob/master/prisma/schema.prisma) has no field for it |

Umami [keeps visits until someone deletes them](https://docs.umami.is/docs/faq), and no time limit has been set yet.

See [Visit statistics](../site/README.md#visit-statistics) for where the script is.

## Help lines

Plainphone does not send help-line call or SMS records to its server or to the
parent dashboard. Help-line numbers are excluded from the parent-facing
blocked log. Using the Help screen, including opening catalogue links there,
does not contribute to screen time or usage reports.
Time spent viewing a protected site in a separate browser counts as browser
use. See [Help lines](policies.md#help-lines) for when Android hands off links.
Android can still show calls in its own recent calls and keep SMS conversations
on the phone. The reply window uses a timestamp stored only on the phone, and
Help SMS notifications are hidden on the lock screen. Leaving a Help page
clears its WebView cookies and site storage. Calls, messages and websites are
subject to the provider's own privacy practices.

ppdns allows the verified help and information sites through the web filter and
excludes the allowed domains from DNS statistics. Third-party chat services
are matched by exact hostname. As with other lookups, ppdns does not keep a
query log.

## SOS

A Child phone can send an SOS with its battery and, when location is enabled,
one position. It goes to household parents. Emails and push alert parents to
open Plainphone. Native push goes through Apple's or Google's push service, which carries the alert text and route
to the parent's device. If the server is unreachable, the
phone can send an SMS with the location link to selected parent numbers.
Parents' mail, notifications and SMS are stored by their own apps. Opening
the map link shares the coordinates with Google Maps. See [SOS](sos.md).

## Location on the phone and on the map

How the four location modes work, and what the phone shows the child, is in
[location.md](location.md). In short: a child's phone starts with "Find and an unanswered
\"Are you okay?\"", never "always on"; each single position shows a short notice on the
phone; "always on" shows an ongoing notification and a line on Plainphone's own screen.

The PWA draws the map with MapLibre GL and tiles from OpenFreeMap (`tiles.openfreemap.org`,
OpenStreetMap data). The tiles are loaded only on the location page, and that request tells
OpenFreeMap the area and the parent's IP address. The server's CSP allows that one origin
(`MAP_TILE_ORIGIN` in `server/src/app.ts`). "Drive there" links hand the coordinates to Google
Maps or Apple Maps only when the parent taps them.

## Trusted people and setup codes

A trusted person can see which phone and account they help, pending changes and
the names of the rules they can approve. The helper account receives no
location, messages, contacts, browsing or usage history. A trusted invitation
grants no household membership. Any data the owner explicitly shares through
a separate feature follows that feature's access rules. The dashboard decodes
QR codes in the browser. It sends the code needed for the selected action to
Plainphone, and keeps camera images on the device.

A **Set up like me** code contains a link to a 15-minute snapshot of time limits,
schedules, app choices and web filter categories. It excludes contacts, domain
exceptions, location, history and the key. Importing the snapshot creates no
relationship between the two accounts.

## Billing (switched off)

**Draft for review before store launch.** For in-app subscriptions, Apple or Google handles payment. RevenueCat, our US data processor, uses the household ID, purchase history and technical device information to verify and restore Plus across your family’s phones. We use EU Standard Contractual Clauses for the transfer. We do not send your email to RevenueCat or use purchase data for advertising.

RevenueCat subscriptions are managed in the original app store. Deleting a household does not cancel renewal.
When a household is deleted, the server also deletes its customer in RevenueCat (household ID and
purchase history there), see [account-deletion.md](account-deletion.md).

The hosted service does not charge anything yet: billing is off until a trial with families is
done, and self-hosted servers keep it off ([billing.md](billing.md)). When it is on, the server
stores:

| Data | For how long | Where it is set |
|---|---|---|
| The household's plan (free or paid), who granted it (RevenueCat, Google Play, Stripe or by hand) and until when | with the household | `households.plan`, `plan_source`, `plan_until` |
| The app and original transaction IDs (RevenueCat), subscription id (Stripe) or purchase token (Google Play), the Stripe customer id, the product and the subscription's status | until the household is deleted; only legacy direct subscriptions are cancelled automatically | `billing_subscriptions` |
| Provider event ids and their type (no content), so a retried webhook is handled once | kept | `billing_events` |
| A paid early unlock on Myself: amount, currency, status, the provider's checkout or order id and payment reference, and when consent, payment, unlock, delivery, withdrawal and refund happened | kept as a purchase record, as bookkeeping law requires; the links to the phone, household and account become empty when those are deleted | `early_unlocks` |

Card numbers and other card data are never sent to or stored by Plainphone. Payments are handled
by Apple or Google for subscriptions and by Stripe or Google Play in legacy mode. Receipts for an early unlock and for a
withdrawal are mailed to the account's address. A name typed into the withdrawal form is only
written into that receipt and is not stored.
