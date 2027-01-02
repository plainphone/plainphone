// SPDX-License-Identifier: Apache-2.0
//
// Expo's template makes MainActivity `singleTask`: opening the app again from its icon then closes everything on
// top of it, also Google Play's purchase sheet. RevenueCat asks for `standard` or `singleTop`, since a buyer may
// leave to approve the payment in their bank's app:
// https://www.revenuecat.com/docs/getting-started/installation/reactnative
// Expo has no setting for it (SDK 58), hence this plugin.
//
// `documentLaunchMode="never"` keeps what `singleTask` did for senders that ask for a separate task (mail apps).
// Not handled: Android can still open a second MainActivity, on top of the sheet or in the app a link was tapped in
// (docs/parent-app.md).
const { AndroidConfig, withAndroidManifest } = require("expo/config-plugins");

// Expo's own scheme step looks for the `singleTask` activity. It runs before this one.
module.exports = function withPurchaseReturn(config) {
  return withAndroidManifest(config, (mod) => {
    const { $ } = AndroidConfig.Manifest.getMainActivityOrThrow(mod.modResults);
    $["android:launchMode"] = "singleTop";
    $["android:documentLaunchMode"] = "never";
    return mod;
  });
};
