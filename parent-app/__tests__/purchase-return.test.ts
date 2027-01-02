// SPDX-License-Identifier: Apache-2.0
//
// A purchase must survive a trip to the buyer's bank app on Android (plugins/with-purchase-return.js).
import { closeExtraCopies } from "../plugins/with-purchase-return";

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

describe("a second copy of the Android app", () => {
  const file = "package/android/app/src/main/java/com/helloworld/MainActivity.kt";
  const template = execFileSync("tar", ["-xzOf", require.resolve("expo/template.tgz"), file], { encoding: "utf8" });
  const code = closeExtraCopies(template);

  it("closes without rendering, and hands its link to the open app", () => {
    const steps = ["extraCopy = !isTaskRoot", "setIntent(Intent())", "super.onCreate(null)", "finish()", "if (!fromIcon)", "startActivity("];
    const positions = steps.map((step) => code.indexOf(step));
    expect(positions).not.toContain(-1);
    expect(positions).toEqual([...positions].sort((a, b) => a - b));
    expect(code).toContain("FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP");
    expect(code).toContain("if (extraCopy) null else super.getMainComponentName()");
  });

  it("is handled once, also on a second prebuild", () => {
    expect(closeExtraCopies(code)).toBe(code);
  });

  it("stops the prebuild when Expo's template changes", () => {
    expect(() => closeExtraCopies(template.replace("super.onCreate(null)", ""))).toThrow(/with-purchase-return/);
  });
});
