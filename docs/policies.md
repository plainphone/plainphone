# Policies (phases 1, 2 and 4)

Which policies exist on which Android version (Plainphone runs on Android 10 and newer) is in [android-versions.md](android-versions.md).

Plainphone sets these policies as Device Owner. The code is in [`LockPolicy.kt`](../android/app/src/main/java/org/plainphone/app/LockPolicy.kt) and [`PolicyApplier.kt`](../android/app/src/main/java/org/plainphone/app/PolicyApplier.kt). Each step runs on its own, so if one fails (for example private DNS while the phone is offline), the others still apply. The status screen shows `OK` or `FAIL` for every step.

The lock is applied:

- during setup (`ADMIN_POLICY_COMPLIANCE`, before the user reaches the home screen),
- after every reboot and app update,
- every time Plainphone is opened (except during a maintenance unlock),
- when a maintenance unlock runs out.

## User restrictions

| Restriction | Blocks | Android reference |
|---|---|---|
| `DISALLOW_INSTALL_APPS` | Installing apps from Play Store and other stores. It also stops the Device Owner itself from installing apps until the restriction is lifted. | [UserManager](https://developer.android.com/reference/android/os/UserManager#DISALLOW_INSTALL_APPS) |
| `DISALLOW_INSTALL_UNKNOWN_SOURCES`, `..._GLOBALLY` | Installing APK files | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY) |
| `DISALLOW_FACTORY_RESET` | Factory reset from Settings | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_FACTORY_RESET) |
| `DISALLOW_SAFE_BOOT` | Booting into safe mode | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_SAFE_BOOT) |
| `DISALLOW_ADD_USER`, `DISALLOW_USER_SWITCH` | New users, guest mode, switching users | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_ADD_USER) |
| `DISALLOW_ADD_MANAGED_PROFILE` | Work profiles (deprecated constant in API 37, still set) | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_ADD_MANAGED_PROFILE) |
| `no_add_clone_profile` (Android 14+) | App cloning (Samsung Dual Messenger, Xiaomi Dual apps). Hidden constant `DISALLOW_ADD_CLONE_PROFILE`; if a device ignores it, the bypass checklist will show it. | AOSP `UserManager.java` |
| `DISALLOW_ADD_PRIVATE_PROFILE` (Android 15+) | Private space | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_ADD_PRIVATE_PROFILE) |
| `DISALLOW_DEBUGGING_FEATURES` | Developer options and adb | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_DEBUGGING_FEATURES) |
| `DISALLOW_CONFIG_PRIVATE_DNS` | Changing private DNS | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_CONFIG_PRIVATE_DNS) |
| `DISALLOW_CONFIG_VPN` | Setting up or starting VPNs | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_CONFIG_VPN) |
| `DISALLOW_NETWORK_RESET` | Resetting network settings | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_NETWORK_RESET) |
| `DISALLOW_CONFIG_CREDENTIALS` | Installing user CA certificates (a proxy could otherwise get around filtering) | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_CONFIG_CREDENTIALS) |
| `DISALLOW_USB_FILE_TRANSFER`, `DISALLOW_MOUNT_PHYSICAL_MEDIA` | Copying files in over USB or from an SD card | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_USB_FILE_TRANSFER) |
| `DISALLOW_CONFIG_DEFAULT_APPS` (phase 2, Android 14+) | Changing the default phone and SMS app (Plainphone) in Settings. Not available on Android 10 to 13, see [android-versions.md](android-versions.md) | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_CONFIG_DEFAULT_APPS) |
| `DISALLOW_MODIFY_ACCOUNTS` | Adding or removing accounts (Google, the maker's). An account the child controls could otherwise become the owner of Android's own FRP or of "find and erase" services. The maintenance unlock lifts the restriction. For Play sign-in authorized by the parent PIN, Plainphone first requests a Google account as Device Owner with the restriction still set. If that fails, the parent can briefly lift it within the same installation window | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_MODIFY_ACCOUNTS) |
| `DISALLOW_CONTENT_CAPTURE`, `DISALLOW_CONTENT_SUGGESTIONS`, `DISALLOW_ASSIST_CONTENT` (Android 15+) | Screen content handed to assistants and suggestion services (Circle to Search, Lens, screen context) | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_ASSIST_CONTENT) |
| `DISALLOW_CONFIG_LOCALE` (strong-mode Child phones) | Changing Android’s system language after setup. On by default. Parents can switch it off per phone. Also lifted in Maintenance and on release. | [link](https://developer.android.com/reference/android/os/UserManager#DISALLOW_CONFIG_LOCALE) |
| `DISALLOW_CONFIG_DATE_TIME` + automatic time and time zone | Date and time tricks (matters for school time in phase 3) | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setAutoTimeEnabled(android.content.ComponentName,%20boolean)) |

## Phone and SMS (phase 2)

