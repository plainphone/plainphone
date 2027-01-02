// SPDX-License-Identifier: Apache-2.0
import { sql } from "drizzle-orm";
import {
  type AnyPgColumn,
  boolean,
  date,
  doublePrecision,
  index,
  integer,
  jsonb,
  pgTable,
  foreignKey,
  primaryKey,
  smallint,
  text,
  timestamp,
  uniqueIndex,
  uuid,
} from "drizzle-orm/pg-core";
import type { ProvisioningInfo } from "../lib/provisioning.js";
import type { IosStatus } from "../lib/ios.js";
import type { Home, StoredSettings } from "../lib/phone-settings.js";

const id = () => uuid("id").primaryKey().default(sql`gen_random_uuid()`);
const createdAt = () => timestamp("created_at", { withTimezone: true }).notNull().defaultNow();

export const users = pgTable("users", {
  id: id(),
  email: text("email").notNull().unique(),
  locale: text("locale").notNull().default("en"),
  createdAt: createdAt(),
});

/** One-time login links. Only the SHA-256 of the token is stored. */
export const magicLinks = pgTable(
  "magic_links",
  {
    id: id(),
    email: text("email").notNull(),
    tokenHash: text("token_hash").notNull().unique(),
    expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
    usedAt: timestamp("used_at", { withTimezone: true }),
    createdAt: createdAt(),
  },
  (t) => [index("magic_links_expires_idx").on(t.expiresAt)],
);

export const sessions = pgTable(
  "sessions",
  {
    id: id(),
    userId: uuid("user_id")
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    tokenHash: text("token_hash").notNull().unique(),
    expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
    createdAt: createdAt(),
  },
  (t) => [index("sessions_user_idx").on(t.userId), index("sessions_expires_idx").on(t.expiresAt)],
);

export const households = pgTable("households", {
  id: id(),
  name: text("name").notNull(),
  /** Weekly summary (docs/weekly-summary.md): one calm mail or push per week instead of a stream of alerts. */
  summaryEnabled: boolean("summary_enabled").notNull().default(true),
  summaryByMail: boolean("summary_by_mail").notNull().default(true),
  summaryByPush: boolean("summary_by_push").notNull().default(true),
  /** With the summary on, "can wait" events go into it instead of a push or mail. */
  actNowOnly: boolean("act_now_only").notNull().default(true),
  /** 0 = Sunday ... 6 = Saturday, at hour:minute in `timeZone`. */
  summaryDay: smallint("summary_day").notNull().default(0),
  summaryHour: smallint("summary_hour").notNull().default(18),
  summaryMinute: smallint("summary_minute").notNull().default(0),
  timeZone: text("time_zone").notNull().default("Europe/Copenhagen"),
  /** When the weekly summary went live for this household: no summary before it has a full week of history behind it. */
  summarySince: timestamp("summary_since", { withTimezone: true }).notNull().defaultNow(),
  /** Hosted plan (docs/billing.md). Only read while BILLING_ENABLED is on. */
  plan: text("plan", { enum: ["free", "plus"] }).notNull().default("free"),
  /** Who granted the paid plan: a Play subscription, a Stripe subscription or Mahope by hand. */
  planSource: text("plan_source", { enum: ["play", "stripe", "manual", "revenuecat"] }),
  /** The paid plan ends here (null: no end, only for manual grants). */
  planUntil: timestamp("plan_until", { withTimezone: true }),
  createdAt: createdAt(),
});

