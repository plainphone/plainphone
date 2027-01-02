// SPDX-License-Identifier: Apache-2.0
//
// Expo config for the Plainphone parent app (iOS and Android).
// Self-hosting: build with PLAINPHONE_SERVER_URL=https://your.server and your own
// iOS bundle ID/team (PLAINPHONE_BUNDLE_ID, PLAINPHONE_APPLE_TEAM_ID) and
// Android package (PLAINPHONE_ANDROID_PACKAGE); then set the
// matching APPLE_APP_IDS and ANDROID_APP_* on the server (docs/parent-app.md).
import type { ConfigContext, ExpoConfig } from "expo/config";
import { type ConfigPlugin, withPodfile, withAppBuildGradle, withXcodeProject } from "expo/config-plugins";

const SERVER_URL = (process.env.PLAINPHONE_SERVER_URL ?? "https://app.plainphone.org").replace(/\/+$/, "");
const HOST = new URL(SERVER_URL).host;
const APPLE_TEAM_ID = process.env.PLAINPHONE_APPLE_TEAM_ID ?? "P7698GU4AV";
/** Paths the app opens. Keep in sync with APP_LINK_PATHS in server/src/app.ts. */
const LINK_PATHS = ["/auth/app", "/pair", "/invite"];
const FONTS = "assets/fonts";
const DEFAULT_BUNDLE_ID = "org.plainphone.app";
const DEFAULT_ANDROID_PACKAGE = "org.plainphone.parent";
/**
 * The identifiers of "Plainphone for parents" in the stores: App Store id 6836060652 is the bundle
 * org.plainphone.parent (built with PLAINPHONE_BUNDLE_ID, docs/parent-app.md "Identity"), and
 * Google Play has org.plainphone.parent. A build with the default org.plainphone.app is a
 * different App Store record, so it does not link to this one.
 */
export const STORE_BUNDLE_ID = "org.plainphone.parent";
export const STORE_ANDROID_PACKAGE = "org.plainphone.parent";
/** The local Expo module with the Screen Time APIs (Family Controls, ManagedSettings, DeviceActivity). */
export const SCREEN_TIME_MODULE = "plainphone-screentime";

/**
 * Leaves the Screen Time module out of the Podfile's autolinking, so a Parent-only iPhone build
 * links none of the Screen Time frameworks. App Review rejects an app that ships those APIs
 * without an approved use (guideline 2.5.1); only a Child build (PLAINPHONE_IOS_CHILD=1) has one.
 * Running it again on an already rewritten Podfile (prebuild without --clean) changes nothing.
 * Throws if the Podfile has neither form, so a template change cannot silently bring the
 * frameworks back.
 */
export function excludeScreenTimeModule(podfile: string): string {
  if (EXCLUDED_LINE.test(podfile)) return podfile;
  if (!PLAIN_LINE.test(podfile)) {
    throw new Error("Podfile has no plain `use_expo_modules!` line; cannot leave out the Screen Time module");
  }
  return podfile.replace(PLAIN_LINE, `$1use_expo_modules!(exclude: ['${SCREEN_TIME_MODULE}'])`);
}

/** Undoes excludeScreenTimeModule, so a Child build made from a Parent `ios/` still links the module. */
export function includeScreenTimeModule(podfile: string): string {
  return podfile.replace(EXCLUDED_LINE, "$1use_expo_modules!");
}

const PLAIN_LINE = /^([ \t]*)use_expo_modules![ \t]*$/m;
const EXCLUDED_LINE = new RegExp(`^([ \\t]*)use_expo_modules!\\(exclude: \\['${SCREEN_TIME_MODULE}'\\]\\)[ \\t]*$`, "m");

const withScreenTimeModule = (child: boolean): ConfigPlugin => (config) =>
  withPodfile(config, (podfile) => {
    const edit = child ? includeScreenTimeModule : excludeScreenTimeModule;
    podfile.modResults.contents = edit(podfile.modResults.contents);
    return podfile;
  });

