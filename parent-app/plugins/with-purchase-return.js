// SPDX-License-Identifier: Apache-2.0
//
// Expo's template makes MainActivity `singleTask`: opening the app again from its icon then closes everything on
// top of it, also Google Play's purchase sheet. RevenueCat asks for `standard` or `singleTop`, since a buyer may
// leave to approve the payment in their bank's app:
// https://www.revenuecat.com/docs/getting-started/installation/reactnative
// Expo has no setting for it (SDK 58), hence this plugin.
//
// `singleTop` alone lets Android open a second MainActivity: on top of the sheet, or inside the app a link was
// tapped in. `isTaskRoot` tells such a copy apart. It closes before it renders, and hands its link to the open app.
// `documentLaunchMode="never"` keeps what `singleTask` did for senders that ask for a separate task (mail apps).
const { AndroidConfig, withAndroidManifest, withMainActivity } = require("expo/config-plugins");

const MARKER = "// with-purchase-return";

const ON_CREATE = `${MARKER}
    val opened = intent
    extraCopy = !isTaskRoot
    // The modules read the link in onCreate: without this, a sign-in link would arrive twice.
    if (extraCopy) setIntent(Intent())
    super.onCreate(null)
    if (extraCopy) {
      // First, so that CLEAR_TOP below finds the open app and not this copy.
      finish()
      val fromIcon = opened.action == Intent.ACTION_MAIN && opened.hasCategory(Intent.CATEGORY_LAUNCHER) &&
        opened.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0
      // From the icon, closing is enough: what was open, such as the purchase sheet, is in front again.
      if (!fromIcon) {
        startActivity(
          Intent(opened).setClass(this, MainActivity::class.java).setFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
          )
        )
      }
    }`;

const EDITS = [
  [/^import android\.os\.Bundle$/m, "import android.content.Intent\nimport android.os.Bundle"],
  [/^class MainActivity : ReactActivity\(\) \{$/m, "$&\n  /** A second copy of the app: closes at once and never renders. */\n  private var extraCopy = false\n"],
  [/super\.onCreate\(null\)/, () => ON_CREATE],
  // No component name: React Native sets up the activity without starting the app in it.
  [/(fabricEnabled\s*\))\s*\{\s*\}/, "$1 {\n            override fun getMainComponentName(): String? = if (extraCopy) null else super.getMainComponentName()\n          }"],
];

/** Throws when Expo's template changes, so a build never ships `singleTop` without the handling of copies. */
function closeExtraCopies(mainActivity) {
  if (mainActivity.includes(MARKER)) return mainActivity; // prebuild without --clean
  return EDITS.reduce((code, [anchor, replacement]) => {
    if (!anchor.test(code)) throw new Error(`with-purchase-return: MainActivity has no ${anchor}`);
    return code.replace(anchor, replacement);
  }, mainActivity);
}

// Expo's own scheme step looks for the `singleTask` activity. It runs before this one.
module.exports = function withPurchaseReturn(config) {
  config = withAndroidManifest(config, (mod) => {
    const { $ } = AndroidConfig.Manifest.getMainActivityOrThrow(mod.modResults);
    $["android:launchMode"] = "singleTop";
    $["android:documentLaunchMode"] = "never";
    return mod;
  });
  return withMainActivity(config, (mod) => {
    mod.modResults.contents = closeExtraCopies(mod.modResults.contents);
    return mod;
  });
};
module.exports.closeExtraCopies = closeExtraCopies;
