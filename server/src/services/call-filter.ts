// SPDX-License-Identifier: Apache-2.0
//
// Phones where Plainphone is not the phone and SMS app, so nobody filters calls and texts
// (docs/play/play-edition.md). Only the phone itself says so; a phone that says nothing is
// treated as before.

import type { DeviceStatus } from "../db/schema.js";

/** Only the Play edition is without the roles on purpose. On any other phone a missing role is a fault. */
export function reportsUnfiltered(status: Pick<Partial<DeviceStatus>, "distribution" | "callsAndTextsFiltered">): boolean {
  return status.distribution === "play" && status.callsAndTextsFiltered === false;
}

/** The phone says it when it asks for a pairing code, so the parent knows before adding it. */
export function pairsUnfiltered(deviceInfo: Record<string, string> | null): boolean {
  return deviceInfo?.callsAndTexts === "unfiltered";
}

/** `{ callsAndTextsFiltered: false }` or nothing: what the phone reported, or said at pairing before its first report. */
export function callFilterJson(phone: { deviceStatus: DeviceStatus | null; deviceInfo: Record<string, string> | null }) {
  const unfiltered = phone.deviceStatus ? reportsUnfiltered(phone.deviceStatus) : pairsUnfiltered(phone.deviceInfo);
  return unfiltered ? { callsAndTextsFiltered: false as const } : {};
}