const baseConfig = (
  config: ConfigContext["config"],
  bundleId = process.env.PLAINPHONE_BUNDLE_ID ?? DEFAULT_BUNDLE_ID,
  androidPackage = process.env.PLAINPHONE_ANDROID_PACKAGE ?? DEFAULT_ANDROID_PACKAGE,
): ExpoConfig => ({
  ...config,
  name: "Plainphone",
  slug: "plainphone-parent",
  scheme: "plainphone",
  version: "0.1.0",
  orientation: "portrait",
  icon: "./assets/icon.png",
  userInterfaceStyle: "automatic",
  backgroundColor: "#f5f5f3",
  locales: { en: "./locales/en.json", da: "./locales/da.json", sv: "./locales/sv.json", nb: "./locales/nb.json", de: "./locales/de.json", fr: "./locales/fr.json" },
  ios: {
    bundleIdentifier: bundleId,
    appleTeamId: APPLE_TEAM_ID,
    buildNumber: "1",
    entitlements: { "com.apple.developer.usernotifications.time-sensitive": true },
    supportsTablet: true,
    associatedDomains: [`applinks:${HOST}`],
    infoPlist: {
      CFBundleAllowMixedLocalizations: true,
      CFBundleLocalizations: ["en", "da"],
      CFBundleDevelopmentRegion: "en",
      ITSAppUsesNonExemptEncryption: false,
    },
    privacyManifests: {
      NSPrivacyTracking: false,
      NSPrivacyTrackingDomains: [],
      // Kept on the server and linked to the account (docs/privacy.md): the sign-in email, a
      // number to call back (check-ins, SOS), the approved contacts the parent enters for a
      // phone, and what the parent writes (phone names, rules, messages, requests).
      NSPrivacyCollectedDataTypes: [
        "NSPrivacyCollectedDataTypeEmailAddress",
        "NSPrivacyCollectedDataTypePhoneNumber",
        "NSPrivacyCollectedDataTypeContacts",
        "NSPrivacyCollectedDataTypeOtherUserContent",
      ].map((type) => ({
        NSPrivacyCollectedDataType: type,
        NSPrivacyCollectedDataTypeLinked: true,
        NSPrivacyCollectedDataTypeTracking: false,
        NSPrivacyCollectedDataTypePurposes: ["NSPrivacyCollectedDataTypePurposeAppFunctionality"],
      })),
    },
  },
  android: {
    package: androidPackage,
    googleServicesFile: process.env.PLAINPHONE_PARENT_GOOGLE_SERVICES_FILE,
    versionCode: 1,
    adaptiveIcon: {
      backgroundColor: "#141414",
      foregroundImage: "./assets/android-icon-foreground.png",
      backgroundImage: "./assets/android-icon-background.png",
      monochromeImage: "./assets/android-icon-monochrome.png",
    },
    // Only what the app uses: the camera for the pairing QR code and notifications.
    permissions: ["android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS"],
    // Pulled in by libraries, not used by the app.
    blockedPermissions: [
      "com.google.android.gms.permission.AD_ID",
      "android.permission.RECORD_AUDIO",
      "android.permission.SYSTEM_ALERT_WINDOW",
      "android.permission.READ_EXTERNAL_STORAGE",
      "android.permission.WRITE_EXTERNAL_STORAGE",
      "android.permission.USE_BIOMETRIC",
      "android.permission.USE_FINGERPRINT",
    ],
    intentFilters: [
      {
        action: "VIEW",
        autoVerify: true,
        data: LINK_PATHS.map((pathPrefix) => ({ scheme: "https", host: HOST, pathPrefix })),
        category: ["BROWSABLE", "DEFAULT"],
      },
    ],
    predictiveBackGestureEnabled: true,
  },
  web: {
    favicon: "./assets/favicon.png",
    output: "single",
  },
  plugins: [
    // react-native-purchases 12: RevenueCat's iOS pods from their release commits (CocoaPods trunk takes no new versions).
    "./plugins/with-revenuecat-pods",
    // Android: a trip to the bank's app must not close Google Play's purchase sheet.
    "./plugins/with-purchase-return",
    "expo-router",
    "expo-localization",
    "expo-secure-store",
    // Brand type, built into the app (no loading at start-up). OFL, see assets/fonts/OFL-*.txt.
    // In code: fonts in src/lib/theme.ts. iOS takes the family from the file; Android gets the same names.
    [
      "expo-font",
      {
        ios: { fonts: [`./${FONTS}/SchibstedGrotesk-Regular.ttf`, `./${FONTS}/SchibstedGrotesk-Bold.ttf`, `./${FONTS}/IBMPlexMono-Medium.ttf`] },
        android: {
          fonts: [
            {
              fontFamily: "Schibsted Grotesk",
              fontDefinitions: [
                { path: `./${FONTS}/SchibstedGrotesk-Regular.ttf`, weight: 400 },
                { path: `./${FONTS}/SchibstedGrotesk-Bold.ttf`, weight: 700 },
              ],
            },
            { fontFamily: "IBMPlexMono-Medium", fontDefinitions: [{ path: `./${FONTS}/IBMPlexMono-Medium.ttf`, weight: 500 }] },
          ],
        },
      },
    ],
    [
      "expo-splash-screen",
      {
        image: "./assets/splash-icon.png",
        imageWidth: 120,
        backgroundColor: "#f5f5f3",
        dark: { image: "./assets/splash-icon-dark.png", backgroundColor: "#0f0f0f" },
      },
    ],
    [
      "expo-camera",
      {
        cameraPermission: "Plainphone uses the camera to scan the pairing code shown on a phone.",
        microphonePermission: false,
        recordAudioAndroid: false,
        barcodeScannerEnabled: true,
      },
    ],
    [
      "expo-notifications",
      {
        // White-on-transparent status bar icon; Android tints it with the colour below.
        icon: "./assets/notification-icon.png",
        color: "#141414",
        defaultChannel: "normal",
        mode: process.env.PLAINPHONE_APNS_ENVIRONMENT === "production" ? "production" : "development",
      },
    ],
  ],
  experiments: { typedRoutes: true },
  // iosChildRole: the iPhone build offers "A child's phone" (docs/ios/architecture.md, phase 1).
  // Off unless built with PLAINPHONE_IOS_CHILD=1; then the app needs iOS 26 and Family Controls.
  // officialStore: whether this build carries the App Store / Google Play identifiers, so "Rate the
  // app" and "Share the app" (src/lib/store.ts) never send a self-built copy to our store pages.
  extra: {
    serverUrl: SERVER_URL,
    iosChildRole: process.env.PLAINPHONE_IOS_CHILD === "1",
    officialStore: { ios: bundleId === STORE_BUNDLE_ID, android: androidPackage === STORE_ANDROID_PACKAGE },
  },
});