/** Parents (and adults with a Self profile) who manage the household's phones. */
export const householdMembers = pgTable(
  "household_members",
  {
    householdId: uuid("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    userId: uuid("user_id")
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    role: text("role", { enum: ["owner", "parent"] }).notNull(),
    createdAt: createdAt(),
  },
  (t) => [primaryKey({ columns: [t.householdId, t.userId] })],
);

export const householdInvites = pgTable("household_invites", {
  id: id(),
  householdId: uuid("household_id")
    .notNull()
    .references(() => households.id, { onDelete: "cascade" }),
  trustedPhoneId: uuid("trusted_phone_id").references((): AnyPgColumn => phones.id, { onDelete: "cascade" }),
  email: text("email").notNull(),
  tokenHash: text("token_hash").notNull().unique(),
  invitedBy: uuid("invited_by").references(() => users.id, { onDelete: "set null" }),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  acceptedAt: timestamp("accepted_at", { withTimezone: true }),
  createdAt: createdAt(),
});

export const UPDATE_ERROR_CODES = [
  "battery_exemption_missing",
  "network",
  "signature_mismatch",
  "version_not_newer",
  "metadata_mismatch",
  "install_failed",
  "unknown",
] as const;

export type StatusNotice = { id?: string; receivedAt: string };

/** What the phone reports about itself and its lock (`PUT /device/status`). */
export const FILTER_METHODS = ["vpn", "privateDns"] as const;
export const PRIVATE_DNS_ISSUES = ["off", "automatic", "wrongHost", "waiting", "unverified", "alwaysOn", "strictDns"] as const;
export type FilterMethod = (typeof FILTER_METHODS)[number];
/** Where the Android app came from: GitHub Releases and F-Droid, or Google Play (docs/play/play-edition.md). */
export const DISTRIBUTIONS = ["github", "play"] as const;
export type Distribution = (typeof DISTRIBUTIONS)[number];

export interface DeviceStatus {
  /** iPhones only (docs/ios/architecture.md). */
  ios?: IosStatus;
  pushProvider?: "none" | "fcm" | "unifiedpush";
  filterMethod?: FilterMethod;
  filterWorking?: boolean;
  filterIssue?: (typeof PRIVATE_DNS_ISSUES)[number];
  /** Server-side alert state, preserved across inconclusive reports for the same method. */
  lastConfirmedFilterWorking?: boolean;
  lockIntactWithoutFilter?: boolean;
  appVersion: string;
  androidVersion?: string;
  /** Missing on apps from before the Play edition: `github`. */
  distribution?: Distribution;
  appVersionCode?: number;
  update?: {
    state: "upToDate" | "available" | "installing" | "prompted" | "refused" | "failed";
    errorCode?: (typeof UPDATE_ERROR_CODES)[number];
    detail: string | null;
    checkedAt: string | null;
    latestVersion: string | null;
  };
  batteryPct: number | null;
  charging: boolean | null;
  deviceOwner: boolean;
  /** Every lock policy was applied and no maintenance unlock is running. */
  lockIntact: boolean;
  /** A PIN maintenance unlock is running on the phone. */
  maintenance: boolean;
  /** Names of the lock steps that failed. */
  failedPolicies: string[];
  /** Lock steps lifted on purpose for a parent-approved window, each with its deadline. The lock still counts as intact until then. */
  liftedPolicies?: { name: string; until: string }[];
  /** Set by the sweeper when it told the parents that a lifted step was never put back. */
  liftedOverdueAlertedAt?: string;
  /** ETag of the rules the phone last applied. */
  rulesEtag: string | null;
  rulesReceiptConfirmed?: boolean;
  rulesReceiptReceivedAt?: string;
  webFilterActive?: boolean | null;
  rulesAppliedAt: string | null;
  /** The private DNS host the phone actually uses. */
  dnsHost: string | null;
  /** Factory reset protection on the phone: on, off, no-play-services or failed (#19). Missing on old apps. */
  resetProtection?: "on" | "off" | "no-play-services" | "failed" | null;
  /** Account types signed in on the phone ("com.google"), no names (#21). */
  accountTypes?: string[] | null;
  callRoleActionNeeded?: boolean;
  parallelAppsRemoved?: boolean;
  /** Missing on phones that predate light mode: strong. */
  mode?: "strong" | "light";
  /** What is active on the phone right now (light mode reports all of them). */
  protections?: Partial<Record<Protection, boolean>>;
  /** Minutes used today per limited package; "*" is the total. */
  timeUsed?: Record<string, number>;
  /** Play edition: the child's answer to sharing the list of apps and timeUsed. Missing where nobody is asked. */
  appDataShared?: boolean;
  /** False from a Play phone that is not the phone and SMS app: nobody filters calls and texts. */
  callsAndTextsFiltered?: boolean;
  /** The last app update window in strong mode (docs/policies.md, "App updates"). */
  appUpdates?: AppUpdateWindowReport;
}

/** What the phone reports about its last app update window. Times are the phone's own. */
export interface AppUpdateWindowReport {
  id: string;
  trigger: "night" | "parent";
  openedAt: string | null;
  closedAt: string | null;
  /** How many installed apps were updated. */
  updated: number;
  /** New apps installed during the window: hidden on the phone and sent to the parents as requests. */
  caught: string[];
  /** Why the window could not open. */
  error?: "batteryExemption" | "failed";
}

/** What the server read from the phone's key attestation (#23). No serial number or IMEI. */
export interface PhoneAttestation {
  state: "verified" | "unlocked" | "custom-os" | "failed-boot" | "unverifiable" | "revoked";
  securityLevel: "software" | "tee" | "strongbox" | null;
  deviceLocked: boolean | null;
  verifiedBootState: "verified" | "self-signed" | "unverified" | "failed" | null;
  osPatchLevel: number | null;
  revocationChecked: boolean;
  lastFailedAt?: string;
}

/** The protections a phone can report in `PUT /device/status`. */
export const PROTECTIONS = [
  "deviceOwner",
  "deviceAdmin",
  "accessibility",
  "usageAccess",
  "usageAccessGranted",
  "vpn",
  "alwaysOnVpn",
  "phoneRole",
  "smsRole",
  "notifications",
  "batteryUnrestricted",
  "privateDnsOk",
] as const;
export type Protection = (typeof PROTECTIONS)[number];

/**
 * When a phone sends its position:
 * - `off`: never,
 * - `find`: only when a parent presses Find,
 * - `checkin`: on Find, and once when an "Are you okay?" goes unanswered (the default for a child),
 * - `always`: every 5 minutes, plus the above. The phone shows this all the time.
 */
export const LOCATION_MODES = ["off", "find", "checkin", "always"] as const;
/** docs/ios/architecture.md, "Capability map". */
export const PLATFORMS = ["android", "ios"] as const;
/** The age presets (lib/age-presets.ts holds what each one sets). */
export const AGE_PRESET_IDS = ["8-9", "10-11", "12-13", "14plus"] as const;
export const IOS_TIERS = ["family_controls", "supervised"] as const;
export type LocationMode = (typeof LOCATION_MODES)[number];

export const phones = pgTable(
  "phones",
  {
    id: id(),
    householdId: uuid("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    name: text("name").notNull(),
    profile: text("profile", { enum: ["child", "self"] }).notNull(),
    /** The child phone reads its contacts and suggests them to the parents (off by default). */
    suggestDeviceContacts: boolean("suggest_device_contacts").notNull().default(false),
    allowServerMove: boolean("allow_server_move"),
    awaitingServerMove: boolean("awaiting_server_move").notNull().default(false),
    lightContactRestriction: boolean("light_contact_restriction").notNull().default(true),
    /** Null preserves the always-on contact restriction on previously paired Strong Self phones. */
    selfScheduleContacts: boolean("self_schedule_contacts").default(false),
    mode: text("mode", { enum: ["strong", "light"] }).notNull().default("strong"),
    /** iPhone support (docs/ios/architecture.md); existing phones are Android. */
    platform: text("platform", { enum: PLATFORMS }).notNull().default("android"),
    /** Only on iPhones: Family Controls alone, or supervised with Apple Configurator. Android's tier is `mode`. */
    iosTier: text("ios_tier", { enum: IOS_TIERS }),
    language: text("language", { enum: ["da", "en", "sv", "nb", "de", "fr"] }),
    lockSystemLanguage: boolean("lock_system_language").notNull().default(true),
    filterMethod: text("filter_method", { enum: FILTER_METHODS }).notNull().default("vpn"),
    /** Open mode (docs/open-mode.md): all apps allowed except the block list. */
    openMode: boolean("open_mode").notNull().default(false),
    /** App categories ("social", "gambling") whose known apps are on the block list in open mode. */
    blockedAppCategories: text("blocked_app_categories").array().notNull().default(sql`'{}'::text[]`),
    timezone: text("timezone").notNull().default("Europe/Copenhagen"),
    deviceTokenHash: text("device_token_hash").unique(),
    /** Opaque id used as the DNS-over-TLS ClientID (`<dnsClientId>.dns.plainphone.org`). */
    dnsClientId: text("dns_client_id").notNull().unique(),
    /** True when the DNS service has not yet received the latest DNS rules. */
    dnsDirty: boolean("dns_dirty").notNull().default(true),
    /** Bumped on every sync attempt, so an older attempt cannot clear dnsDirty. */
    dnsVersion: integer("dns_version").notNull().default(0),
    /**
     * Set the first time the DNS service accepted this phone's ClientID, and never cleared.
     * Until then the phone must not switch to its private DNS host: the DNS service answers
     * REFUSED for ClientIDs it does not know, so the phone would lose DNS entirely.
     */
    dnsConfirmedAt: timestamp("dns_confirmed_at", { withTimezone: true }),
    dnsConfirmedProvider: text("dns_confirmed_provider"),
    /** Kept equal to `locationMode !== "off"`, for phones and clients that only know the boolean. */
    locationEnabled: boolean("location_enabled").notNull(),
    updateRequestedAt: timestamp("update_requested_at", { withTimezone: true }),
    /** When the phone sends its position (docs/location.md). */
    locationMode: text("location_mode", { enum: LOCATION_MODES }).notNull().default("off"),
    /** "always" is time-boxed: after this the phone falls back to "checkin" (sweeper). */
    locationAlwaysUntil: timestamp("location_always_until", { withTimezone: true }),
    locateRequestedAt: timestamp("locate_requested_at", { withTimezone: true }),
    fcmToken: text("fcm_token"),
    fcmValidationKey: text("fcm_validation_key"),
    unifiedPushEndpoint: text("unified_push_endpoint"),
    pushWakeups: boolean("push_wakeups").notNull().default(false),
    preferUnifiedPush: boolean("prefer_unified_push").notNull().default(false),
    deviceInfo: jsonb("device_info").$type<Record<string, string>>(),
    pairedAt: timestamp("paired_at", { withTimezone: true }),
    setupUndoMinutes: integer("setup_undo_minutes"),
    setupCompletedAt: timestamp("setup_completed_at", { withTimezone: true }),
    /**
     * Set when the parents asked to release the phone: it switches Plainphone off on its own
     * and then calls `POST /device/released`, which deletes this row. Until then the rules
     * document carries `release: true`.
     */
    releaseRequestedAt: timestamp("release_requested_at", { withTimezone: true }),
    releaseSyncCount: integer("release_sync_count").notNull().default(0),
    supportEnabled: boolean("support_enabled").notNull().default(true),
    releaseWarningsEnabled: boolean("release_warnings_enabled").notNull().default(true),
    /** "Ask for more time" on the stop screen (docs/more-time.md). */
    askMoreTimeEnabled: boolean("ask_more_time_enabled").notNull().default(true),
    /** A calm notice five minutes before an app or the daily cap runs out. */
    limitWarningEnabled: boolean("limit_warning_enabled").notNull().default(true),
    sosCallbackNumber: text("sos_callback_number"),
    /**
     * When a parent last entered and confirmed the number above (null: never, or an older number
     * nobody confirmed). A request made before this moment was made against another number.
     */
    sosCallbackSetAt: timestamp("sos_callback_set_at", { withTimezone: true }),
    /** "Ask for a callback" on the SOS screen (docs/sos.md#asking-a-parent-to-call). Needs a confirmed number. */
    callbackRequestsEnabled: boolean("callback_requests_enabled").notNull().default(false),
    /** Hidden SOS and quick messages (docs/sos.md); sent in the rules' `sos` block. */
    hiddenSosPower: boolean("hidden_sos_power").notNull().default(false),
    hiddenSosPresses: smallint("hidden_sos_presses").notNull().default(4),
    hiddenSosClock: boolean("hidden_sos_clock").notNull().default(false),
    hiddenSosFeedback: text("hidden_sos_feedback", { enum: ["vibrate", "none"] }).notNull().default("vibrate"),
    /** Off for new phones since the family inbox (#119); phones from before keep what they had. */
    quickMessagesEnabled: boolean("quick_messages_enabled").notNull().default(false),
    quickSuggestionsEnabled: boolean("quick_suggestions_enabled").notNull().default(true),
    /** The family inbox and its "I'm home" check-in (docs/family-inbox.md); off until a parent turns them on. */
    familyInboxEnabled: boolean("family_inbox_enabled").notNull().default(false),
    checkInsEnabled: boolean("check_ins_enabled").notNull().default(false),
    /** Named, mutually approved family contacts (docs/extended-family.md); off until a parent turns it on. */
    extendedFamilyEnabled: boolean("extended_family_enabled").notNull().default(false),
    /** The child may share a one-time location snapshot in a conversation (docs/extended-family.md). */
    locationSnapshotsEnabled: boolean("location_snapshots_enabled").notNull().default(false),
    /** The age preset the parents last applied (docs/age-presets.md); null = none, as for phones from before. */
    agePreset: text("age_preset", { enum: AGE_PRESET_IDS }),
    /** A calm "review the rules" reminder to the parents; off until a parent turns it on. */
    reviewEnabled: boolean("review_enabled").notNull().default(false),
    reviewIntervalMonths: smallint("review_interval_months").notNull().default(3),
    reviewDueAt: timestamp("review_due_at", { withTimezone: true }),
    /** The due date the last reminder was sent for, so one date is reminded once. */
    reviewRemindedFor: timestamp("review_reminded_for", { withTimezone: true }),
    /** The family agreement (docs/family-agreement.md): the family's own words, shown on the child's phone only. */
    agreementLines: text("agreement_lines").array().notNull().default(sql`'{}'::text[]`),
    agreementAdultLines: text("agreement_adult_lines").array().notNull().default(sql`'{}'::text[]`),
    agreementEnabled: boolean("agreement_enabled").notNull().default(true),
    agreementOnHome: boolean("agreement_on_home").notNull().default(false),
    agreementUpdatedAt: timestamp("agreement_updated_at", { withTimezone: true }),
    lastSeenAt: timestamp("last_seen_at", { withTimezone: true }),
    /** The phone's own report from `PUT /device/status`; null until it has reported once. */
    deviceStatus: jsonb("device_status").$type<DeviceStatus & {
      parallelAppsRemovedNotice?: StatusNotice;
      lateGoogleAccountNotice?: StatusNotice;
      clockMovedNotice?: StatusNotice;
      installOverrun?: { policy: string; sequence?: number; receivedAt: string };
    }>(),
    /** Server time of that report. */
    statusReportedAt: timestamp("status_reported_at", { withTimezone: true }),
    /** The last hardware attestation result (#23); null until the phone attested once. */
    attestation: jsonb("attestation").$type<PhoneAttestation>(),
    attestedAt: timestamp("attested_at", { withTimezone: true }),
    /** When the parents were told the phone is offline; cleared when it is seen again. */
    offlineAlertedAt: timestamp("offline_alerted_at", { withTimezone: true }),
    /** Hours of silence before the parents are told; null = the server default, 0 = never. */
    offlineAlertHours: integer("offline_alert_hours"),
    changeReceiptsEnabled: boolean("change_receipts_enabled").notNull().default(true),
    healthBoardEnabled: boolean("health_board_enabled").notNull().default(true),
    /** Whether this phone's use is kept per day and shown in the weekly summary. */
    weeklySummaryEnabled: boolean("weekly_summary_enabled").notNull().default(true),
    /** Bedtime is silent: only parents, 112 and help lines get through (docs/bedtime.md). */
    silentBedtime: boolean("silent_bedtime").notNull().default(true),
    /** A parent next to the child may approve a request on the phone with the parent PIN. */
    pinApprovalEnabled: boolean("pin_approval_enabled").notNull().default(true),
    /** Modes on one weekly schedule replace school time and bedtime (docs/modes.md). */
    modesEnabled: boolean("modes_enabled").notNull().default(false),
    /** Strong mode: a nightly window in which Play may update approved apps (docs/policies.md, "App updates"). */
    appUpdatesEnabled: boolean("app_updates_enabled").notNull().default(true),
    /** Set when a parent pressed "Update apps now". */
    appUpdatesRequestedAt: timestamp("app_updates_requested_at", { withTimezone: true }),
    /** The last app update window the server recorded; the phone stops holding back new apps once it sees it. */
    appUpdatesReportedWindow: text("app_updates_reported_window"),
    /** The new apps of that window the server has turned into requests: the phone lets go of exactly these. */
    appUpdatesRecordedApps: text("app_updates_recorded_apps").array().notNull().default(sql`'{}'::text[]`),
    rulesRevision: integer("rules_revision").notNull().default(0),
    rulesAwaitDns: boolean("rules_await_dns").notNull().default(false),
    createdAt: createdAt(),
  },
  (t) => [index("phones_household_idx").on(t.householdId)],
);

/**
 * A pairing started by the phone. The phone shows `code`; a parent claims it.
 * The phone polls with `pollSecret` and receives its device token once.
 */
export const pairings = pgTable("pairings", {
  id: id(),
  codeHash: text("code_hash").notNull().unique(),
  pollSecretHash: text("poll_secret_hash").notNull(),
  mode: text("mode", { enum: ["strong", "light"] }).notNull(),
  deviceInfo: jsonb("device_info").$type<Record<string, string>>(),
  phoneId: uuid("phone_id").references(() => phones.id, { onDelete: "cascade" }),
  profileHint: text("profile_hint", { enum: ["child", "self"] }),
  /** What the phone said it is; `ios` only while IOS_PAIRING_ENABLED is on. */
  platform: text("platform", { enum: PLATFORMS }).notNull().default("android"),
  requiresConfirmation: boolean("requires_confirmation").notNull().default(false),
  claimedBy: uuid("claimed_by").references(() => users.id, { onDelete: "set null" }),
  /** Device token available for delivery or recovery until the first sync. */
  pendingDeviceToken: text("pending_device_token"),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  claimedAt: timestamp("claimed_at", { withTimezone: true }),
  deliveredAt: timestamp("delivered_at", { withTimezone: true }),
  createdAt: createdAt(),
});

/** Apps the phone reports as installed, and whether they may be shown. */
export const phoneApps = pgTable(
  "phone_apps",
  {
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    packageName: text("package_name").notNull(),
    label: text("label").notNull(),
    allowed: boolean("allowed").notNull(),
    /** Explicit block, distinct from the default for newly reported apps. */
    explicitlyBlocked: boolean("explicitly_blocked").notNull().default(false),
    /** Reported by the phone: dialer, messages, settings, launcher... Never hidden. */
    core: boolean("core").notNull().default(false),
    installed: boolean("installed").notNull().default(true),
    /** The parent picked it from the app catalog; the phone offers to install it. */
    requested: boolean("requested").notNull().default(false),
    reportedAt: timestamp("reported_at", { withTimezone: true }).notNull().defaultNow(),
  },
  (t) => [primaryKey({ columns: [t.phoneId, t.packageName] })],
);

/** Weekday overrides of a limit: ISO weekday ("1" = Monday) to minutes. */
export type LimitDays = Partial<Record<"1" | "2" | "3" | "4" | "5" | "6" | "7", number>>;

/** Daily time limits. packageName "*" is the cap for all non-core apps together. */
export const timeLimits = pgTable(
  "time_limits",
  {
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    packageName: text("package_name").notNull(),
    minutes: integer("minutes").notNull(),
    days: jsonb("days").$type<LimitDays>().notNull().default({}),
  },
  (t) => [primaryKey({ columns: [t.phoneId, t.packageName] })],
);

/** Extra minutes for one local date (the phone's time zone). packageName "*" is the total cap. */
export const timeBonuses = pgTable(
  "time_bonuses",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    packageName: text("package_name").notNull(),
    day: date("day", { mode: "string" }).notNull(),
    minutes: integer("minutes").notNull(),
    createdAt: createdAt(),
  },
  (t) => [index("time_bonuses_phone_day_idx").on(t.phoneId, t.day)],
);

export const CONTACT_GROUPS = ["family", "friends", "others"] as const;
export type ContactGroup = (typeof CONTACT_GROUPS)[number];

export const contacts = pgTable(
  "contacts",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    name: text("name").notNull(),
    /** E.164, e.g. +4512345678. */
    number: text("number").notNull(),
    sosParent: boolean("sos_parent").notNull().default(false),
    /** Family, Friends or Others (docs/modes.md). A parent is always Family. */
    contactGroup: text("contact_group", { enum: CONTACT_GROUPS }).notNull().default("others"),
    createdAt: createdAt(),
  },
  (t) => [uniqueIndex("contacts_phone_number_uq").on(t.phoneId, t.number)],
);

