# Light mode: Plainphone as an ordinary app

Light mode puts Plainphone on a phone that is already in use: no factory reset or Device Owner. The dashboard offers a QR code or setup link. It is weaker than strong mode, and the parent's dashboard says exactly how (spec
D2 and scope 3). This page is the reference for how it works, how to install it, what can be
got around, and which Google Play policies each part touches.

## One APK, two modes

The same APK does both. Provisioned by QR as Device Owner it runs in strong mode; installed
normally it runs in light mode. The mode follows from what Android granted
(`light/Mode.kt`), so nothing needs configuring and a strong-mode phone can never drop into
light mode by mistake.

Why not a build flavor: a second APK doubles the releases, the signing and the testing, and the
two modes share almost all code (rules, contacts, time limits, sync). The Calls and
Messages tabs show history from Android once the required roles and permissions
are granted. Parents can opt in to Child contact suggestions in the dashboard's Contacts
section, including during setup. With Android contacts access, the phone sends
names and numbers for review. Self phones can grant contacts
permission to see local contacts and choose favourites when finishing setup or
later from Contacts. In Messages, an unrestricted Self phone can also start a
text to a number outside the address book. See [Contacts](contacts.md) and
[Privacy](privacy.md).
A Play build later will
be a flavor that leaves out what Play does not accept in a consumer app (see the table below);
the code is already split so that is a build setting, not a rewrite.

## What protects the phone

