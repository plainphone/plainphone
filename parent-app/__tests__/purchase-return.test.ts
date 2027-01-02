// SPDX-License-Identifier: Apache-2.0
//
// A purchase must survive a trip to the buyer's bank app on Android (plugins/with-purchase-return.js).
const { execFileSync } = jest.requireActual<typeof import("node:child_process")>("node:child_process");

it("opens the Android app as singleTop, in one task, and keeps the app's links", () => {
  // Expo's real steps in their real order: its scheme step only finds the activity while it is singleTask.
  const json = execFileSync(process.execPath, [require.resolve("expo/bin/cli"), "config", "--type", "introspect", "--json"], {
    encoding: "utf8",
    env: { ...process.env, EXPO_OFFLINE: "1", EXPO_NO_TELEMETRY: "1" },
    stdio: ["ignore", "pipe", "ignore"],
  });
  const [activity] = JSON.parse(json)._internal.modResults.android.manifest.manifest.application[0].activity;
  expect(activity.$["android:name"]).toBe(".MainActivity");
  expect(activity.$["android:launchMode"]).toBe("singleTop");
  expect(activity.$["android:documentLaunchMode"]).toBe("never");
  const links = JSON.stringify(activity["intent-filter"]);
  expect(links).toContain('"android:scheme":"plainphone"');
  for (const path of ["/auth/app", "/pair", "/invite"]) expect(links).toContain(`"android:pathPrefix":"${path}"`);
}, 60_000);