| Step | What it does | Android reference |
|---|---|---|
| `setDefaultDialerApplication` (Android 14+) | Makes Plainphone the default phone app, so its call screening and in-call service see every call. Android 10 to 13 have no such call: Plainphone shows Android's role dialog instead ([android-versions.md](android-versions.md)) | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setDefaultDialerApplication(java.lang.String)) |
| `setDefaultSmsApplication` | Makes Plainphone the default SMS app, so only it receives and stores SMS | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setDefaultSmsApplication(android.content.ComponentName,%20java.lang.String)) |
| `setPermissionGrantState` | Grants Plainphone's own phone, call log, SMS and notification permissions | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setPermissionGrantState(android.content.ComponentName,%20java.lang.String,%20java.lang.String,%20int)) |
| Hide the maker's phone and SMS apps | Once Plainphone holds a role, the other apps for that role are hidden, **except the system dialer** (emergency fallback). On Android 10 to 13 the extra dialers are hidden even without the role | [contacts.md](contacts.md) |

The roles are taken first, before `DISALLOW_CONFIG_DEFAULT_APPS` and before apps are hidden. If Android refuses a role, no phone or SMS app is hidden. On release, Plainphone restores the SMS app and, on Android 14+, the system dialer. Release disables Plainphone's screening and redirection services. If Android retains either role assignment, clear it in Settings. On Android 10 to 13, choose the system dialer there too. The services also stop filtering if Device Owner is lost outside the release flow. The approved-contacts rule itself is described in [contacts.md](contacts.md).

`DISALLOW_UNINSTALL_APPS` is **not** set. Uninstalling an allowed app does not loosen the lock, and Plainphone itself is protected with `setUninstallBlocked` (a Device Owner cannot be uninstalled anyway).

