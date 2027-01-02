<!-- SPDX-License-Identifier: Apache-2.0 -->
# Plainphone Launcher

Plainphone adds a short pause before selected apps on an adult’s own Android phone. It includes local screen time, a widget and an optional text launcher. It needs no account or internet connection. Turn it off with one switch, or uninstall it normally.

## Build

Use JDK 17 or newer and Android SDK 37. From `android/`, run

```sh
./gradlew --no-daemon --max-workers=4 :solo:assembleDebug :solo:testDebugUnitTest
./gradlew --no-daemon --max-workers=4 :solo:lintRelease :solo:assembleRelease :solo:bundleRelease
```

Debug unit tests write screenshots to `solo/build/screenshots/`. Release builds use R8. They are unsigned unless `PLAINPHONE_SOLO_UPLOAD` points to a properties file outside the repository containing `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Use an absolute keystore path.

## Access

- Usage access provides foreground events and screen-time totals. Time in front per app over the last two weeks also orders search suggestions. Plainphone does not store it.
- Display over other apps allows the pause to appear and provides a fallback when Android blocks a background activity launch.
- Foreground service and special use keep the watcher running while enabled with chosen apps. Optional notifications show a quiet switch-off action.
- Boot completed restores the chosen state. The home role is requested only when enabling the optional launcher.

## Store screenshots

Run `./gradlew --no-daemon --max-workers=4 :solo:testDebugUnitTest --tests '*StoreScreenshotTest' --rerun-tasks` from `android/`. The test renders six light screens with fictional data at 1080 × 1920 for each of `en`, `da`, `sv`, `nb`, `de` and `fr`. Find the numbered PNGs in `solo/build/store/<locale>/`.

## Getting started

Plainphone is a voluntary pause for an adult’s own phone running Android 10 or later. Pick apps, choose a schedule and grant usage and display access. The initial suggestions include installed social media apps. YouTube is offered separately from the preselection. Messaging apps are never preselected.

## How a pause works

A pause lasts 5, 10, 20 or 30 seconds. The optional question needs a nonblank answer. The answer stays in memory only. Back and **Not now** return home. After dismissal, Plainphone waits for a new foreground event before showing another pause. Reopening the app immediately starts a fresh pause. Leaving restarts the wait. Continuing allows 5, 10 or 15 minutes for that app, including time spent elsewhere. Changing the clock cannot extend an opening. Restarting the phone ends it. If the app is still in front at expiry, the pause returns. If the opening runs out while you are away for at most a minute, coming back is quiet until one minute after expiry, once per opening. When a call starts during the opening, both minutes count from the end of the call. **Not now**, a used daily limit and a restart of Plainphone or the phone give no quiet minute. A display change keeps the current wait and answer.

An app can also have a daily time limit, with or without a pause and at any hour. When the time is used, the pause screen says so and offers **Not now** or 5 more minutes after the usual wait, as often as you like. It never locks the app. A used limit also ends an ordinary opening. One quiet notification per app and day comes about 5 minutes before.

Schedules follow local wall time. The end is exclusive. A window from Friday at 22:00 to 07:00 includes Saturday morning. Matching start and end times cover one local day from the chosen start. A repeated hour follows the same rule twice, and skipped local minutes never occur.

Plainphone watches foreground events while the screen is unlocked. It checks every half second during scheduled hours and every five seconds outside them. After a limit is used, it checks every half second for the rest of the day. Limits use the same events as screen time. Plainphone reads them once a day at the start, and then only while an app with a limit is in front: at most every five minutes, and when the warning or the limit seems due. While the display is on but locked, Plainphone checks the lock once a second without reading usage events. It stops polling when the display goes off. Android may delay or omit events, prevent background launches or stop the service. Plainphone reads resumed and paused activities with a 12-second overlap and checks again before launching. After two failed launches Plainphone can show an overlay if the selected activity is still in front. If Android refuses to start the watcher, Plainphone shows a separate status and retries when reopened or on a widget update.

Plainphone checks Android audio mode, active ringtone and communication playback, and activity names associated with calls. Pauses stay off for five seconds after call audio ends. An incoming call can still be missed, especially on silent phones. Split screen, other profiles and delayed events can also make foreground detection unreliable.

Plainphone skips system essentials such as launchers, the default dialer and messaging app, the keyboard, camera and emergency components. It never replaces call or message handling. Browser sites cannot be paused individually. Plainphone provides no lock or tamper resistance. Android Settings can stop or uninstall it at any time.

## Controls and local data

The main switch and notification action turn off the watcher and disable the optional home component. The selected apps and settings stay saved. Turning Plainphone on again can require confirming the home role. Android controls which launcher is used after disabling the component and may show a chooser. No other default apps change.

The screen-time view counts the union of foreground intervals, excluding launchers, System UI and Plainphone. Screen off, lock and shutdown end intervals. Unlocks count keyguard-hidden events and can read zero without a screen lock. Estimates start at the first available event. A stopped activity ends use if it has no earlier pause awaiting a stop. Overlapping apps can each appear in the top five. Local midnight divides days, including daylight-saving changes. The launcher uses cached totals for up to five minutes and refreshes its app list on package changes. The widget and optional home line can show today’s totals even when pausing is off, while usage access remains granted.

Android retains usage events for a limited time. Missing history appears as **No data**. Partial days are estimates. Plainphone keeps up to 30 completed days of totals and preserves higher previously measured values. It keeps settings, selected packages and timed openings in private preferences. It does not save raw usage events or top-app lists. Android backup is disabled. Clear app data or uninstall to erase the stored information.

Plainphone has no internet permission. **Send a message** previews the version and device information, then hands a draft to the mail app or share sheet. Sending is your choice. The privacy policy and source links in **About and privacy** open in your browser.

The optional home screen can show up to two widgets from other apps, and none at first. Android asks before each app’s first widget, so Plainphone needs no permission for it. Widgets update only while the home screen shows. A widget that fails becomes one line with **Remove**. After two starts in a row that end early, the home screen opens without widgets until you change or retry them. Many widgets follow the phone’s own light or dark setting, whatever the home screen uses.

**Small errands** is one group for apps such as payment, tickets and parking. It is one line on the optional home screen and takes none of the eight places. Apps in the group never get a pause or a time limit, even if they were picked for one before. The group is empty at first.

**Remember** is one line of up to 120 characters on the optional home screen. It is off at first. Tap it to write and tick it off to remove it. The text stays on the phone and is never part of a saved copy.

**Do something else** lets you write up to five short suggestions of your own under **The pause**. Each pause shows one of them, the next one every time. Nothing is shown until you write one.

**Right or left hand** moves the optional home screen toward one thumb. **Right** sets the rows and the list of all apps against the right edge. **Left** moves the alphabet to the left edge. Screen readers keep the same order.

## Checks on a phone

1. Install a debug APK built using the [build instructions](#build). Skip each permission. Check that the dashboard and screen-time page explain usage access before opening Settings, then grant access. Check both choices for notifications. Open battery settings and Plainphone’s app settings from the battery tip. Some phones also need auto launch or background activity enabled.
2. Select a nonessential app and leave another unselected. Try the pause, Back, Home, the optional question and waiting. Tap **Not now** and check that the pause stays off the home screen. Reopen the app immediately and check that the pause returns. Stay in the app past expiry. Change the wall clock during an opening and reboot during another.
3. Check both sides of an overnight schedule. Lock and unlock while the selected app is in front. Try incoming and active voice and video calls, with and without sound, during the wait. Switch away through a notification and test opening expiry in another profile. Confirm that the pause disappears and the call controls remain usable. Check the fallback on a device that restricts background launches.
4. Compare a timed session and unlocks against the charts and a resized widget. Check missing access, light and dark themes, TalkBack, reduced motion, large text and all supported languages.
5. Enable the home screen, decline the system prompt, check the home settings link, then enable it again and accept. Search, press Enter, install and remove an app, choose eight favourites, long-press a favourite and try each fixed shortcut. Turn off from the notification, then from the main screen. Confirm the original launcher is available and the watcher stays off after reboot and an in-place update.
6. Revoke each required access separately. Check the status message and notification with notifications enabled. Check a draft with and without a mail handler and cancel without sending.
7. Add a widget with and without its own setup. Refuse the system question, cancel the setup, and rotate the phone during it. Scroll a list in a widget, swipe up and down from it and hold it. Update and uninstall the widget’s app. Switch between light and dark.