| Protection | How | Without it |
|---|---|---|
| Web filter | The default Plainphone VPN carries only DNS and intercepts well-known public resolvers. Private DNS uses Android’s system resolver and keeps the VPN slot free. Both use the phone’s own DNS-over-TLS address ([light-mode-vpn.md](light-mode-vpn.md)) | Missing or unverified filter. The dashboard shows the phone’s report |
| App list | An accessibility service (Plainphone guard) sees which app comes to the front. An app the parent has not allowed, or whose time is used up, is sent home and a calm Plainphone screen is shown instead. In [open mode](open-mode.md) only the apps on the block list are sent home | Apps open freely. The parent is told |
| Guarding Plainphone itself | The same service closes Plainphone's own Settings screens: its accessibility, VPN, device admin, usage access and default-app pages, its app info page (uninstall, force stop, clear data), the uninstall dialog (not the update dialog, so new Plainphone APKs install), and the VPN disconnect dialog. It matches actions (uninstall, deactivate, always-on…) next to Plainphone's name, not page titles, so Network & internet and the Apps list stay usable. The maintenance PIN opens a 30-minute window; repairing a protection (Today > Fix it) asks for it first | Plainphone can be switched off from Settings |
| Uninstall | A device admin receiver (`LightAdminReceiver`). Android will not uninstall an active device admin, so it has to be switched off first, and that screen is guarded. The Google Play edition has no device admin: there the guard's closing of the uninstall screens is the only barrier ([play-edition.md](play/play-edition.md#no-device-admin)) | Plainphone can be uninstalled from the launcher |
| Approved contacts | The phone and SMS roles via Android's own `RoleManager` dialogs, like strong mode on Android 10-13. Child phones block other numbers if the dashboard setting is on. It starts on for new light pairings and off for already paired light phones. Self phones can limit calls and SMS to favourites during schedules. Emergency numbers always work. If the rules cannot be read, outgoing calls go only to the parents and emergency numbers, and an incoming SMS from anyone else is held for the parents' review ([contacts](contacts.md#when-the-rules-cannot-be-read)) | Calls and SMS are unfiltered. The parent is told |
| Time limits | Usage access (`UsageStatsManager`), counted on the phone and evaluated offline ([time-limits.md](time-limits.md)) | Time limits do not count. The parent is told when limits are set |
| Find | Runtime location permission, "allow all the time" | No position |

The guard also looks again when the rules change (a sync, a used-up limit), and whenever an app's window gains focus, even when the guard already took that app for the one in front: an app that is already open and is started again (moved to the front over its stop screen) can come with only that focus change on Android 14, and the stop screen's own window events can arrive after it. 1.5 seconds after each stop screen for an app, the guard reads the active window itself and stops the app again if it is still in front, and the 30-second tick reads the active window too instead of trusting the last event (emulator run 45047940235: a player started again 150 ms after its stop screen stayed open). A blocked app can also keep playing in picture-in-picture, which Android reports only as a window-list change. On every window-list change and every tick the guard looks for windows in picture-in-picture mode whose app the plan blocks (or whose time is used up) and that have no active emergency opening. It then asks the window to dismiss itself and shows the stop screen, which also sends Home (`light/PipGuard.kt`). A floating app is never taken for the app in front, so its stop screen does not press Home for it as if it were. On Android 10 the window does not always name its app: System UI answers for a floating window and lays its own menu over it, so the window reads as System UI, and a window can have no readable content while it enters picture-in-picture. The guard remembers which app each recent window showed and counts such a window as that app; System UI's separate menu window, and a window with no readable content while an app floats, count as the app last seen floating, and a window never seen before as the app that was in front (Home and Android's own launcher chooser aside), since only that app can enter picture-in-picture (emulator runs 45042386185 and 45047940235: the window read as `com.android.systemui` and the blocked player floated on; run 45125434098: the menu window read as unreadable, so the player counted as gone and was stopped again). Android 14 closes the window on that request (seen on the emulator). Android 10 refuses it (emulator run 45125434098), and per AOSP sources so do Android 11 to 13: Android hands every action on a floating window to System UI, and per AOSP sources System UI accepts the dismiss only on one special node id (`ROOT_NODE_ID`) that no window reports to an accessibility service and that no public API can name. The guard then builds a node with that id for each of the app's floating windows (`light/PipRootNode.kt`, from the node's parcel, whose leading fields are the same on Android 10 to 13) and sends the dismiss to it. Per AOSP sources, System UI answers by removing the floating task, as its own close button does; no emulator or device has shown this yet. Right after a window floats in, though, Android 10's System UI shows its close menu for 3.5 seconds and takes no dismiss meanwhile: the menu switches off the connection that answers for the floating window (per AOSP 10 sources; emulator runs 45135133026 and 45133584798, where the player floated on over its stop screen until the next tick). So after every dismiss the guard looks again by itself, 0.5, 1.5, 3.5, 7.5 and 15.5 seconds later, without waiting for a window event, and dismisses again while the window still floats. When System UI refuses, the guard does not start the app (see below) but waits for those re-checks. Only when no dismiss could be sent at all, or when the window still floats after the last re-check, the guard starts the blocked app's launcher entry. Android brings a floating app back to full screen when the start matches the task's own intent (Android 10 and later), and the stop screen covers it there; when the start does not match (the app was opened another way), Android 10 adds a second activity to the floating task instead and nothing expands (emulator run 45125434098). For the next 5 seconds the guard covers that app without pressing Home, and the stop screen does not count as the user leaving the app, because a video app answers either one by floating again. The stop screen and the expand come once per window, and the dismiss request is repeated on each re-check and each later event or tick while the window still floats. Android 10 can also stop listing the floating window the moment System UI's close menu goes away, while the app plays on in it (emulator run 51953685423: the guard saw no window, and Android still had the player pinned and visible 37 seconds later). So when a window on Android 10 leaves the list after it refused the dismiss, the guard starts the app's launcher entry under its stop screen in the same way. It waits 2 seconds, and until 6 seconds after Home was last pressed, because Android holds back app starts for 5 seconds after Home without an error (AOSP 10 sources). It tries up to three times, 6 seconds apart, until the app comes to the front or usage events show that it closed. If the app then floats again and is lost from the list again, usage events show that too, and the guard tries again 30 seconds after the last start; without usage access it takes the start to have worked. Without usage access the guard cannot see that it closed, so an app whose window the child closed in that time can open under the stop screen; the guard then gives up after a minute, or at an emergency opening of the app, and the window can float on. Locking the screen while the guard waits can look like the app closing, and then the guard does not start it. An app whose player is a separate activity can also float on: the start then brings its main screen to the front, not the player. A call in progress (112 included) is never pushed aside: the window is looked at again after the call. Closing the window does not depend on Plainphone being the Home app. The dismiss through System UI's node is built from Android 10's sources and checked by unit tests against the Android 10 to 13 frameworks; on a device it still has to be confirmed on Android 10 to 13, and on other makers' picture-in-picture windows ([bypass checklist](bypass-checklist.md), L-T8). The guard logs each picture-in-picture window it sees (package, window id and layer, and the app it counts it as when that differs), each dismiss (on the window's own root and through System UI, with the window id) and expand with its result, each stop screen, and each time the active window shows a different app than the window events said, under the `Plainphone` log tag.

The guard always subscribes to window state and window list changes. In light mode it also listens for content changes while any interactive window belongs to Settings, an installer or the VPN dialog, or when the window list is empty or a window's package is unknown. This includes maintenance and split screen. Settings and installer window state changes get an immediate check and, if it does not send Back successfully, a fallback within 150 ms. Returning focus to a protected window queues a check, even if its package is temporarily unknown. The guard verifies that the active root matches a queued package or a queued window whose package is now known to be protected. Further events leave the first check's deadline in place. A successful Settings or installer Back clears the queued check so the next window can be checked immediately.

The guard closes the VPN disconnect dialog only when the active window belongs to its package. If the active window lags or Android rejects Back, retries run at 50, 150, 300, 600 and 1,000 ms from the first attempt. The active VPN dialog is checked before any Settings or installer text is read. A successful VPN Back cancels the remaining retries. Android's event notification timeout is zero. On Android 13 and later, VPN-only checks and window package lookups skip descendant prefetch. Settings and installer tree checks use Android's default accessibility cache and prefetch behavior. The 30-second time-limit tick runs only while the screen is interactive.

Every protection is a step in the lock. A missing one is a failed policy, so `lockIntact` is
false and the parent sees which one. The phone also reports `mode: "light"` and a
`protections` object in `PUT /device/status` ([sync-api.md](sync-api.md)).

## What the child sees when an app is closed

The guard's calm screen (`BlockedScreen`) says why the app is closed and what the child can do
next, in the same shape for every reason: the reason as a title, one sentence with the next
available step, **Call or message a parent** above the main action, **Back to start**.
The parent route cannot be switched off. A missing or unknown reason gets the neutral "This is not
available right now" instead of blaming the child. The screen is static: no animation, countdown
or vibration. Daily time limits reset at local midnight, so the screen says "tomorrow".
When the time is used up, the screen also offers one friendly action, **Ask for more time**,
with an optional short reason, and then shows what became of the request. The parents can switch
it off per phone. See [more-time.md](more-time.md).

## Releasing from the dashboard

A parent can switch light mode off from the dashboard with **Release the phone**. The next sync
reads `release: true`, switches Plainphone off the same way the maintenance screen does, and
tells the server, which then removes the phone from the dashboard. The phone reports nothing
about the protections going, since the parent asked for it. See
[sync-api.md](sync-api.md#releasing-the-phone).

## The parent is told when protection is removed

- **VPN switched off:** `onRevoke` fires in the running app, which syncs at once and reports the
  missing filter.
- **Private DNS changed:** Plainphone checks the new settings on sync and reports when the filter can no longer be verified.
- **Guard switched off:** the service's `onUnbind` starts a sync with the new status.
- **Device admin switched off:** `onDisabled` starts a sync.
- **Plainphone uninstalled, force stopped or the phone in safe mode:** the phone stops reporting.
  The server marks it offline; the push to the parent is part of the push work (pp-data).
- The 15-minute background sync reports the full protections list either way.

## What can be got around

Light mode adds friction. It is not a lock, and the dashboard says so:

1. **Apps are closed after they open, not hidden.** The icon is there, and a quick child sees the
   first frame before the guard closes it.
2. **Factory reset** from Settings is allowed by Android (the guard does not block the reset
   screen, because a parent may need it). Plainphone is gone afterwards; the parent sees the phone
   go offline.
3. **Safe mode** starts the phone without third-party apps, so without Plainphone. Restarting
   normally brings it back.
4. **Uninstalling** needs device admin switched off first. The guard closes those screens, but it
   relies on reading screen text; an unusual Settings layout or a language the guard does not know
   may slip through. The parent is told.
5. **New apps can be installed.** The guard blocks a new app the moment Android announces it, until the parent allows it.
6. **Default phone and SMS app** can be changed in Settings > Default apps (the guard closes that
   screen when it shows Plainphone). Then calls and SMS are unfiltered until Plainphone is chosen
   again; the parent sees it.
7. **Private DNS** set to a hostname in strict mode sends lookups past the VPN. Plainphone
   detects it (`LinkProperties.getPrivateDnsServerName`) and reports it as a missing protection.
8. **Incognito and other browsers.** Chrome's managed configuration (no incognito, no secure-DNS
   bypass) needs Device Owner. In light mode only the DNS filter applies; other browsers are blocked
   like any app the parent has not allowed.
9. **adb and a computer** get around everything, as in strong mode before the lock.
10. **The date and time** can be set by hand (strong mode forces automatic time). It moves
    nothing: school time, bedtime, modes and time limits run on the server's time, see
    [The phone's clock](#the-phones-clock). When the rules have school time, bedtime or time
    limits, the step "automatic date and time" still fails while the clock is set by hand, so
    the parent sees it. This is a protection check, not a feature, so it has no switch of its
    own: it goes away with those rules, and a phone on wifi alone still gets automatic time from
    the network. A maintenance unlock and the PIN lockout also run on the time since boot, so
    changing the clock neither keeps an unlock open nor shortens a lockout.

## The phone's clock

In light mode the child can set the date and time by hand. Everything that decides whether
something is locked therefore runs on a **trusted time** instead (`time/TrustedClock.kt`):
school time, bedtime, silent bedtime, modes and their contact groups, the day for time limits
and more-time asks, the month for [emergency openings](emergency-openings.md), and the day and
deadline of a catalog install window.

- **At every sync** the phone stores the server's time (the `X-Server-Time` header on every
  `/device/*` answer, or the `Date` header from an older server) together with the time since
  boot and which boot it is. An error answer from the server counts too.
- **In the same boot** the trusted time is that server time plus the time since, on the boot
  clock. The boot clock keeps running while the phone sleeps and the user cannot change it. The
  phone's own clock is ignored, so moving it forward or back changes nothing.
- **After a restart without a sync** the phone only knows a lower bound: the last moment it knew
  before the restart plus the time since the restart. That moment is updated (at most once a
  minute) whenever the phone checks the time: screen on, an app coming to the front, a window or
  midnight alarm, a sync. A phone left untouched and offline only remembers the last check, so
  the lower bound can lag behind. The real
  time lies between that and the phone's clock, but at least 12 hours above the lower bound,
  because the phone may have been off and its clock may be set back. **Any window that may be on
  somewhere in that range counts as on**, and with several windows only what all of them allow
  stays open. Counting (which day, which month) uses the lower bound, so no count starts again
  early. The first sync after the restart brings the exact time back. 112, the parents and the
  help lines are never part of this: calls and texts to them work in every window
  ([always-reachable.md](always-reachable.md)).
- **Before the first server time ever** (just after an update, before its first sync) the phone
  uses its own clock, as before.
- **Strong mode** forces automatic time, so it keeps using the phone's clock.
- The alarm for the next window change runs on the boot clock too, so moving the clock does not
  move it.

When the phone's clock is more than 10 minutes from the server's time, the parents see a calm
note once on the phone's page ("The phone's clock shows the wrong time. School time, bedtime and
limits still follow the real time."). It is told again only after the clock has been right for a
while (within 2 minutes) and moves again. It never loosens anything. The note has no switch of
its own: like the "automatic date and time" check it is a protection signal, not a feature. It
changes nothing on the phone and comes once per move, so a family that sets the clock by hand
on purpose sees it once, not on every check.

There is no switch for the trusted time: it is how the parent's own windows and limits are kept,
and each of those can be turned off. Android stamps usage events with the phone's clock, so for
time limits the start of the trusted day is moved onto the phone's clock before counting; Android
shifts its stored usage when the clock changes, so the count follows. Check that on a real phone
(bypass checklist, L-T3).

## Installing it (no reset)

1. In the dashboard, choose **Add phone → It is already in use**. Choose the profile, give the
   phone a name and create a setup link. Open it in Chrome on the phone being set up.
2. Download and open the APK. If Android blocks installation, open **Settings**, enable **Allow
   from this source**, go back and tap **Install**. Return to the same Chrome tab and tap
   **Open Plainphone**.
3. On **Whose phone is this?**, choose **Child** or **Myself**, then review what will be managed
   before agreeing to continue. **Parent** opens the dashboard with no Android permissions. It
   also offers setup for your own phone. **Myself** uses the existing Self profile: stricter
   rules take effect when the phone next connects, and looser rules wait for the key.
4. Check the masked account and household on the phone before confirming. **Not you? Cancel**
   removes the unfinished phone entry. For a setup link, enter the maintenance PIN twice on the
   phone to confirm. If you opened Plainphone directly from the installer, choose your local PIN
   and show a pairing code. Open the dashboard, confirm the preselected profile, and then confirm
   the masked account on the phone.
5. Follow the default phone and SMS app, web filter, usage access, uninstall protection and guard
   steps. On Android 13 or later, if Android blocks the phone app, SMS app or guard as a restricted
   setting, open **App info** from Plainphone, tap **⋮ (top right) → Allow restricted settings**,
   return to Plainphone and retry the step. The menu depends on the Android version and manufacturer.
   See [Android's restricted settings help](https://support.google.com/android/answer/12623953).
   The help is a short numbered list and is kept on the phone, so it is still there if Plainphone
   is closed and reopened. If a runtime permission (notifications or location) was declined, the
   screen says so; once Android stops asking (a second decline, or "don't ask again"), the step
   becomes a list that leads through **App info → Permissions**, with **Try again** and, for
   optional steps, **Not now** with one line on what skipping costs. A step that Android reports
   as done clears its own help.
   On **Myself**, **Back** goes one screen at a time and keeps every choice (other VPN, undo
   time, key). The last screen summarises the undo time and the key: the wait in hours or, for a
   trusted person, that changes wait for the key's own delay until they accept.
6. Background operation, location and always-on VPN are optional. For always-on VPN, leave
   **Block connections without VPN** off. The filter only carries DNS lookups
   ([light-mode-vpn.md](light-mode-vpn.md)). After installation, you can turn off Chrome's
   **Allow from this source** in Android settings.

**Undo setup** is available without a PIN on the finish and Today screens for the chosen window (ten minutes by default) after
light-mode setup completes. The phone saves the window length, the boot count and the elapsed
time since boot at completion. Changing the clock has no effect. Rebooting closes the window.
The maintenance PIN and dashboard release remain available.

Tapping **Undo setup** switches off the app guard and DNS filter on the phone, even offline.
The phone saves completion and any accepted undo and retries the reports after reconnecting.
The dashboard shows the reported end time when known. The server accepts light-mode undo
reports whenever they arrive. If a report arrives more than 48 hours after the recorded
window closed, the household notice says it arrived late. Plainphone keeps its device
administrator until the server acknowledges the undo or confirms the phone is already gone.
Android then allows normal uninstallation. Android still lets someone manually deactivate a light-mode device administrator.
If you remove it yourself and uninstall before the phone reconnects, the report cannot be sent.

When the server receives the report, it removes the phone from the dashboard and queues the
protection-removed notice in the same database transaction. Delivery runs in the background and is retried if a
configured mail or push provider is unavailable. Before sending, the server checks that the
recipient still belongs to the household. Android keeps its default Phone and SMS apps
selected until you change them in Settings or uninstall Plainphone.

In light mode, the phone already enforces protection locally. A time-boxed window measured by
the phone's monotonic clock is as trustworthy as the rest of light mode. The server uses the
report to remove the phone and tell the parent.

Device Owner mode starts through the Android welcome screen on a new or reset phone.
The dashboard QR scan confirms the chosen profile and account, and Plainphone applies policies
during provisioning. It pairs automatically and shows the masked account and household when
connected. Use the maintenance PIN or dashboard release if the account is wrong.

See [dashboard setup](dashboard-setup.md) for the handoff and hardware checks.

## Google Play policies per part

The Play edition 0.1.22 was sent to Google on 3 December 2026 and rejected on 8 December 2026
([play/play-edition.md](play/play-edition.md#the-disclosures)). The full review, with the policy
pages, risks and the recommendation (light mode on Play only as a reduced edition, later), is in
[play/policy-review.md](play/policy-review.md). In short, what each part would need:

| Part | Play policy | Needed |
|---|---|---|
| `VpnService` DNS filter | VpnService policy: only for apps whose core purpose needs it; parental control is an accepted use | VPN declaration in Play Console, privacy policy describing the DNS-only tunnel |
| Accessibility service (guard) | Accessibility API policy: non-accessibility uses must be disclosed and consented in the app, and declared | Prominent in-app disclosure (the guard step does this), Play Console declaration, review |
| Device admin (`LightAdminReceiver`) | Malware policy: "don't use device admin features to block uninstallation"; no parental control exception found (deprecated policies are also refused for ordinary apps on Android 10+, hence only `force-lock`) | Left out of the Play build ([play-edition.md](play/play-edition.md#no-device-admin)); the guard protects the settings pages under the accessibility exception |
| Phone and SMS roles | SMS and Call Log permissions policy: only the default phone or SMS app, or a listed exception | Permissions declaration form; default handler is the qualifying use |
| Background location | Location permissions policy: a clear in-app disclosure and a feature the user expects | Declaration form, a short video of "Find" |
| `QUERY_ALL_PACKAGES` | Package visibility policy: permitted uses are device search, antivirus, file managers and browsers; parental control is not listed | Replace with a `<queries>` element for launcher apps in a Play build |
| `PACKAGE_USAGE_STATS` | Usage access is a special permission granted by the user | Disclosure in the time-limits step |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Allowed only when the app's core function breaks otherwise; "safety app" for families is an acceptable use | Justification in the review notes (filtering calls and rules in the background, no FCM) |
| Family | Families policy and the "parental control" app category | Teacher Approved is not needed; ads are none anyway |
| Monitoring (Stalkerware policy) | Apps that send a child's data to parents must declare `isMonitoringTool` and show a persistent notification | Manifest flag and notification in a Play build |
| Self-updates | Device and Network Abuse policy: a Play app may only update through Play | Leave the self-updater out of a Play build |

R3 in the spec stays: a review can take weeks and may be refused, which is why the APK path ships
first.

## Tailscale and work VPNs

Plainphone VPN is the default light-mode web filter. Turn on **Private DNS** in
the phone’s **Web filter** settings in the dashboard or parent app to free
Android’s VPN slot. A light-mode Myself setup also asks about other VPNs.
A paired Myself phone uses its key to approve a switch in either direction.

On the phone, open Plainphone setup. If Plainphone was the always-on VPN, turn
off **Block connections without VPN** and **Always-on VPN** for Plainphone in
Android’s VPN settings. Return to Plainphone and copy the filter address once
the configured DNS service has confirmed it. Open Android
**Settings**, then **Network & internet**, then **Private DNS**. Choose
**Private DNS provider hostname**, paste the address and save. Keep the
address private. It gives anyone who knows it access to that filtering policy.

In Tailscale, turn off **Use Tailscale DNS settings**. MagicDNS names will no
longer resolve. Check the phone’s reported filter status while your other VPN
is connected. Work VPNs may use their own DNS or prevent Android from reaching
the filter. See [how the check works](light-mode-vpn.md#private-dns-and-other-vpns).