`DISALLOW_MODIFY_ACCOUNTS` is set in strong mode (#21). A Google account that is already on the phone stays (and cannot be removed by the child). To add one, for example the parent's account for Play, use a maintenance unlock or the parent-PIN catalog install option. Which account types are on the phone (types only, no names) is reported to the dashboard.

### Account changes during an approved sign-in

If sign-in fails, **Allow accounts briefly** retries it using the same daily quota reservation. Account changes are allowed for at most three minutes from the button tap and only while the catalog window is still open. The same watchdog and startup recovery restore the restriction. The restriction also returns when sign-in reports a result or when Android reports any change to the accounts visible to Plainphone. Exactly one new Google account with no other change is the expected result. Other changes visible when the fallback relocks trigger a dashboard warning. Once relocked, subsequent account changes are outside the fallback window. The initial restricted sign-in still warns if a visible Google account is added after the catalog window closes. Plainphone keeps account fingerprints on the phone and sends only the warning. Sign-in markers expire 15 minutes after the original install deadline; within one boot the monotonic clock decides, so a wall-clock correction does not drop a marker. An approved sign-in that takes over from an expired fallback does not end the fallback's tracking: its login can still finish, and any new account of any type after the relock is reported, unless it appears while an approved sign-in is open or during a maintenance unlock (accounts the parents add then are not late ones). A marker written before an upgrade has no relock snapshot and is read strictly: any new account counts as late, except the one expected Google account of a fallback that ended successfully. If a release is asked for and withdrawn while the accounts restriction is lifted, the next lock run puts it back.

**Approved accounts (#75).** The sign-in markers expire, but a login left open in Google's sign-in screen can finish much later. Plainphone therefore also keeps a set of approved Google accounts on the phone. It holds only fingerprints: SHA-256 over a random per-phone salt, the account type and the name, so a fingerprint cannot be matched against an address anywhere else. The set never leaves the phone and is never logged. It starts with the Google accounts on the phone the first time the set is built. An account joins it when it appears during a maintenance unlock, while an approved sign-in or **Allow accounts briefly** is open, or while the lock does not restrict accounts (light mode, release). Accounts that leave the phone leave the set. Any other new Google account is reported to the dashboard once ("unexpected account change"), however long after the window it appears; the account stays on the phone for the parents to look at. When the install window or the fallback closes, Plainphone also cancels its own `addAccount` request. Android cannot close another app's sign-in screen, so a login completed there afterwards is caught by the approved set. A Google account renamed by its owner counts as new and is reported once.

**Status while lifted.** While **Allow accounts briefly** has the restriction lifted, the lock step reports "lifted for an approved sign-in" with its deadline instead of OK. The status report sends it in `liftedPolicies` ([sync API](sync-api.md)), and the dashboard and parent app show a calm line, "Account changes are allowed for an approved sign-in until HH:MM", without a protection alert. The phone syncs when the restriction is lifted and again when it returns. A report that still lists the step more than 2 minutes after the deadline counts as a failed step and raises the usual protection alert. A phone that stays silent for 10 minutes after the deadline, for example because Plainphone was stopped, raises one alert of its own ("account changes may still be allowed").

Android can hide accounts from Plainphone. A hidden account change can leave the fallback open until sign-in ends or the watchdog relocks it, without a dashboard warning. This is a known residual risk. [AccountManager visibility rules](https://developer.android.com/reference/android/accounts/AccountManager#getAccounts())

On a physical strong-mode phone with Google Play services:

1. Run `adb shell dumpsys user | grep no_modify_accounts`. Try an ordinary approved app installation and verify that account changes stay blocked. Try catalog sign-in with a wrong PIN and confirm the same.
2. During a maintenance unlock, add the parent's Google account. End maintenance and confirm that adding or removing accounts is blocked again. On a debug build, inspect the baseline at `CatalogAccounts.start` during a catalog sign-in request. With the known Google account present, its Google fingerprint set must be non-empty. Check only the count and keep the fingerprints off the dashboard and out of logs.
3. Complete Google sign-in with the correct PIN. If Google rejects restricted sign-in, select **Allow accounts briefly**. Exactly one new Google account must restore `no_modify_accounts` before Play opens, with no dashboard warning. Repeat with cancellation and with the authenticator left open for three minutes. Account changes must be blocked again in both cases.
4. In separate fallback runs, press Home and use **Settings → Accounts** to remove an existing account visible to Plainphone or add a non-Google account visible to Plainphone. Confirm immediate relock and check for the unexpected account change warning in the dashboard after the phone syncs. Let an initial restricted Google sign-in complete after the catalog window closes, then check for the warning and confirm the account remains on the phone.
5. During fallback, run `adb shell am kill org.plainphone.app`. Verify the process actually exited, since Android may keep a foreground service alive. Start Plainphone again and confirm that `no_modify_accounts` is set. See the [R3 and R6 device checks](bypass-checklist.md#r6-on-a-physical-phone).
6. With the restriction set, try **Settings → Accounts → Add**, **Add account** in Play, and sign-in in Chrome and YouTube. All must block adding an account.
7. During fallback, check that the dashboard shows "allowed until HH:MM" without an alert, and that it is gone after the relock. Leave Google's sign-in screen open past the catalog deadline, then finish the login with another Google account: the dashboard must show the unexpected account change warning.
8. Android 10 only: during an open catalog window and during fallback, **Settings → Apps → Plainphone → Force stop** must be refused ("Disabled by your admin"), and `adb shell dumpsys user | grep no_control_apps` must show the restriction. After the window closes, Force stop must be offered again and `no_control_apps` must be gone. Confirm that Play still installs the approved app while the guard is set.

### Force stop during an install window (Android 10)

Force stop cancels Plainphone's alarms and stops its watchdog. Android 11 and later grey out Force stop and Clear data for Plainphone permanently (`setUserControlDisabledPackages`, see Hardening). Android 10 has no such call. Before #75, a Force stop during an open install window or **Allow accounts briefly** left the install or account restriction lifted until something started Plainphone again (Home press, incoming call). The child could wait past the deadline and add an account or install an app.

Options considered for Android 10, without root:

| Option | Verdict |
|---|---|
| A second process or a foreground service | Force stop kills every process of the package and cancels its alarms and jobs. Nothing of Plainphone keeps running. |
| `ACTION_PACKAGE_RESTARTED` or another system broadcast | Android does not send `PACKAGE_RESTARTED` to the stopped package itself, and a stopped app receives no implicit broadcasts until the user starts it. |
| Keep the sign-in marker until the `AccountManager` callback | Catches the late account but does not restore the restriction. Covered by the approved accounts above. |
| `setAccountManagementDisabled` per account type | Does not help: the fallback exists because Google's sign-in fails while account changes are blocked, so the Google type must be open. |
| **Take Force stop away while a window is open (`DISALLOW_APPS_CONTROL`)** | Chosen. Android keeps a user restriction set by the Device Owner across process death, so nothing has to run for it to hold. |

While any install lease is open, or still needs recovery, Plainphone sets `DISALLOW_APPS_CONTROL` on Android 10 ([ForceStopGuard.kt](../android/app/src/main/java/org/plainphone/app/update/ForceStopGuard.kt)). Settings then refuses Force stop, Clear data, Clear cache, Disable and Uninstall for every app, with Android's "Disabled by your admin" message. The leases are the catalog install window, **Allow accounts briefly**, app updates and self-update. The guard is set before a lease is saved, so before any restriction is lifted. It is cleared only after the last lease is closed and the install and account restrictions are back. If the relock fails, the guard stays. Recovery at startup clears a guard that a dying process left behind when no lease remains. Releasing the phone clears it too. A maintenance unlock does not set the guard: the parents hold the phone and may need those buttons.

Residual risk: a maker's own "close all apps" or battery tool that force-stops apps without going through Settings is not blocked. The server raises an alert when a phone that reported a lifted account restriction stays silent after its deadline (see "Status while lifted").

**No separate switch (#75).** The Force stop guard, the approved accounts, the "allowed until" line and its overdue alert have no toggle of their own. They are part of the account and install lock in strong mode: they only act while that lock lifts a restriction for a window the parents opened, and they close gaps in it rather than add a feature. Turning them off would only leave the lock open after a Force stop or let an unapproved account through silently. A toggle would also need a new per-phone column, so it belongs in its own change if parents ask for it.

## Other policies

| Policy | What it does | Reference |
|---|---|---|
| `setGlobalPrivateDnsModeSpecifiedHost` | Forces DNS-over-TLS to `family.adguard-dns.com` (phase 1 placeholder; phase 2 uses Plainphone's own resolver). The call checks that the host answers, so it fails while the phone is offline and is retried later. | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setGlobalPrivateDnsModeSpecifiedHost(android.content.ComponentName,%20java.lang.String)) |
| `setApplicationHidden` | Hides every launchable app that is not allowed. Hidden apps behave as if uninstalled and cannot be opened. | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setApplicationHidden(android.content.ComponentName,%20java.lang.String,%20boolean)) |
| `setApplicationRestrictions` (Chrome) | `DnsOverHttpsMode=off`, `IncognitoModeAvailability=1`, `ForceGoogleSafeSearch`, `ForceYouTubeRestrict=2` | [Chrome policy list](https://chromeenterprise.google/policies/) |
| `setFactoryResetProtectionPolicy` (Android 11+), Play services' `factoryResetProtectionAdmin` managed configuration (Android 10) | The parent's Google account IDs, from "Protect against reset" in the dashboard or from the QR code. Followed by the broadcast `com.google.android.gms.auth.FRP_CONFIG_CHANGED` to Play services. See "Factory reset protection" below | [link](https://developer.android.com/work/dpc/security#enable_enterprise_frp) |
| `setUninstallBlocked` | Plainphone cannot be uninstalled | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setUninstallBlocked(android.content.ComponentName,%20java.lang.String,%20boolean)) |

### Which apps stay visible

Found on the phone itself, so each maker keeps its own apps: the default dialer (`ACTION_DIAL`), the default SMS app, camera, clock (`ACTION_SHOW_ALARMS`), contacts, Settings, the launcher and the enabled keyboards. On top of that comes a fixed list (Chrome, Google Maps, the Google, Samsung and Xiaomi calculator, calendar, gallery and clock apps) and any extra packages from the QR code (`--allow`). Everything else that has a launcher icon is hidden, including Play Store, YouTube, Gmail and the maker's own store.

## Rules from the parent's dashboard (phase 4)

Once the phone is paired, the parent's rules from the server are merged into the lock. How the
phone syncs is in [phone-sync.md](phone-sync.md).

| Policy | When | Reference |
|---|---|---|
| `setApplicationHidden` | The parent's app list replaces the fixed allowlist. The maker's phone and SMS apps stay hidden whatever the list says. During school time and bedtime only the core apps and the window's allowed apps stay visible. | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setApplicationHidden(android.content.ComponentName,%20java.lang.String,%20boolean)) |
| `setGlobalPrivateDnsModeSpecifiedHost` | Switches to the phone's own `<id>.dns.plainphone.org` only when the server says the DNS service has accepted the ID (`dns.ready`). | see above |
| `setPermissionGrantState` (location) | Fine, coarse and background location for Plainphone, only while the parent has location on | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setPermissionGrantState(android.content.ComponentName,%20java.lang.String,%20java.lang.String,%20int)) |
| `setLocationEnabled` + `DISALLOW_CONFIG_LOCATION` | Location on and locked on while the parent has location on; the restriction is lifted when it is turned off | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setLocationEnabled(android.content.ComponentName,%20boolean)) |

## Hardening ([Hardening.kt](../android/app/src/main/java/org/plainphone/app/Hardening.kt))

Each is its own status step, so the parent sees exactly what held.

| Step | What it does | Android | Reference |
|---|---|---|---|
| `factory reset protection` | Sets the parents' Google account IDs (see below). The detail says `on`, `off` (no account set), `no-play-services` or `failed`; the dashboard shows it. Fails when setting or clearing the policy is refused | 10+ | [link](https://developer.android.com/work/dpc/security#enable_enterprise_frp) |
| `accounts on the phone` | Lists account types (`com.google`, a maker's account), no names | all | |
| `no force stop of Plainphone` | `setUserControlDisabledPackages`: Force stop and Clear data are greyed out, and Plainphone is exempt from App Standby, which reduces delays from App Standby for re-lock and sync | 11+ | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setUserControlDisabledPackages(android.content.ComponentName,%20java.util.List%3Cjava.lang.String%3E)) |
| `extra users and profiles` | Finds users and profiles other than the main one (OnePlus Parallel Apps, Xiaomi Dual apps, guests) and removes them with `removeUser`. Shows a dashboard notice whenever at least one profile or user is removed, including when some remain. Reports a failed check only if Android cannot remove all extra users or profiles. Reports counts only. In headless system-user mode, reports without removing users to protect the main interactive user | 10+ | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#removeUser(android.content.ComponentName,%20android.os.UserHandle)) |
| `call screening role`, `call redirection role`, `contacts permission for call screening` | A second layer for calls on Android 10 to 13, see [android-versions.md](android-versions.md). The strong-mode home screen asks for consent if Plainphone is not already the default phone app. Pending consent shows a dashboard warning and leaves the lock intact | 10-13 | [link](https://developer.android.com/reference/android/telecom/CallRedirectionService) |
| `no lock screen widgets` | `KEYGUARD_DISABLE_WIDGETS_ALL`; the lock screen camera stays | all | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setKeyguardDisabledFeatures(android.content.ComponentName,%20int)) |
| `only built-in keyboards` | `setPermittedInputMethods(empty)`: only keyboards that came with the phone. Fails if a keyboard from an app is enabled | all | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setPermittedInputMethods(android.content.ComponentName,%20java.util.List%3Cjava.lang.String%3E)) |
| `only built-in accessibility services` | `setPermittedAccessibilityServices(empty)`: TalkBack and other built-in services keep working | all | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setPermittedAccessibilityServices(android.content.ComponentName,%20java.util.List%3Cjava.lang.String%3E)) |

Releasing Device Owner undoes all of them.

## Factory reset protection

A reset from recovery mode cannot be blocked by any app. What protects the phone afterwards is FRP:
Android's setup can ask for an eligible Google account before the phone can be used.
A phone may also offer the previous screen-lock PIN. Check R5 on the exact model and Android build before relying on FRP to keep the phone locked after a reset.

- **The parent's account.** In the dashboard, Household → "Protect against reset", a parent signs in with
  Google. The server keeps only the numeric Google account ID from the People API,
  no email address, and sends it to every phone in the household in the rules (`resetProtection.accountIds`).
  Each parent in the household can add their own account. A parent who leaves the household stops
  protecting the phones at the next sync. The dashboard and parent app ask for confirmation before
  removing an account. The removal takes effect at the next sync.
- **On the phone:** Android 11+ uses `setFactoryResetProtectionPolicy`; Android 10 uses the legacy path Google
  documents, the managed configuration `factoryResetProtectionAdmin` of `com.google.android.gms`. Both are
  followed by the broadcast `FRP_CONFIG_CHANGED`, which Play services needs to pick up the change.
  On Android 10, removing the last account clears Plainphone's managed configuration so normal
  Android FRP can apply. Permanent release explicitly disables the legacy configuration.
- **72 hours:** Google says newly created accounts may not work for FRP for 72 hours. The dashboard and parent app show
  "Ready from" for the time the account was linked plus 72 hours. Wait until that time and check
  that the latest report under Phone status in the web dashboard shows reset protection is on
  before resetting the phone.
- **Without Google Play services** nothing enforces FRP, and the dashboard says the phone cannot be protected.
- **OEM unlocking** switches FRP off. It is greyed out by `DISALLOW_FACTORY_RESET` and developer options are
  blocked, but a phone that arrives with an unlocked bootloader has no FRP.
- **Order of steps with `DISALLOW_MODIFY_ACCOUNTS`:** Plainphone sets FRP and notifies Play services before blocking account changes. The FRP policy does not need the parent's account to be
  on the phone, so the account restriction cannot lock a parent out. Android's own FRP (no policy) uses the
  accounts on the phone; those can no longer be removed by the child, and a parent adds theirs during a
  maintenance unlock or by choosing “Install and add a Play account” and entering their maintenance PIN for an approved app. The test PIN cannot authorize account changes through this install option. If all five daily installation windows have been used, the phone explains the limit and keeps Play closed.

## Hardware attestation of the boot state (#23)

Once a day (and right after pairing) the phone asks the server for a challenge, makes a key in its
TEE or StrongBox with it (`setAttestationChallenge`) and sends the certificate chain to
`PUT /device/attestation`. The **server** validates the certificate path against a pinned Google
attestation root with OpenSSL and checks a revocation list refreshed hourly. An unavailable fresh
list prevents a positive verdict. The server reads `RootOfTrust` (`deviceLocked`, `verifiedBootState`)
and the OS patch level. Play Integrity is not
used, so a self-hosted server needs no Google Cloud project. No serial number or IMEI is requested. Only the verification result and its timestamp are stored.
If the keystore cannot provide a chain, the phone reports an unverifiable check. A positive verdict
expires after 48 hours, and the dashboard shows the time of the last system check separately from
ordinary sync. An inconclusive check keeps a definite boot finding and records the new check separately. It replaces older findings based on revoked certificates or contradictory boot data. A change to a boot state that breaks an intact lock triggers the existing protection alert.
On Android 10 and 11, when Android reports an unlocked bootloader, the first strong-mode lock waits
for the warning to be acknowledged on the phone. The dashboard shows the pending warning. Later
policy runs reapply the lock without waiting. Android 12 and newer never wait for this local warning.
After a network failure, the phone retries attestation on the first sync due at least an hour later.

| Result | Dashboard |
|---|---|
| `verified` | "System unchanged" |
| `unlocked` | Lock shown as **not intact**: an unlocked bootloader switches FRP off and lets the system be replaced |
| `failed-boot` | Lock shown as not intact |
| `custom-os` | Lock shown as not intact: the bootloader is locked with a system signed by someone other than the maker |
| `unverifiable` | "Cannot be verified": A software keystore, an untrusted certificate path, a revoked key, or contradictory boot data such as verified boot with an unlocked bootloader. Phones that launched before Android 8.0 (the OnePlus 5T launched with 7.1) may land here |

The phone shows a system warning on its status screen for `unlocked`, `custom-os` and `failed-boot`.

## Home screen and phone settings from the dashboard

The full list of settings, their three modes (the child decides, set, set and locked) and the
Android calls behind them is in [phone-settings.md](phone-settings.md). The code is in
[`SettingsApplier.kt`](../android/app/src/main/java/org/plainphone/app/settings/SettingsApplier.kt).

| Policy | What it does | Reference |
|---|---|---|
| `addPersistentPreferredActivity` (HOME) | Plainphone's calm home screen is the one Android always opens. Lifted during a maintenance unlock and on release (`clearPackagePersistentPreferredActivities`). The maker's launcher stays installed, as a fallback. | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#addPersistentPreferredActivity(android.content.ComponentName,%20android.content.IntentFilter,%20android.content.ComponentName)) |
| `setCameraDisabled`, `setScreenCaptureDisabled` | Camera and screenshots off, when the parent locks them | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setCameraDisabled(android.content.ComponentName,%20boolean)) |
| `setSystemSetting` | Screen timeout and brightness, set once (preset) or on every sync (locked) | [link](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setSystemSetting(android.content.ComponentName,%20java.lang.String,%20java.lang.String)) |
| `DISALLOW_BLUETOOTH` or `DISALLOW_CONFIG_BLUETOOTH` + `DISALLOW_BLUETOOTH_SHARING`, `DISALLOW_CONFIG_WIFI`, `DISALLOW_CONFIG_MOBILE_NETWORKS`, `DISALLOW_DATA_ROAMING`, `DISALLOW_CONFIG_SCREEN_TIMEOUT`, `DISALLOW_CONFIG_BRIGHTNESS`, `DISALLOW_ADJUST_VOLUME`, `DISALLOW_SET_WALLPAPER`, `DISALLOW_CONFIG_LOCALE`, `DISALLOW_CONFIG_TETHERING`, `DISALLOW_NEAR_FIELD_COMMUNICATION_RADIO` / `DISALLOW_OUTGOING_BEAM`, `DISALLOW_AIRPLANE_MODE` | Only while the parent has the matching setting locked; cleared as soon as it is set free again | [UserManager](https://developer.android.com/reference/android/os/UserManager) |

Things to know:

- **Locking the volume mutes the phone.** That is how Android implements `DISALLOW_ADJUST_VOLUME`. The dashboard calls it "silent".
- **Language.** The strong-mode Child QR can set Android’s initial language with
  [`PROVISIONING_LOCALE`](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#EXTRA_PROVISIONING_LOCALE).
  A Device Owner cannot change it after setup. Dashboard changes affect the Plainphone app only
  in every mode and profile, and do not require a key. Light and Myself leave the Android
  system language available in Settings.
- **Location for "Find" wins.** When the parent has location on, location is on and locked whatever the location setting says.
- **Self profile:** loosening a locked setting goes through the key, like every other loosening.

## What Android does not let us block

- **Factory reset from recovery mode** (button combination at boot), and on Samsung also flashing in Download mode. No app can stop this. What protects the phone afterwards is Factory Reset Protection (FRP): the phone asks for a Google account that was on it before the reset. See below.
- **FRP without a Google account.** `setFactoryResetProtectionPolicy` takes Google *account IDs* (the numeric ID from the People API, not an email address). If no account IDs are set, Android's normal FRP applies: it only protects the phone if a Google account was signed in on it. A phone without any Google account can be reset in recovery and is then free. This is risk R4 in the spec; the fallback must be documented for parents. The policy also throws `UnsupportedOperationException` on devices without FRP support, which the status screen shows.
- **Apps with their own encrypted DNS.** Private DNS only covers apps that use the system resolver. An app that has its own DNS-over-HTTPS (Chrome is handled through managed configuration; Firefox and some others are not) can get around the filter. The Plainphone resolver blocks public DoH hosts; an always-on VPN is the later layer. See [dns-bypass.md](dns-bypass.md).
- **Calls and chats inside messenger apps** (WhatsApp, Signal and similar) cannot be limited to approved contacts. Those apps are hidden unless a parent allows them. See [contacts.md](contacts.md).
- **Apps the system will not hide.** Some system packages refuse `setApplicationHidden`. The status screen lists them under "hide apps ... failed".
- **Emergency calls** can never be blocked, and that is on purpose.
  The home screen opens [SOS](sos.md), where a three-second hold on **Call 112** opens Android’s emergency dialer. The regular keypad and lock-screen emergency control use their existing paths.
- **Clone profiles** use a hidden constant. If a maker ignores it, Dual Messenger and similar may still work. This must be tested.

## Maintenance screen

Tap "Version" seven times on the Plainphone status screen and enter the parent PIN. From the fifth wrong PIN in a row, each wrong PIN locks the screen for 1, 2, 4 ... minutes (at most an hour). The count survives app restarts and reboots. Until the next reboot the lockout runs on the time since boot, so changing the clock neither shortens nor stretches it (light mode cannot force automatic time). After a reboot it runs on the clock, and is never longer than an hour, also when the clock is set back.

- **Lift the lock for N minutes** (default 30) clears every restriction, shows hidden apps and sets private DNS back to automatic. The lock returns by alarm after N minutes or at the next reboot, whichever comes first. Opening Plainphone does not end the unlock; use "Apply the lock now" for that.
- **Apply the lock now** re-applies everything.
- **Release Device Owner** removes every policy before giving up Device Owner (`clearDeviceOwnerApp`). If cleanup fails, the app keeps Device Owner so it can retry. Plainphone can then be uninstalled and the phone reset normally. A parent can do the same from the dashboard with **Release the phone**: the rules then carry `release: true`, the phone releases itself the next time it syncs and tells the server ([sync-api.md](sync-api.md#releasing-the-phone)).
- **Pair with a parent** (phase 4, only when the phone is not paired) shows the pairing code. Outside the first hour after setup this is the only way to pair.
- **Sync with the server now** (phase 4, when paired) fetches the rules at once.

The PIN only travels in the QR code as a PBKDF2-SHA256 hash (120,000 rounds, random salt). The QR script requires at least six digits. A six-digit PIN can still be brute-forced by someone who has the QR code, so treat the QR code as secret. If no PIN was given, the app falls back to the test PIN `000000` and says so on the status screen. This screen will be removed or replaced by the server-side key in later phases.

## Time limits and catalog installs (strong mode)

- **Time limits** ([time-limits.md](time-limits.md)): an app whose minutes are used up today is suspended with `setPackagesSuspended` (the icon stays; Android says the app is paused) and comes back at local midnight. Core apps (phone, messages, maps, clock, Settings, launcher, keyboard, camera, contacts) are never counted and never suspended, so calls and emergency calls are never affected. Core means the phone's own (system) apps for these jobs, plus the chosen phone app, SMS app, home screen and keyboard: an installed app that merely claims to be a camera or a clock is not core. Counting needs usage access, which only the user can grant (Plainphone > Today); until then the step "usage access (time limits)" fails and the parent sees it.
- **Installing a catalog app** ([app-catalog.md](app-catalog.md), R2): for an app the parent approved, Plainphone lifts `DISALLOW_INSTALL_APPS`, shows Play and opens the app's page (`market://details?id=`). The restriction and the hidden Play come back as soon as the package is installed, or after 15 minutes. Any other app installed meanwhile is unknown to the parent and therefore hidden. Play needs a Google account on the phone. The ordinary Install button keeps account changes blocked. Adding an account through the parent PIN is limited to the same watchdog-backed catalog window described in [Android updates](android-updates.md).

- **App updates** (below): `DISALLOW_INSTALL_APPS` also blocks updates of installed apps, and a hidden Play cannot run its own updates, so approved apps are updated in a bounded window.

Light mode, where none of this is available, is described in [light-mode.md](light-mode.md).

## App updates (strong mode)

Strong mode keeps `DISALLOW_INSTALL_APPS` set and Play hidden. That also stopped every update of
the apps the parents approved (issue #168), which leaves known security holes open. Plainphone
therefore opens an **app update window**
([AppUpdateWindow.kt](../android/app/src/main/java/org/plainphone/app/update/AppUpdateWindow.kt)):

- **When:** once a night between 02:00 and 05:00 local time (the phone's time zone from the rules),
  while the phone charges on Wi-Fi or another unmetered network. A WorkManager job with those
  constraints looks every 30 minutes ([AppUpdateNight.kt](../android/app/src/main/java/org/plainphone/app/update/AppUpdateNight.kt)).
  On the night the clocks go forward the hours are shorter; on the night they go back the window
  still opens only once. A parent can also press **Update apps now** in the dashboard or the
  parent app (`POST /api/phones/{pid}/app-updates`); the phone opens the same window on its next sync
  and ignores requests older than 24 hours.
- **What it lifts:** for at most 45 minutes `DISALLOW_INSTALL_APPS` is cleared and Play is shown,
  so Play can update installed apps. Other hidden apps stay hidden. The window uses the same
  install lease as the catalog window (holder `app-updates`): the foreground watchdog, the expiry
  alarm, the WorkManager backup and recovery on app start put the restriction back after the
  deadline, a crash, process death or a reboot. A window cannot be extended by opening it again.
- **The guard:** an update of an installed app (`ACTION_PACKAGE_ADDED` with `EXTRA_REPLACING`) is
  allowed and counted. A package that was not on the phone when the window opened is hidden at once
  if it has an icon, and held back until the server lists it in the rules as recorded
  (`recordedApps`) for the window the phone reports now (`reportedWindow`; an app listed from an
  earlier window stays held back until this one is recorded): then it is an app request for the parents (in open mode it is also put on the
  block list until a parent approves). The phone syncs right after it catches an app and right
  after a window closes, so the parents see both at once. An app the parents already approved
  (a catalog install that finishes during or just after the window) is left alone. Packages without an
  icon, such as libraries Play installs with an update, are left alone so the updated app keeps
  working. Packages installed while Plainphone's process was not running are found when the window
  ends (compared with the packages present when it opened, for a window that ended within the last
  30 minutes), hidden, and turned into a request like any other. The close of a window is retried
  with backoff until the server has the report.
- **Toggle:** "Update approved apps automatically" per phone, on by default (`appUpdatesEnabled`).
  Off stops the nightly window and closes one that is open; "Update apps now" still works.
- **What the parents see:** the last window (opened, closed, number of apps updated, new apps kept
  hidden, or why it could not open) under **App updates**: in the dashboard behind **More settings**
  on the phone page, whose link says "App updates need a look" when the last window failed or kept
  new apps hidden; in the parent app on the phone page. While a window is
  open, the rule receipt ("Current rules") adds until when apps may update, because for that while
  the phone shows Play, which the confirmed rules alone do not say.
- **What the child sees:** "What can my parents see?" explains the window in strong mode, also
  with the toggle off (then only "Update apps now" opens one). When an app tries to open
  Play (a `market://` link, for example an app's own "Update" button) while Play is hidden, the
  phone says in plain words that apps update by themselves at night and to ask a parent for a new
  app ([PlayExplanation.kt](../android/app/src/main/java/org/plainphone/app/update/PlayExplanation.kt)).
  The screen only answers Play links while Play is hidden, so it never competes with Play.
- **Limits:** Play decides when within the window it updates. A phone that is not charging on
  Wi-Fi at night, or a Play without a signed-in account, gets no updates; "Update apps now" is
  the way out. Opening the window needs the battery exemption, like self-updates; without it the
  parents see "could not open".

## Help lines

On the phone, **Do you need someone to talk to?** is available from the
Plainphone home screen, Phone and Today. It lists verified services for the
phone's country: [Denmark](../server/catalog/helplines/dk.json),
[France](../server/catalog/helplines/fr.json), [Norway](../server/catalog/helplines/no.json) and
[the UK](../server/catalog/helplines/gb.json). The catalogue includes each
service's own source and verification date. BackOp replaced Cyberhus in
October 2026. [BackOp's support page](https://backop.dk/ny-app/) describes
anonymous SMS support but does not publish a direct SMS number children can
use from Plainphone. The Help screen offers direct alternatives, including
BørneTelefonen and headspace.

The approved-contacts rule makes an outgoing exception for listed call and SMS
numbers. Each catalogue channel declares whether it accepts incoming replies.
On phones that enforce approved contacts, a reply-only channel can receive from
the same number and channel for 24 hours after the child makes contact.
Ungekontakten has a five-day window because its published response time is one
to two working days. The phone opens the SMS window after Android reports
that every part of the message was sent successfully. Reply windows close on
reboot. The phone stores the time locally and never syncs it. Other incoming
communications follow ordinary contact rules. SMS sender IDs must be numeric
to qualify, and the reply window does not authenticate the sender.
Ordinary contacts and catalogue replies use separate SMS threads, even when
they share a number. Older incoming messages without sender-type information
can be read in a thread titled with the number if there is a prior sent message
to that reply-only helpline in the retained SMS history.

France lists 112, 119 (children in danger), 3114 (suicide prevention) and 3018
(online bullying and abuse, open 9:00 to 23:00) for calls, and 114 for SMS. 114 is the emergency
service for people who are deaf, hard of hearing or have aphasia. It asks
questions back, so its SMS channel accepts replies. That applies only when the
phone's country is France: in Denmark 114 is the police non-urgent number and
stays an ordinary outgoing exception. A reply that comes from another number
than 114 is blocked. 116 111 is not listed: the current 119 site does not say
that it still answers that number.

Norway (110, 112 and 113) and the UK (999) also take emergency SMS, from people
who are deaf or cannot speak. Both need the phone to be registered beforehand,
and an SMS from an unregistered phone reaches no one. `emergencySms` in the
catalogue is `register` for 999, `registerOnline` for the Norwegian numbers and `open` for 114 in France. Help shows
them in a section of its own: calling first, then who the text is for, then that
registration is needed, then the text buttons. A phone in the UK registers by
texting `register` to 999 and answering `yes`. A phone in Norway registers on
[nodsms.no](https://nodsms.no/) and answers `JA` to an SMS. Fill in that form on
another device: Help shows sites for reading and blocks forms that send data.
That SMS comes from a number the child has not written to, so a locked phone
drops it. An adult must lift the lock under **Maintenance** on the phone before
sending the form, and keep it lifted until `JA` is sent and confirmed. The
service allows 30 minutes for the answer. Help says this in Norway.
What is not covered: [known limitations](limitations.md#both-modes).

For 112, Android handles emergency calls and Plainphone keeps the existing
emergency callback window, which also covers callers with a hidden number.
The Phone and Help screens are exempt from time limits and stay available at
school time and bedtime. You still need a working connection and the service
must be open to reply.

The Help screen and links in Plainphone's Messages open catalogue sites inside
Plainphone, including during school time and bedtime. HTTP links are upgraded
to HTTPS. Help checks navigation and initial resource requests against the
catalogue, including iframe requests. It blocks POST and other submission
methods because Android WebView can follow their redirects without checking the
destination. Chats that require those methods need another channel, such as
calling or texting the listed service. Third-party chat entries match exact
hosts. A tapped telephone or SMS link opens the matching Help action when the
number is listed for that channel. Leaving a Help page clears its WebView cookies and
site storage. A new Help page waits for cookie removal before its first request.
Time in Help is exempt from screen-time limits and parent reports.
ppdns also lets the verified help,
health, body, sexuality and LGBT+ sites through the web filter.

Plainphone can accept catalogue links from other apps when Android hands them
over. On Android 12 and later, this requires Android to approve Plainphone for
the domain. If another app keeps the link in its own browser, or a child types
the address directly there, the time still counts towards the browser's own
cap and any total screen-time limit and appears as browser use in reports.
[Android link handling](https://developer.android.com/training/app-links/create-deeplinks).

Plainphone excludes help contacts from its parent-facing blocked log and
sends no call or SMS history to the server. Help SMS notifications are hidden
on the lock screen. Android's own recent calls and SMS conversations can still
be visible locally on the phone. ppdns keeps
query logging off and excludes protected domains from DNS statistics.

The UN Committee on the Rights of the Child recommends confidential access to
psychological counselling in paragraph 94. Paragraph 76 warns that monitoring
can prevent children from reaching a helpline. [General Comment No. 25](https://digitallibrary.un.org/record/3906061).
[Przybylski and Nash (2018)](https://doi.org/10.1089/cyber.2017.0466)
discuss the risk that internet filtering can restrict access to useful sexual
health information.
