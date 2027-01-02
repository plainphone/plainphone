<!-- SPDX-License-Identifier: Apache-2.0 -->
# Plainphone for iPhone · Myself

Plainphone adds a short pause before opening selected apps, categories and websites.
It is free, runs on this iPhone and needs no account. The Home Screen stays as it is.
You can turn pauses off immediately or delete Plainphone. Nothing prevents changes to
accounts, the passcode, the clock or app removal.

## Setup and controls

1. Read the explanation and allow individual Screen Time access. Choose **Not now** to
   explore the app with pauses off. After a denial, enable access in iPhone Settings under
   Screen Time and return to Plainphone.
2. Use Apple's picker. Try Social, or pick individual apps and sites for finer control.
   The named store `myself` uses only selected tokens. Phone, Messages and other unselected
   apps are left alone. There is no allowlist or launcher.
3. Choose **Always** or a set of times. Save to start. The main switch turns off the store,
   pending waits, openings and all Myself activities while keeping the choices. Switching on
   restores those choices. Losing permission turns pauses off at the next foreground check.
4. Choose a wait of 5, 10, 20 or 30 seconds and an opening of 5, 10 or 15 minutes.
   Defaults are 10 seconds and 5 minutes. **Not now** closes the shielded app and cancels
   the wait. The first secondary press records a timestamp and defers the response to iOS.
   The text is static. Press again after the wait to open. An early press keeps the wait.

When iOS supplies an app or website token, Plainphone temporarily removes just that token
and exempts it from selected categories. When iOS supplies only a category token the whole
category can open, including its websites. Separately selected apps and sites stay paused.
Select individual apps to avoid opening a category.

## Local time and recovery

A window includes its start and excludes its end. Pick the weekdays on which it starts.
For example, Friday 22:00–07:00 includes Saturday morning. Each window must last at least
15 minutes. Equal endpoints are invalid. Local weekday and minute determine whether a
window is active, including on days with skipped or repeated hours.

Overlapping and touching windows merge across midnight and the week boundary. Seven
identical daily periods share one repeating schedule. A fully covered week needs no
boundary events. Of 20 activities, at most 19 are repeating schedules. The editor warns
when the merged plan exceeds that budget.

Openings have absolute deadlines. A single nonrepeating 16-minute schedule **starts**
at the earliest deadline, rounded up to the next second. Its start callback restores
expired shields and schedules the next deadline. Every monitor callback and every return
to the app checks actual time again. Replacing schedules and receiving early callbacks
cannot end an opening early. A clock change can shorten or extend real elapsed time.
iOS can delay or miss callbacks, so reopening Plainphone may be necessary.

The app and shield extensions share opaque selections, settings and timestamps through
`group.org.plainphone.app`. Updates use a file lock and atomic replacement. Unreadable
state clears protection and shows a recovery message. If iOS rejects a schedule change, Plainphone restores the
previous plan. If recovery also fails it clears the store. Return to the app to retry. A restart can delay access until the first unlock.

## Activity and privacy

The report shows today and the last seven calendar days including today. It sums segment
durations, pickups without app activity and pickups attributed to apps. The five apps with
the most time today appear below the totals. A pickup can happen without an unlock.
Empty periods show **No data yet**. The report extension keeps these values to itself.
There is no widget, analytics, tracking, network client or account.

**Send a message** previews the recipient, subject, text, Plainphone version, iOS version
and model identifier. The user chooses whether to send in their mail app or share using
the system sheet. Plainphone does not send anything itself.

## Test on a real iPhone

Use iOS 26 or later with Family Controls and the shared App Group enabled on all five
bundle IDs. The simulator cannot establish these behaviours.

- [ ] Start fresh, skip permission, deny it, grant in Settings and revoke while enabled.
      Confirm the switch and recovery text on return. Re-enable and check token validity.
- [ ] Select one app, one category and one domain. Check Safari, category members and
      individually selected items. Check Phone, Messages, unrelated apps and app removal.
- [ ] Try **Not now**, an early second press and an on-time second press. Check the
      displayed app name and whether iOS redraws the deferred shield. Record which token
      the action receives for a category. Verify the category warning and actual scope.
- [ ] Try all waits and durations, two overlapping openings, a schedule edit, a locked
      phone, a reboot, Low Power Mode and a force quit. Record actual re-shield times.
- [ ] Check weekdays, overnight, Sunday rollover, overlapping and touching times,
      the 15-minute minimum, 19 schedules plus an opening and rejection of the 20th.
      Change time zone and clock and check both daylight-saving transitions.
- [ ] Turn off during a wait and during an opening. Check immediate clearing, late monitor
      events and restoring choices. In a development container corrupt the saved file,
      return to the app and confirm nothing is paused and setup can recover.
- [ ] Compare both totals, pickups and the top five with Screen Time after a day boundary.
      Try a phone with no data. Check that the App Group contains no usage report.
- [ ] Preview both mail subjects with accents, plus signs and line breaks. Cancel in Mail.
      Check the fallback without a mail handler.
- [ ] Review all six languages, both appearances, VoiceOver, Reduce Motion and the largest
      accessibility text size on a small iPhone, including the shield and report.