// A cleared name remembers a reviewed number without retaining the address book label.
export const contactSuggestions = pgTable(
  "contact_suggestions",
  {
    id: id(),
    groupId: uuid("group_id").notNull(),
    phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
    name: text("name"),
    number: text("number").notNull(),
  },
  (t) => [
    uniqueIndex("contact_suggestions_phone_number_uq").on(t.phoneId, t.number),
    index("contact_suggestions_phone_group_idx").on(t.phoneId, t.groupId),
  ],
);

export const DNS_CATEGORIES = ["social", "adult", "gambling", "games", "dating", "video"] as const;
export type DnsCategory = (typeof DNS_CATEGORIES)[number];

export const dnsSettings = pgTable("dns_settings", {
  phoneId: uuid("phone_id")
    .primaryKey()
    .references(() => phones.id, { onDelete: "cascade" }),
  /** Categories that are blocked. */
  blockedCategories: text("blocked_categories").array().notNull(),
  allowDomains: text("allow_domains").array().notNull().default(sql`'{}'::text[]`),
  blockDomains: text("block_domains").array().notNull().default(sql`'{}'::text[]`),
});

/** School time and bedtime windows, in the phone's local time. */
export const schedules = pgTable(
  "schedules",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    kind: text("kind", { enum: ["school", "bedtime"] }).notNull(),
    /** ISO weekdays, 1 = Monday ... 7 = Sunday. */
    days: smallint("days").array().notNull(),
    /** Minutes after local midnight. A window may cross midnight (end < start). */
    startMinute: integer("start_minute").notNull(),
    endMinute: integer("end_minute").notNull(),
    /** Apps that stay usable during the window, besides phone and messages. */
    allowedPackages: text("allowed_packages").array().notNull().default(sql`'{}'::text[]`),
    createdAt: createdAt(),
  },
  (t) => [index("schedules_phone_idx").on(t.phoneId)],
);

