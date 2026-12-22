// SPDX-License-Identifier: Apache-2.0
import type { Config } from "../config.js";
import type { Db } from "../db/client.js";
import type { DnsProvider } from "../providers/dns.js";
import type { MailProvider } from "../providers/mail.js";
import type { ParentPushProvider } from "../providers/parent-push.js";
import type { PushProvider } from "../providers/push.js";
import type { RevenueCatApi } from "../providers/revenuecat.js";
import type { PlayApi } from "../providers/play-billing.js";
import type { StripeApi } from "../providers/stripe.js";
import type { RevocationList } from "./attestation.js";
import type { EventBus } from "./live-events.js";

export interface Ctx {
  db: Db;
  cfg: Config;
  mail: MailProvider;
  dns: DnsProvider;
  push: PushProvider;
  /** Notifications to parents (Web Push, FCM and APNs). */
  parentPush: ParentPushProvider;
  /** Live updates to open dashboards (docs/live-updates.md). createApp sets a local bus when none is given. */
  events?: EventBus;
  /** Optional integrations switched off at startup because their settings were invalid (reasons only). */
  degraded?: { push: string[]; other: string[] };
  now: () => Date;
  /** Payment providers (docs/billing.md); absent while billing is off or not configured. */
  billing?: { stripe?: StripeApi; play?: PlayApi };
  /** Deletes a deleted household's customer in RevenueCat (docs/account-deletion.md); absent without REVENUECAT_API_KEY. */
  revenuecat?: RevenueCatApi;
  /** Tests only: a fixed attestation challenge and revocation list. */
  attestation?: { challenge?: () => Buffer; revocations?: RevocationList };
}
