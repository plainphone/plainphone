// SPDX-License-Identifier: Apache-2.0
//
// react-native-purchases 12 needs PurchasesHybridCommon and RevenueCat versions that RevenueCat no longer
// publishes to CocoaPods trunk (trunk is read-only since December 2026). Both podspecs still ship in
// RevenueCat's GitHub repositories, so this plugin points the Podfile at them, pinned to the commit of each
// release tag: the podspec is Ruby that pod install runs, so a moved tag must not change it. The versions follow
// the installed react-native-purchases: PurchasesHybridCommon is read from RNPurchases.podspec and looked up
// below. An unknown version stops the prebuild with a message, so an SDK update never builds against the wrong
// native SDK. Remove the plugin when the app builds iOS with Swift Package Manager (Expo SDK 59 or later).
const fs = require("node:fs");
const path = require("node:path");
const { withPodfile } = require("expo/config-plugins");

// PurchasesHybridCommon version -> its release commit, and the RevenueCat iOS version its podspec pins
// (s.dependency 'RevenueCat', '<version>') with that release's commit. For a new version:
//   gh api repos/RevenueCat/purchases-hybrid-common/commits/<phc> --jq .sha
//   gh api repos/RevenueCat/purchases-ios/commits/<revenuecat> --jq .sha
const PODS = {
  "21.12.0": {
    phcCommit: "1b26093f1339f6a738aeab05184da1443862c6dd",
    revenueCat: "5.112.0",
    revenueCatCommit: "1914ba7263c7896c56630d81f8c13f6d00d65493",
  },
};

const BEGIN = "# with-revenuecat-pods begin";
const END = "# with-revenuecat-pods end";

function purchasesHybridCommonVersion(projectRoot) {
  const pkg = require.resolve("react-native-purchases/package.json", { paths: [projectRoot] });
  const spec = fs.readFileSync(path.join(path.dirname(pkg), "RNPurchases.podspec"), "utf8");
  const match = spec.match(/dependency\s+["']PurchasesHybridCommon["']\s*,\s*["']([^"']+)["']/);
  if (!match) {
    throw new Error("with-revenuecat-pods: RNPurchases.podspec names no PurchasesHybridCommon version");
  }
  return match[1];
}

function podBlock(projectRoot) {
  const phc = purchasesHybridCommonVersion(projectRoot);
  const pods = PODS[phc];
  if (!pods) {
    throw new Error(
      `with-revenuecat-pods: react-native-purchases needs PurchasesHybridCommon ${phc}, which this plugin does not ` +
        "know. Add it to PODS with its commit and the RevenueCat version from " +
        `https://github.com/RevenueCat/purchases-hybrid-common/blob/${phc}/PurchasesHybridCommon.podspec`,
    );
  }
  const raw = "https://raw.githubusercontent.com/RevenueCat";
  return [
    `  ${BEGIN}: RevenueCat's podspecs at their release commits, since CocoaPods trunk has no new versions`,
    `  # RevenueCat ${pods.revenueCat}, PurchasesHybridCommon ${phc}`,
    `  pod 'RevenueCat', :podspec => '${raw}/purchases-ios/${pods.revenueCatCommit}/RevenueCat.podspec'`,
    `  pod 'PurchasesHybridCommon', :podspec => '${raw}/purchases-hybrid-common/${pods.phcCommit}/PurchasesHybridCommon.podspec'`,
    `  ${END}`,
  ].join("\n");
}

module.exports = function withRevenueCatPods(config) {
  return withPodfile(config, (cfg) => {
    const block = podBlock(cfg.modRequest.projectRoot);
    // a prebuild without --clean keeps the Podfile: replace an earlier block, so an SDK update takes effect
    const podfile = cfg.modResults.contents.replace(/\n[ \t]*# with-revenuecat-pods begin[\s\S]*?# with-revenuecat-pods end/, "");
    const anchor = /^(\s*use_expo_modules!.*)$/m;
    if (!anchor.test(podfile)) {
      throw new Error("with-revenuecat-pods: found no use_expo_modules! line in the Podfile");
    }
    cfg.modResults.contents = podfile.replace(anchor, `$1\n${block}`);
    return cfg;
  });
};