/**
 * What the parent set for the phone's own settings, and how the home screen looks
 * (docs/phone-settings.md). `settings` only holds settings that are not free.
 */
export const phoneSettings = pgTable("phone_settings", {
  phoneId: uuid("phone_id")
    .primaryKey()
    .references(() => phones.id, { onDelete: "cascade" }),
  settings: jsonb("settings").$type<StoredSettings>().notNull().default({}),
  /** The home screen choices. May be empty: the defaults are filled in when read. */
  home: jsonb("home").$type<Partial<Home>>().notNull().default({}),
});

/** Only the latest known position per phone (decision D7). No history. */
export const locations = pgTable("locations", {
  phoneId: uuid("phone_id")
    .primaryKey()
    .references(() => phones.id, { onDelete: "cascade" }),
  lat: doublePrecision("lat").notNull(),
  lon: doublePrecision("lon").notNull(),
  accuracyM: doublePrecision("accuracy_m"),
  recordedAt: timestamp("recorded_at", { withTimezone: true }).notNull(),
  receivedAt: timestamp("received_at", { withTimezone: true }).notNull().defaultNow(),
});

/**
 * "Ring the phone" and "Are you okay?". Only the latest request of each kind per phone is kept:
 * a new one replaces the old, and the sweeper deletes finished ones after a day.
 */
export const safetyRequests = pgTable(
  "safety_requests",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    kind: text("kind", { enum: ["ring", "checkin"] }).notNull(),
    createdBy: uuid("created_by").references(() => users.id, { onDelete: "set null" }),
    /** Ring: when the sound stops at the latest. Check-in: the reply deadline. */
    endsAt: timestamp("ends_at", { withTimezone: true }).notNull(),
    /** Ring: stop when the child taps "I'm here". False keeps it ringing until `endsAt`. */
    stopOnAnswer: boolean("stop_on_answer").notNull().default(true),
    /** Check-in: an approved contact the child can call back from the screen. */
    callNumber: text("call_number"),
    /** The phone showed the request. */
    shownAt: timestamp("shown_at", { withTimezone: true }),
    answeredAt: timestamp("answered_at", { withTimezone: true }),
    answer: text("answer", { enum: ["here", "ok", "call"] }),
    /** The parent stopped or cancelled it. */
    stoppedAt: timestamp("stopped_at", { withTimezone: true }),
    /** Check-in: hold the fix privately while an answer can still arrive. */
    pendingLocation: jsonb("pending_location").$type<{
      lat: number; lon: number; accuracyM: number | null; recordedAt: string; receivedAt: string;
    }>(),
    /** Check-in: the position sent because nobody answered. */
    locatedAt: timestamp("located_at", { withTimezone: true }),
    /** Check-in: the parents were told nobody answered by the deadline. */
    noReplyNotifiedAt: timestamp("no_reply_notified_at", { withTimezone: true }),
    createdAt: createdAt(),
  },
  (t) => [uniqueIndex("safety_requests_phone_kind_idx").on(t.phoneId, t.kind)],
);

/** The key that guards loosening changes on a Self-profile phone (D12, D13). */
export const selfKeys = pgTable("self_keys", {
  phoneId: uuid("phone_id")
    .primaryKey()
    .references(() => phones.id, { onDelete: "cascade" }),
  keyType: text("key_type", { enum: ["delay", "trusted"] }).notNull().default("delay"),
  delayHours: integer("delay_hours").notNull().default(24),
  trustedUserId: uuid("trusted_user_id").references(() => users.id, { onDelete: "set null" }),
  /** Pending invite for a trusted person who has no account yet. */
  trustedEmail: text("trusted_email"),
  payUnlockEnabled: boolean("pay_unlock_enabled").notNull().default(false),
  /** Minor units (øre/cents). Default 500 kr. */
  payUnlockAmount: integer("pay_unlock_amount").notNull().default(50000),
  payUnlockCurrency: text("pay_unlock_currency").notNull().default("DKK"),
  payUnlockRecipient: text("pay_unlock_recipient").notNull().default("plainphone"),
  /** Limited emergency openings (docs/emergency-openings.md). Off for every existing Self phone. */
  emergencyEnabled: boolean("emergency_enabled").notNull().default(false),
  /** Openings per calendar month in the phone's time zone; each lasts 15 minutes for one app. */
  emergencyAllowance: integer("emergency_allowance").notNull().default(3),
});

/**
 * One emergency opening the Self phone used. The phone is the authority: it opens first and
 * reports later, so a row is never refused, only recorded. `id` is the phone's own UUID, so a
 * retried report is the same row. `month` is YYYY-MM in the phone's time zone when it opened.
 */
