<!-- SPDX-License-Identifier: Apache-2.0 -->
# Plainphone for iPhone · Myself

Plainphone adds a short pause before opening selected apps, categories and websites.
It is free, runs on this iPhone and needs no account. The Home Screen stays as it is.
You can turn pauses off immediately or delete Plainphone. Nothing prevents changes to
accounts, the passcode, the clock or app removal.

## Setup and controls

1. Read the explanation and allow individual Screen Time access. Choose **Not now** to
   explore the app with pauses off. After a denial, choose **Try again** or grant access
   under Settings › Screen Time. The switch remembers your choice. A confirmed denial
   stops enforcement until permission returns. While authorization is unknown at startup,
   the app reads the choices without changing the file, shields or schedules. It observes
   authorization changes and checks again each time it becomes active.
2. Start with individual apps or websites. A category can include Messages. The named
   store `myself` shields selected items and category members. The limits are 50 apps,
   50 websites and 50 categories, with up to 50 app and 50 website exceptions. The app
   rejects larger selections. If the store differs after writing, the app checks again
   in the background after half a second. A persistent difference shows a note without
   undoing the change. There is no allowlist or launcher.
3. Choose **Always** or a set of times. Save to start. The main switch turns off the store,
   pending waits, openings and all Myself activities while keeping the choices. Switching on
   restores those choices. An empty selection leaves the switch unchanged.
4. Choose a wait of 5, 10, 20 or 30 seconds and an opening of 5, 10 or 15 minutes.
   Defaults are 10 seconds and 5 minutes. **Not now** closes the shielded app and cancels
   the wait. The first secondary press records a timestamp and defers the response to iOS.
   The text is static. Press again after the wait to open. An early press keeps the wait.
   After 60 seconds the next press starts a new wait.

An exact app or website token opens just that item and exempts it from selected categories.
For an unfamiliar token on an individual shield, Plainphone compares bundle identifiers
or domains when available. Only opaque tokens pass between extensions. If there is no
match, **all individually selected apps or all individually selected sites** open for
the chosen duration. The shield warns about this before the first press. An individual
callback for a category member adds just that exception. With mixed selections, if the
shield context is missing or expired, Plainphone requests a redraw before opening.
For a category token the entire category opens, including its websites.
If the category token matches none of the selections, **all selected categories open**.
Separately selected apps and sites stay paused. Unrecognized tokens share one pending wait
so the shield and action can find it even when iOS sends different tokens.

## Local time and recovery

A window includes its start and excludes its end. Pick the weekdays on which it starts.
For example, Friday 22:00–07:00 includes Saturday morning. Each window must last at least
15 minutes. Equal endpoints cover one full day starting at that time. Local weekday and
minute determine whether a window is active, including on days with skipped or repeated hours.

Overlapping and touching windows merge across midnight and the week boundary. Seven
identical daily periods share one repeating schedule. A fully covered week needs no
boundary events. Of 20 activities, at most 19 are repeating schedules. The editor warns
when the merged plan exceeds that budget.

Openings use absolute deadlines. A single nonrepeating 16-minute schedule starts at the
earliest deadline rounded up to a second, plus two seconds to accommodate early callbacks
and registration delays. Plainphone reads the registered schedule's next interval back.
An activity listed by iOS is accepted even if the next interval is unavailable. If registration
fails, the activity is missing or the start differs by more than a minute, Plainphone retries
with local time instead of UTC. If both attempts fail, the shield stays.

A start callback restores expired shields before scheduling the next deadline. If the
next alarm cannot be registered, the remaining openings close too. Every monitor
callback and return to the app checks actual time again. A clock change can shorten or
extend real elapsed time. Deadlines more than 15 minutes away are discarded. iOS can delay
or miss callbacks, so reopening Plainphone may be necessary.

The app and shield extensions share opaque selections, settings and timestamps through
`group.org.plainphone.app`. File updates use atomic replacement and a nonblocking lock
with a retry budget of about one second off the app's main thread or 150 ms in extensions.
A temporary read or write failure preserves existing shields. Malformed state causes a
reset with a recovery message. The app verifies monitoring before saving an opening and
lifting the shield. It attempts to restore the previous plan if a change fails.

Off sets an independent marker in App Group defaults and clears the store and monitoring
before waiting to update the file. The marker overrides stale enabled data until an explicit
On succeeds. The app reports an error if it cannot confirm the marker. After a restart,
protected data may be unavailable until the first unlock.

## Activity and privacy

The report shows today and the last seven calendar days including today. It sums segment
durations, pickups without app activity and pickups attributed to apps. The five apps with
the most time today appear below the totals. A pickup can happen without an unlock.
When Screen Time is shared across devices, the report may include other iPhones.
Empty periods show **No data yet**. The report extension keeps these values to itself.
There is no widget, analytics, tracking, network client or account.

**Send a message** previews the recipient, subject, text, Plainphone version, iOS version
and model identifier. The user chooses whether to send in their mail app or share using
the system sheet. Plainphone does not send anything itself. About opens the
[privacy policy](https://plainphone.org/privacy/) and
[source code](https://github.com/plainphone/plainphone) through the system URL handler.

## Test on a real iPhone

Use iOS 26 or later with Family Controls and the shared App Group enabled on all five
bundle IDs. The simulator cannot establish these behaviours.

- [ ] Start fresh, skip permission, deny it, grant in Settings and revoke while enabled.
      Confirm the switch stays on through a cold start and a reboot. Restore permission
      without toggling the switch. Try a device without a passcode and test both retry paths.
- [ ] Try one app alone, then several apps and sites without categories. Check the warning
      and which items open. Add a category. Check Safari, category members and
      individually selected items. Check Phone, Messages, unrelated apps and app removal.
      Try each set at 50 and 51 items and check that a rejected edit keeps the prior choices.
- [ ] Try **Not now**, an early second press and an on-time second press. Check the
      displayed app name and whether iOS redraws the deferred shield. Record which token
      the action receives for a category. Try one and several categories. Verify the warning,
      actual scope and a new wait 60 seconds after an abandoned first press.
- [ ] Try all waits and durations, two overlapping openings, a schedule edit, a locked
      phone, a reboot, Low Power Mode and a force quit. Record actual re-shield times.
      Verify the registered interval across midnight in local time with the app closed.
- [ ] Check weekdays, overnight, Sunday rollover, overlapping and touching times,
      the 15-minute minimum, 19 schedules plus an opening and rejection of the 20th.
      Change time zone and clock and check both daylight-saving transitions.
- [ ] Turn off during a wait and during an opening. Check immediate clearing, late monitor
      events and restoring choices. Repeat with a held lock and full disk. Check a callback
      before the first unlock. In a development container corrupt the saved file,
      return to the app and confirm nothing is paused and setup can recover.
- [ ] Compare both totals, pickups and the top five with Screen Time after a day boundary.
      Try two iPhones sharing Screen Time and a phone with no data. Check that the App Group
      contains no usage report.
- [ ] Preview both mail subjects with accents, plus signs and line breaks. Cancel in Mail.
      Check the fallback without a mail handler.
- [ ] Check both About links and verify the published policy covers local iPhone processing.
- [ ] Measure extension memory with large selections. Check shield colors in both appearances.
- [ ] Review all six languages, both appearances, VoiceOver, Reduce Motion and the largest
      accessibility text size on a small iPhone, including the shield and report.