// Only native release tasks require store keys. Expo exports and debug builds stay keyless.
const withStoreKeys: ConfigPlugin = (config) => {
  config = withAppBuildGradle(config, (mod) => {
    const marker = "// Plainphone store key";
    if (!mod.modResults.contents.includes(marker)) {
      mod.modResults.contents += `
${marker}
tasks.matching { it.name == 'preReleaseBuild' }.configureEach {
    doFirst {
        if (!System.getenv('EXPO_PUBLIC_REVENUECAT_ANDROID_KEY')?.startsWith('goog_')) {
            throw new GradleException('Missing EXPO_PUBLIC_REVENUECAT_ANDROID_KEY')
        }
    }
}
`;
    }
    return mod;
  });
  return withXcodeProject(config, (mod) => {
    const project = mod.modResults;
    const name = "Check Plainphone store key";
    const phases = project.getPBXObject("PBXShellScriptBuildPhase") ?? {};
    if (!Object.values(phases).some((phase) =>
      typeof phase === "object" && phase && "name" in phase && String(phase.name).includes(name))) {
      project.addBuildPhase([], "PBXShellScriptBuildPhase", name, project.getFirstTarget().uuid, {
        shellPath: "/bin/sh",
        shellScript: 'if [ "$CONFIGURATION" = Release ]; then case "$EXPO_PUBLIC_REVENUECAT_IOS_KEY" in appl_?*) ;; *) echo "error: Missing EXPO_PUBLIC_REVENUECAT_IOS_KEY"; exit 1 ;; esac; fi',
      });
    }
    return mod;
  });
};

export default ({ config }: ConfigContext): ExpoConfig => {
  // Parent-only builds ship without the Screen Time APIs (see excludeScreenTimeModule).
  return withStoreKeys(withScreenTimeModule(process.env.PLAINPHONE_IOS_CHILD === "1")(baseConfig(config)));
};
