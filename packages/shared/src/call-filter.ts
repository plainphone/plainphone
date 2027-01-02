// SPDX-License-Identifier: Apache-2.0
import type { MessageKey } from "@plainphone/i18n/translate";

/** What the server says about a phone, or about a pairing code before the phone is added. */
type CallFilterPhone = { callsAndTextsFiltered?: boolean };

/** The phone has said that it filters neither calls nor texts (Play edition). Missing means the usual rules. */
export function callsUnfiltered(phone: CallFilterPhone): boolean {
  return phone.callsAndTextsFiltered === false;
}

/** How to switch on the phone's own blocking, one line per step. The note after them says it may not exist. */
export const BLOCK_UNKNOWN_STEPS = [
  "callFilter.block1", "callFilter.block2", "callFilter.block3", "callFilter.block4",
] as const satisfies readonly MessageKey[];