export const emergencyOpenings = pgTable(
  "emergency_openings",
  {
    id: uuid("id").primaryKey(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    packageName: text("package_name").notNull(),
    openedAt: timestamp("opened_at", { withTimezone: true }).notNull(),
    minutes: integer("minutes").notNull(),
    month: text("month").notNull(),
    createdAt: createdAt(),
  },
  (t) => [index("emergency_openings_phone_month_idx").on(t.phoneId, t.month)],
);

export type ChangeStatus = "pending" | "applied" | "cancelled" | "rejected" | "failed";

/** A loosening change on a Self-profile phone that waits for the key. */
export const pendingChanges = pgTable(
  "pending_changes",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    requestedBy: uuid("requested_by").references(() => users.id, { onDelete: "set null" }),
    op: jsonb("op").notNull(),
    keyType: text("key_type", { enum: ["delay", "trusted"] }).notNull(),
    status: text("status", { enum: ["pending", "applied", "cancelled", "rejected", "failed"] })
      .notNull()
      .default("pending"),
    /** For the delay key: when the change takes effect. Null for the trusted-person key. */
    effectiveAt: timestamp("effective_at", { withTimezone: true }),
    approvalChallengeHash: text("approval_challenge_hash"),
    approvalFingerprintKey: uuid("approval_fingerprint_key").defaultRandom().notNull(),
    awaitingQrHelper: boolean("awaiting_qr_helper").notNull().default(false),
    decidedBy: uuid("decided_by").references(() => users.id, { onDelete: "set null" }),
    decidedAt: timestamp("decided_at", { withTimezone: true }),
    createdAt: createdAt(),
  },
  (t) => [
    index("pending_changes_phone_status_idx").on(t.phoneId, t.status),
    index("pending_changes_due_idx").on(t.status, t.keyType, t.effectiveAt),
  ],
);

/**
 * Pay-to-unlock attempts (D13). Data model only: no payment provider is wired up yet,
 * and the API refuses to create rows unless payments are enabled.
 */
export const unlockPayments = pgTable("unlock_payments", {
  id: id(),
  pendingChangeId: uuid("pending_change_id")
    .notNull()
    .references(() => pendingChanges.id, { onDelete: "cascade" }),
  amount: integer("amount").notNull(),
  currency: text("currency").notNull(),
  recipient: text("recipient").notNull(),
  provider: text("provider").notNull(),
  providerRef: text("provider_ref"),
  status: text("status", { enum: ["created", "succeeded", "failed", "refunded"] }).notNull(),
  createdAt: createdAt(),
});

/**
 * ClientIDs the DNS service must forget. A row is written in the same transaction that
 * deletes a phone, so the sweeper can retry the delete until the DNS service confirms it
 * (204 or 404). Holds no personal data: only the random ClientID.
 */
export const dnsDeletions = pgTable("dns_deletions", {
  clientId: text("client_id").primaryKey(),
  attempts: integer("attempts").notNull().default(0),
  lastAttemptAt: timestamp("last_attempt_at", { withTimezone: true }),
  createdAt: createdAt(),
});

/**
 * Where to send notifications for a parent: one row per browser (Web Push) or, later,
 * per native app install (APNs/FCM device token). Push messages are end-to-end encrypted
 * for Web Push; the push service (Google, Apple, Mozilla) only sees the endpoint.
 */
export const pushSubscriptions = pgTable(
  "push_subscriptions",
  {
    id: id(),
    userId: uuid("user_id")
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    sessionId: uuid("session_id").references(() => sessions.id, { onDelete: "cascade" }),
    installationHash: text("installation_hash").unique(),
    state: text("state", { enum: ["active", "gone", "revoked"] }).notNull().default("active"),
    platform: text("platform", { enum: ["web", "apns", "fcm"] }).notNull(),
    /** Web Push: the push service URL. APNs/FCM: the device token. */
    endpoint: text("endpoint").notNull().unique(),
    /** Web Push only: the browser's public key and auth secret (base64url). */
    p256dh: text("p256dh"),
    auth: text("auth"),
    /** A short label the app shows, such as "Chrome on Android". Not used for anything else. */
    label: text("label"),
    lastSuccessAt: timestamp("last_success_at", { withTimezone: true }),
    failures: integer("failures").notNull().default(0),
    createdAt: createdAt(),
  },
  (t) => [
    index("push_subscriptions_user_idx").on(t.userId),
    index("push_subscriptions_session_idx").on(t.sessionId),
  ],
);

// A deleted phone must no longer be needed to deliver its final notice.
export const setupUndoNotices = pgTable("setup_undo_notices", {
  id: id(),
  householdId: uuid("household_id").notNull().references(() => households.id, { onDelete: "cascade" }),
  phoneId: uuid("phone_id").notNull(),
  phoneName: text("phone_name").notNull(),
  reportedLate: boolean("reported_late").notNull().default(false),
  userId: uuid("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  subscriptionId: uuid("subscription_id").references(() => pushSubscriptions.id, { onDelete: "cascade" }),
  nextAttemptAt: timestamp("next_attempt_at", { withTimezone: true }).notNull(),
  /** Failed deliveries so far: they back off exponentially, and the notice is dropped after a day. */
  attempts: integer("attempts").notNull().default(0),
  createdAt: timestamp("created_at", { withTimezone: true }).notNull().defaultNow(),
}, (t) => [index("setup_undo_notices_due_idx").on(t.nextAttemptAt)]);

/** Phones a parent does not want notifications about. Absent means on. */
export const notificationMutes = pgTable(
  "notification_mutes",
  {
    userId: uuid("user_id")
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    createdAt: createdAt(),
  },
  (t) => [primaryKey({ columns: [t.userId, t.phoneId] })],
);

/** Something the person with the phone asks for: an app from its list, or a contact. */
export const phoneRequests = pgTable(
  "phone_requests",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    kind: text("kind", { enum: ["app", "contact"] }).notNull(),
    packageName: text("package_name"),
    contactName: text("contact_name"),
    /** E.164. */
    contactNumber: text("contact_number"),
    status: text("status", { enum: ["pending", "approved", "rejected"] }).notNull().default("pending"),
    /** On a Self phone an approval becomes a change that waits for the key. */
    changeId: uuid("change_id").references(() => pendingChanges.id, { onDelete: "set null" }),
    decidedBy: uuid("decided_by").references(() => users.id, { onDelete: "set null" }),
    /** Where the answer came from. Null on old rows and while open: treated as a parent's answer. */
    decidedVia: text("decided_via", { enum: ["parent", "phone"] }),
    decidedAt: timestamp("decided_at", { withTimezone: true }),
    createdAt: createdAt(),
  },
  (t) => [index("phone_requests_phone_status_idx").on(t.phoneId, t.status)],
);

/**
 * The person with the phone asks for more time on a used-up app or on the daily cap
 * (docs/more-time.md). The first answer wins; an unanswered request expires at the phone's
 * local midnight. An approval is a time bonus for [day] only.
 */
