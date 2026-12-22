// SPDX-License-Identifier: Apache-2.0
import appConfig, { excludeScreenTimeModule } from "../app.config";

const context = {
  projectRoot: process.cwd(),
  staticConfigPath: null,
  packageJsonPath: null,
  config: {},
};

describe("native app identifiers", () => {
  const originalEnv = process.env;

  beforeEach(() => {
    process.env = { ...originalEnv };
    delete process.env.PLAINPHONE_BUNDLE_ID;
    delete process.env.PLAINPHONE_ANDROID_PACKAGE;
  });

  afterEach(() => {
    process.env = originalEnv;
  });

  it("uses the App Store bundle ID and the Android parent package", () => {
    const config = appConfig(context);
    expect(config.ios?.bundleIdentifier).toBe("org.plainphone.app");
    expect(config.android?.package).toBe("org.plainphone.parent");
  });

  it("allows each platform identifier to be overridden independently", () => {
    process.env.PLAINPHONE_BUNDLE_ID = "org.example.ios-test";
    expect(appConfig(context).ios?.bundleIdentifier).toBe("org.example.ios-test");
    expect(appConfig(context).android?.package).toBe("org.plainphone.parent");

    delete process.env.PLAINPHONE_BUNDLE_ID;
    process.env.PLAINPHONE_ANDROID_PACKAGE = "org.example.android.test";
    expect(appConfig(context).ios?.bundleIdentifier).toBe("org.plainphone.app");
    expect(appConfig(context).android?.package).toBe("org.example.android.test");
  });

  it("marks only a build with the store identifiers as the store build (Rate and Share the app)", () => {
    // App Store id 6836060652 is org.plainphone.parent; the default org.plainphone.app is another record.
    expect(appConfig(context).extra?.officialStore).toEqual({ ios: false, android: true });
    process.env.PLAINPHONE_BUNDLE_ID = "org.plainphone.parent";
    expect(appConfig(context).extra?.officialStore).toEqual({ ios: true, android: true });
    process.env.PLAINPHONE_BUNDLE_ID = "org.example.ios-test";
    process.env.PLAINPHONE_ANDROID_PACKAGE = "org.example.android.test";
    expect(appConfig(context).extra?.officialStore).toEqual({ ios: false, android: false });
  });
});

describe("iOS privacy manifest", () => {
  // What the app sends to the server and the server keeps linked to the account
  // (docs/privacy.md): the sign-in email address, a number to call back, the approved
  // contacts the parent enters for a phone, and what the parent writes (phone names,
  // rules, messages, requests). Nothing is used for tracking, and every item serves
  // the app's own function.
  const linked = (type: string) => ({
    NSPrivacyCollectedDataType: type,
    NSPrivacyCollectedDataTypeLinked: true,
    NSPrivacyCollectedDataTypeTracking: false,
    NSPrivacyCollectedDataTypePurposes: ["NSPrivacyCollectedDataTypePurposeAppFunctionality"],
  });

  it("declares the data the app collects, without tracking", () => {
    const manifest = appConfig(context).ios?.privacyManifests;
    expect(manifest?.NSPrivacyTracking).toBe(false);
    expect(manifest?.NSPrivacyTrackingDomains).toEqual([]);
    expect(manifest?.NSPrivacyCollectedDataTypes).toEqual([
      linked("NSPrivacyCollectedDataTypeEmailAddress"),
      linked("NSPrivacyCollectedDataTypePhoneNumber"),
      linked("NSPrivacyCollectedDataTypeContacts"),
      linked("NSPrivacyCollectedDataTypeOtherUserContent"),
    ]);
  });
});

describe("Screen Time module in iPhone builds", () => {
  // App Review rejected the Parent-only build under guideline 2.5.1 because the binary linked
  // the Screen Time frameworks through the autolinked local module. Only a Child build may link it.
  const originalEnv = process.env;
  const podfile = ["target 'Plainphone' do", "  use_expo_modules!", "", "  config = use_native_modules!", "end", ""].join("\n");
  const excluded = "  use_expo_modules!(exclude: ['plainphone-screentime'])";
  // Runs the Podfile mod that withPodfile registers (the ExpoConfig type does not list `mods`).
  type PodfileMod = (config: { modResults: { contents: string }; modRequest: object }) => Promise<{ modResults: { contents: string } }>;
  const runPodfileMod = async (contents: string) => {
    const mod = (appConfig(context) as { mods?: { ios?: { podfile?: PodfileMod } } }).mods?.ios?.podfile;
    if (!mod) throw new Error("no podfile mod");
    return (await mod({ modResults: { contents }, modRequest: {} })).modResults.contents;
  };

  beforeEach(() => {
    process.env = { ...originalEnv };
    delete process.env.PLAINPHONE_IOS_CHILD;
  });

  afterEach(() => {
    process.env = originalEnv;
  });

  it("leaves the module out of autolinking and keeps the rest of the Podfile", () => {
    expect(excludeScreenTimeModule(podfile)).toBe(podfile.replace("  use_expo_modules!", excluded));
  });

  it("changes nothing when the Podfile already leaves the module out", () => {
    const once = excludeScreenTimeModule(podfile);
    expect(excludeScreenTimeModule(once)).toBe(once);
  });

  it("fails loudly when the Podfile template changes", () => {
    expect(() => excludeScreenTimeModule("target 'Plainphone' do\nend\n")).toThrow(/use_expo_modules/);
  });

  it("leaves the module out of a Parent build, also on a second prebuild", async () => {
    expect(appConfig(context).extra?.iosChildRole).toBe(false);
    const first = await runPodfileMod(podfile);
    expect(first).toContain(excluded);
    expect(await runPodfileMod(first)).toBe(first);
  });

  it("links the module in a Child build, also one made from a Parent ios/ folder", async () => {
    process.env.PLAINPHONE_IOS_CHILD = "1";
    expect(appConfig(context).extra?.iosChildRole).toBe(true);
    expect(await runPodfileMod(podfile)).toBe(podfile);
    expect(await runPodfileMod(excludeScreenTimeModule(podfile))).toBe(podfile);
  });
});

it("guards the generated iOS release phase without blocking debug builds", async () => {
  const { spawnSync } = jest.requireActual<typeof import("node:child_process")>("node:child_process");
  const addBuildPhase = jest.fn();
  const project = {
    getFirstTarget: () => ({ uuid: "fixture" }),
    getPBXObject: (_name: string) => undefined,
    addBuildPhase,
  };
  type Mod = (config: { modResults: typeof project; modRequest: object }) => Promise<unknown>;
  const mod = (appConfig(context) as { mods?: { ios?: { xcodeproj?: Mod } } }).mods?.ios?.xcodeproj;
  if (!mod) throw new Error("Missing Xcode project mod");
  await mod({ modResults: project, modRequest: {} });
  const script = addBuildPhase.mock.calls[0][4].shellScript;
  const run = (configuration: string, key = "") =>
    spawnSync("/bin/sh", ["-c", script], {
      env: { NODE_ENV: "test", CONFIGURATION: configuration, EXPO_PUBLIC_REVENUECAT_IOS_KEY: key },
    }).status;
  expect(run("Debug")).toBe(0);
  expect(run("Release")).toBe(1);
  expect(run("Release", ["appl", "fixture"].join("_"))).toBe(0);
});