export const moreTimeRequests = pgTable(
  "more_time_requests",
  {
    id: id(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    /** An Android package name, or "*" for the daily cap. */
    packageName: text("package_name").notNull(),
    /** What the child wrote, up to 140 characters. */
    reason: text("reason"),
    /** The phone's local date when it was asked. */
    day: date("day", { mode: "string" }).notNull(),
    status: text("status", { enum: ["pending", "approved", "declined", "expired"] }).notNull().default("pending"),
    /** The parent's choice: 15 minutes, 1 hour, the rest of the day, or no. */
    answer: text("answer", { enum: ["15", "60", "day", "no"] }),
    grantedMinutes: integer("granted_minutes"),
    decidedBy: uuid("decided_by").references(() => users.id, { onDelete: "set null" }),
    /** Where the answer came from. Null on old rows and while open: treated as a parent's answer. */
    decidedVia: text("decided_via", { enum: ["parent", "phone"] }),
    decidedAt: timestamp("decided_at", { withTimezone: true }),
    /** The parent who answered from a notification and is waiting to hear that the phone applied it. Null otherwise. */
    receiptUserId: uuid("receipt_user_id").references(() => users.id, { onDelete: "set null" }),
    /** When that follow-up was sent, so it goes out once. */
    receiptSentAt: timestamp("receipt_sent_at", { withTimezone: true }),
    createdAt: createdAt(),
  },
  (t) => [
    index("more_time_requests_phone_idx").on(t.phoneId, t.createdAt),
    uniqueIndex("more_time_requests_one_open_idx").on(t.phoneId, t.packageName).where(sql`${t.status} = 'pending'`),
  ],
);

/**
 * One-time enrollment token in a provisioning QR code made in the dashboard. The phone sends it
 * after setup and is paired with [phoneId] without a code. Only the SHA-256 of the token is stored.
 */
export const enrollments = pgTable(
  "enrollments",
  {
    id: id(),
    tokenHash: text("token_hash").notNull().unique(),
    phoneId: uuid("phone_id")
      .notNull()
      .references(() => phones.id, { onDelete: "cascade" }),
    createdBy: uuid("created_by").references(() => users.id, { onDelete: "set null" }),
    expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
    provisioning: jsonb("provisioning").$type<ProvisioningInfo>(),
    invalidatedAt: timestamp("invalidated_at", { withTimezone: true }),
    usedAt: timestamp("used_at", { withTimezone: true }),
    /** SHA-256 of the phone's install id, so a lost answer can be retried by the same phone. */
    installIdHash: text("install_id_hash"),
    createdAt: createdAt(),
  },
  (t) => [index("enrollments_phone_idx").on(t.phoneId)],
);

/**
 * A parent's Google account for factory reset protection (#20), one per member and household.
 * Only the numeric account ID (Google People API) is stored, no email address.
 */
export const frpAccounts = pgTable(
  "frp_accounts",
  {
    householdId: uuid("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    userId: uuid("user_id")
      .notNull()
      .references(() => users.id, { onDelete: "cascade" }),
    googleAccountId: text("google_account_id").notNull(),
    createdAt: createdAt(),
  },
  (t) => [primaryKey({ columns: [t.householdId, t.userId] })],
);

/** Short-lived rule snapshots, deliberately without a source or recipient identifier. */
export const selfRuleTemplates = pgTable("self_rule_templates", {
  tokenHash: text("token_hash").primaryKey(),
  rules: jsonb("rules").notNull(),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
});

export const sosEvents = pgTable("sos_events", {
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  id: uuid("id").notNull(),
  kind: text("kind", { enum: ["urgent", "help"] }).notNull(),
  createdAt: createdAt(),
  lat: doublePrecision("lat"),
  lon: doublePrecision("lon"),
  battery: smallint("battery"),
  deliveredVia: text("delivered_via", { enum: ["push", "sms"] }),
  seenBy: uuid("seen_by").references(() => users.id, { onDelete: "set null" }),
  seenByName: text("seen_by_name"),
  seenAt: timestamp("seen_at", { withTimezone: true }),
  receivedAt: timestamp("received_at", { withTimezone: true }).notNull(),
  notificationClaimedAt: timestamp("notification_claimed_at", { withTimezone: true }),
  notificationLeaseUntil: timestamp("notification_lease_until", { withTimezone: true }),
  /** Set when delivery to every parent was still incomplete at the final timeout. */
  deliveryFailedAt: timestamp("delivery_failed_at", { withTimezone: true }),
  /** How the child sent it; null is the SOS screen (and phones before hidden SOS). */
  trigger: text("trigger", { enum: ["power", "clock", "code"] }),
  /** The quick message's text when it was a code word. */
  message: text("message"),
}, (t) => [
  primaryKey({ columns: [t.phoneId, t.id] }),
  index("sos_phone_created_idx").on(t.phoneId, t.createdAt),
  index("sos_created_idx").on(t.createdAt),
]);

/** What each parent has been sent for one SOS, so a retry only repeats what failed. */
export const sosDeliveries = pgTable("sos_deliveries", {
  phoneId: uuid("phone_id").notNull(),
  eventId: uuid("event_id").notNull(),
  userId: uuid("user_id").notNull().references(() => users.id, { onDelete: "cascade" }),
  pushedAt: timestamp("pushed_at", { withTimezone: true }),
  mailedAt: timestamp("mailed_at", { withTimezone: true }),
  /** Reached, or nothing could reach them (no push registration and no mail): no more retries. */
  doneAt: timestamp("done_at", { withTimezone: true }),
}, (t) => [
  primaryKey({ columns: [t.phoneId, t.eventId, t.userId] }),
  foreignKey({ columns: [t.phoneId, t.eventId], foreignColumns: [sosEvents.phoneId, sosEvents.id] }).onDelete("cascade"),
]);
/** Quick messages the child sends with one tap; `suggested` rows wait for a parent (docs/sos.md). */
export const quickMessages = pgTable("quick_messages", {
  id: id(),
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  text: text("text").notNull(),
  /** A code word: the child's phone shows an ordinary message, the parents get an urgent SOS. */
  meansSos: boolean("means_sos").notNull().default(false),
  status: text("status", { enum: ["active", "suggested"] }).notNull().default("active"),
  createdAt: createdAt(),
}, (t) => [index("quick_messages_phone_idx").on(t.phoneId, t.createdAt)]);

/** Ids of quick messages the phone sent online, kept a day so a retry does not notify twice. */
export const quickMessageSends = pgTable("quick_message_sends", {
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  id: uuid("id").notNull(),
  notified: integer("notified").notNull().default(0),
  createdAt: createdAt(),
}, (t) => [primaryKey({ columns: [t.phoneId, t.id] }), index("quick_message_sends_created_idx").on(t.createdAt)]);

/**
 * "Please call me": the child asks a parent to call back (docs/sos.md#asking-a-parent-to-call).
 * It carries no number. Open for 24 hours, then `expired`; a parent's tap on "called" or
 * "handled" sets `doneAt`. The phone's id makes a retry harmless.
 */
export const callbackRequests = pgTable("callback_requests", {
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  id: uuid("id").notNull(),
  /** When the child pressed the button (never later than `receivedAt`). */
  createdAt: timestamp("created_at", { withTimezone: true }).notNull(),
  receivedAt: timestamp("received_at", { withTimezone: true }).notNull(),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  /** When a parent device got the push; null while the request only waits in the dashboard. */
  pushedAt: timestamp("pushed_at", { withTimezone: true }),
  doneAt: timestamp("done_at", { withTimezone: true }),
  doneBy: uuid("done_by").references(() => users.id, { onDelete: "set null" }),
  /** `number`: the parent opened the dialer with the saved number; `other`: they called another way. */
  doneVia: text("done_via", { enum: ["number", "other"] }),
}, (t) => [primaryKey({ columns: [t.phoneId, t.id] }), index("callback_requests_expires_idx").on(t.expiresAt)]);

/**
 * The family inbox (docs/family-inbox.md): one short thread between a Child phone and its parents.
 * Bounded to the newest 50 per phone and 30 days. Code words never land here; they stay in the SOS flow.
 */
export const familyMessages = pgTable("family_messages", {
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  /** The phone's own id for what the child sent (a retry repeats it); the server's for a parent reply. */
  id: uuid("id").notNull(),
  sender: text("sender", { enum: ["child", "parent"] }).notNull(),
  kind: text("kind", { enum: ["quick", "checkin", "reply", "snapshot"] }).notNull(),
  text: text("text").notNull(),
  authorId: uuid("author_id").references(() => users.id, { onDelete: "set null" }),
  /** The name the child knows the parent by, as the parent typed it. */
  authorName: text("author_name"),
  /** When the child pressed send (never later than the server's clock), or when the parent replied. */
  sentAt: timestamp("sent_at", { withTimezone: true }).notNull(),
  createdAt: createdAt(),
  /** Child messages: how many parent devices got a push (0 = none, so the phone sent an SMS). */
  delivered: integer("delivered"),
  /** Parent replies: when the child's phone fetched it (the device receipt). */
  receivedAt: timestamp("received_at", { withTimezone: true }),
}, (t) => [
  primaryKey({ columns: [t.phoneId, t.id] }),
  index("family_messages_phone_sent_idx").on(t.phoneId, t.sentAt),
  index("family_messages_created_idx").on(t.createdAt),
]);

/**
 * Extended family contacts (docs/extended-family.md): a named person a parent invited with a
 * single-use link, whom the child approved and who accepted. No account and no caregiver rights:
 * the contact's session only reaches its own conversation with the child.
 */
export const extendedContacts = pgTable("extended_contacts", {
  id: id(),
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  /** The name the child knows the person by, as the parent typed it. */
  name: text("name").notNull(),
  /** Modes: the contact group the parent put the person in (docs/modes.md). Others until a parent moves them. */
  contactGroup: text("contact_group", { enum: ["family", "friends", "others"] }).notNull().default("others"),
  invitedBy: uuid("invited_by").references(() => users.id, { onDelete: "set null" }),
  /** The single-use invitation; cleared when the person accepts or declines. */
  inviteTokenHash: text("invite_token_hash").unique(),
  inviteExpiresAt: timestamp("invite_expires_at", { withTimezone: true }),
  childApprovedAt: timestamp("child_approved_at", { withTimezone: true }),
  childDeclinedAt: timestamp("child_declined_at", { withTimezone: true }),
  acceptedAt: timestamp("accepted_at", { withTimezone: true }),
  contactDeclinedAt: timestamp("contact_declined_at", { withTimezone: true }),
  /** The person's browser session; cleared on a new link, a block or a removal. */
  sessionTokenHash: text("session_token_hash").unique(),
  blockedAt: timestamp("blocked_at", { withTimezone: true }),
  /** Advances with every change the child's phone should fetch (a reply, a receipt). */
  rev: integer("rev").notNull().default(0),
  createdAt: createdAt(),
}, (t) => [index("extended_contacts_phone_idx").on(t.phoneId)]);

/** The conversation between a child and one extended contact. Bounded to 50 per contact and 30 days. */
export const extendedMessages = pgTable("extended_messages", {
  contactId: uuid("contact_id").notNull().references(() => extendedContacts.id, { onDelete: "cascade" }),
  /** The phone's own id for what the child sent (a retry repeats it); the server's for a reply. */
  id: uuid("id").notNull(),
  sender: text("sender", { enum: ["child", "contact"] }).notNull(),
  kind: text("kind", { enum: ["quick", "reply", "snapshot"] }).notNull(),
  text: text("text").notNull(),
  sentAt: timestamp("sent_at", { withTimezone: true }).notNull(),
  createdAt: createdAt(),
  /** When the other side's device fetched it (the device receipt). */
  receivedAt: timestamp("received_at", { withTimezone: true }),
}, (t) => [
  primaryKey({ columns: [t.contactId, t.id] }),
  index("extended_messages_created_idx").on(t.createdAt),
]);

/**
 * The newest location snapshot a child shared in a conversation: one per phone, replaced by the next
 * and deleted when it expires. `contactId` null means the parents (the family inbox).
 */
export const locationSnapshots = pgTable("location_snapshots", {
  phoneId: uuid("phone_id").primaryKey().references(() => phones.id, { onDelete: "cascade" }),
  messageId: uuid("message_id").notNull(),
  contactId: uuid("contact_id").references(() => extendedContacts.id, { onDelete: "cascade" }),
  lat: doublePrecision("lat").notNull(),
  lon: doublePrecision("lon").notNull(),
  accuracyM: doublePrecision("accuracy_m"),
  recordedAt: timestamp("recorded_at", { withTimezone: true }).notNull(),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  createdAt: createdAt(),
}, (t) => [index("location_snapshots_expires_idx").on(t.expiresAt)]);

/** Transfer signing identity. The private key stays on the server. */
export const moveIdentity = pgTable("move_identity", {
  id: integer("id").primaryKey(),
  privateKey: text("private_key").notNull(),
});

export const moveImports = pgTable("move_imports", {
  id: id(),
  householdId: uuid("household_id").notNull().references(() => households.id, { onDelete: "cascade" }),
  sourceUrl: text("source_url").notNull(),
  sourceKey: text("source_key").notNull(),
  privateKey: text("private_key"),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  importedAt: timestamp("imported_at", { withTimezone: true }),
});

export const phoneMoves = pgTable("phone_moves", {
  id: id(),
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  direction: text("direction", { enum: ["incoming", "outgoing"] }).notNull(),
  transferId: uuid("transfer_id").notNull(),
  serverUrl: text("server_url").notNull(),
  token: text("token"),
  tokenHash: text("token_hash").unique(),
  policyHash: text("policy_hash").notNull(),
  expiresAt: timestamp("expires_at", { withTimezone: true }).notNull(),
  active: boolean("active").notNull().default(false),
}, (t) => [index("phone_moves_phone_idx").on(t.phoneId)]);

/** Daily use per app as the phone reported it, kept only for the weekly summary (package "*" is the day's total). */
export const phoneUsageDays = pgTable("phone_usage_days", {
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  day: date("day", { mode: "string" }).notNull(),
  packageName: text("package_name").notNull(),
  minutes: integer("minutes").notNull(),
}, (t) => [primaryKey({ columns: [t.phoneId, t.day, t.packageName] })]);

/** Protection, offline, check-in and rule-change news, recorded when it happens, for the weekly summary. */
export const summaryEvents = pgTable("summary_events", {
  id: id(),
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  kind: text("kind", { enum: ["protection", "offline", "checkin", "change"] }).notNull(),
  /** For a change: its category ("time", "apps", "contacts", "web", "schedules", "other"). */
  detail: text("detail"),
  at: timestamp("at", { withTimezone: true }).notNull(),
}, (t) => [
  index("summary_events_phone_at_idx").on(t.phoneId, t.at),
  // The per-minute cleanup deletes by `at` alone.
  index("summary_events_at_idx").on(t.at),
]);

/** One built summary per household and week. `data` holds numbers and app names only. */
export const householdSummaries = pgTable("household_summaries", {
  id: id(),
  householdId: uuid("household_id").notNull().references(() => households.id, { onDelete: "cascade" }),
  /** Local date of the day the summary was due, in the household's time zone. */
  weekEnd: date("week_end", { mode: "string" }).notNull(),
  periodStart: timestamp("period_start", { withTimezone: true }).notNull(),
  periodEnd: timestamp("period_end", { withTimezone: true }).notNull(),
  data: jsonb("data").$type<unknown>().notNull(),
  /** Claimed before sending, so a summary is delivered at most once, also across restarts. */
  deliveredAt: timestamp("delivered_at", { withTimezone: true }),
  createdAt: createdAt(),
}, (t) => [uniqueIndex("household_summaries_week_idx").on(t.householdId, t.weekEnd)]);

export const MODE_PRESETS = ["school", "homework", "free", "night", "custom"] as const;
export type ModePreset = (typeof MODE_PRESETS)[number];

/** A named pack of apps and contact groups (docs/modes.md). One per phone is the default. */
export const modes = pgTable("modes", {
  id: id(),
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  preset: text("preset", { enum: MODE_PRESETS }).notNull(),
  /** Null shows the preset's translated name. */
  name: text("name"),
  allApps: boolean("all_apps").notNull().default(true),
  allowedPackages: text("allowed_packages").array().notNull().default(sql`'{}'::text[]`),
  contactGroups: text("contact_groups", { enum: CONTACT_GROUPS }).array().notNull()
    .default(sql`'{family,friends,others}'::text[]`),
  quiet: boolean("quiet").notNull().default(false),
  isDefault: boolean("is_default").notNull().default(false),
  createdAt: createdAt(),
}, (t) => [index("modes_phone_idx").on(t.phoneId)]);

/** The weekly schedule of modes, in the phone's local time, shaped like `schedules`. */
export const modeSlots = pgTable("mode_slots", {
  id: id(),
  phoneId: uuid("phone_id").notNull().references(() => phones.id, { onDelete: "cascade" }),
  modeId: uuid("mode_id").notNull().references(() => modes.id, { onDelete: "cascade" }),
  /** ISO weekdays, 1 = Monday ... 7 = Sunday. */
  days: smallint("days").array().notNull(),
  startMinute: integer("start_minute").notNull(),
  endMinute: integer("end_minute").notNull(),
  createdAt: createdAt(),
}, (t) => [index("mode_slots_phone_idx").on(t.phoneId)]);

/**
 * Paid subscriptions of a household (docs/billing.md). Only the provider's own ids are stored,
 * never card data. `subscriptionRef` is Stripe's subscription id or Play's purchase token.
 */
export const billingSubscriptions = pgTable(
  "billing_subscriptions",
  {
    id: id(),
    householdId: uuid("household_id")
      .notNull()
      .references(() => households.id, { onDelete: "cascade" }),
    provider: text("provider", { enum: ["stripe", "play", "revenuecat"] }).notNull(),
    subscriptionRef: text("subscription_ref").notNull(),
    customerRef: text("customer_ref"),
    productRef: text("product_ref"),
    status: text("status", { enum: ["active", "grace", "canceled", "on_hold", "paused", "expired", "pending"] }).notNull(),
    currentPeriodEnd: timestamp("current_period_end", { withTimezone: true }),
    /** The provider's time for the newest state seen, so an older event never overwrites a newer one. */
    stateAt: timestamp("state_at", { withTimezone: true }).notNull(),
    createdAt: createdAt(),
  },
  (t) => [
    uniqueIndex("billing_subscriptions_ref_idx").on(t.provider, t.subscriptionRef),
    index("billing_subscriptions_household_idx").on(t.householdId),
  ],
);

/** Provider events already handled (Stripe event id, Pub/Sub message id): webhooks are retried. */
export const billingEvents = pgTable(
  "billing_events",
  {
    provider: text("provider", { enum: ["stripe", "play", "revenuecat"] }).notNull(),
    eventId: text("event_id").notNull(),
    type: text("type").notNull(),
    receivedAt: timestamp("received_at", { withTimezone: true }).notNull(),
  },
  (t) => [primaryKey({ columns: [t.provider, t.eventId] })],
);

/**
 * created: checkout started, not paid. scheduled: paid, the change applies at `unlockAt`.
 * delivered: the change applied. refund_due: paid but withdrawn or undeliverable, refund pending.
 * refunded: money returned. expired: never paid.
 */
export const EARLY_UNLOCK_STATUSES = ["created", "scheduled", "delivered", "refund_due", "refunded", "expired"] as const;

/**
 * A paid early unlock on a Myself phone (docs/billing.md, #103): the user's own wait-time key
 * ends about ten minutes after payment. Kept after the change is gone, as the purchase record.
 */
export const earlyUnlocks = pgTable(
  "early_unlocks",
  {
    id: id(),
    phoneId: uuid("phone_id").references(() => phones.id, { onDelete: "set null" }),
    householdId: uuid("household_id").references(() => households.id, { onDelete: "set null" }),
    pendingChangeId: uuid("pending_change_id").references(() => pendingChanges.id, { onDelete: "set null" }),
    buyerId: uuid("buyer_id").references(() => users.id, { onDelete: "set null" }),
    channel: text("channel", { enum: ["stripe", "play"] }).notNull(),
    amount: integer("amount").notNull(),
    currency: text("currency").notNull(),
    status: text("status", { enum: EARLY_UNLOCK_STATUSES }).notNull().default("created"),
    /** Stripe checkout session id, or Play order id. */
    providerRef: text("provider_ref"),
    /** Stripe payment intent, or Play purchase token: what a refund needs. */
    paymentRef: text("payment_ref"),
    /** The express, unticked consent to start before the withdrawal period ends. */
    consentAt: timestamp("consent_at", { withTimezone: true }).notNull(),
    /** When the change would have applied without paying; restored on withdrawal. */
    originalEffectiveAt: timestamp("original_effective_at", { withTimezone: true }),
    paidAt: timestamp("paid_at", { withTimezone: true }),
    unlockAt: timestamp("unlock_at", { withTimezone: true }),
    deliveredAt: timestamp("delivered_at", { withTimezone: true }),
    withdrawnAt: timestamp("withdrawn_at", { withTimezone: true }),
    refundedAt: timestamp("refunded_at", { withTimezone: true }),
    /** Why it was refunded: withdrawn, undeliverable, duplicate or provider. */
    refundReason: text("refund_reason"),
    createdAt: createdAt(),
  },
  (t) => [
    index("early_unlocks_phone_idx").on(t.phoneId, t.createdAt),
    index("early_unlocks_status_idx").on(t.status),
    uniqueIndex("early_unlocks_provider_ref_idx").on(t.channel, t.providerRef),
  ],
);

/** Who picked an iPhone's apps (docs/ios/architecture.md, "App selections"). */
export const IOS_SELECTION_SOURCES = ["parent", "phone"] as const;

/**
 * An iPhone's app selection: Apple's encoded FamilyActivitySelection, opaque to the server.
 * One per phone. Only the iPhone can read the tokens in it.
 */
export const iosSelections = pgTable("ios_selections", {
  phoneId: uuid("phone_id").primaryKey().references(() => phones.id, { onDelete: "cascade" }),
  /** Base64 of the encoded selection, as the app sent it. */
  selection: text("selection").notNull(),
  source: text("source", { enum: IOS_SELECTION_SOURCES }).notNull(),
  /** The parent who sent it; null when it was picked on the phone. */
  updatedBy: uuid("updated_by").references(() => users.id, { onDelete: "set null" }),
  updatedAt: timestamp("updated_at", { withTimezone: true }).notNull(),
});

/** What a latency sample measures (docs/latency.md). */
export const LATENCY_PATHS = ["phone-server", "server-parent", "server-child"] as const;

/**
 * One delivery timing, for p50/p95 per path (docs/latency.md). Durations and provider names only: no
 * content, no user. `phoneId` and `anchorAt` exist only while a wake-up waits for the phone, and the
 * receipt id only until the parent's device answers or a day passes. Kept 8 days.
 */
export const latencySamples = pgTable("latency_samples", {
  id: id(),
  path: text("path", { enum: LATENCY_PATHS }).notNull(),
  /** web, fcm, apns, unifiedpush or poll; null for the phone's upload. */
  provider: text("provider"),
  /** The push class (alarm, prompt, normal), the wake reason, or sos/quick for an upload. */
  kind: text("kind").notNull(),
  /** Rounded down to the hour: enough for a 7-day window, too coarse to match an event. */
  hour: timestamp("hour", { withTimezone: true }).notNull(),
  /** The leg itself: press to server, server to push service, or wake-up to the phone's next fetch. */
  ms: integer("ms"),
  /** Parent pushes: push service accepted it until the device confirmed it arrived, or was opened. */
  deliveredMs: integer("delivered_ms"),
  openedMs: integer("opened_ms"),
  receipt: text("receipt"),
  anchorAt: timestamp("anchor_at", { withTimezone: true }),
  phoneId: uuid("phone_id").references(() => phones.id, { onDelete: "cascade" }),
}, (t) => [
  uniqueIndex("latency_samples_receipt_uq").on(t.receipt),
  index("latency_samples_open_wake_idx").on(t.phoneId).where(sql`${t.ms} is null`),
  index("latency_samples_hour_idx").on(t.path, t.hour),
]);

// E2EE phase 0 prototype tables (docs/e2ee-prototype.md).
export * from "./e2ee-schema.js";
// Bot and spam protection (docs/operations.md, "Bot and spam protection").
export * from "./anti-abuse-schema.js";
