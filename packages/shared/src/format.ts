// SPDX-License-Identifier: Apache-2.0
//
// Formatting helpers. Everything locale-dependent goes through Intl.

import type { Locale } from "./models";

export const intlLocale = (l: Locale) => (l === "en" ? "en-GB" : l);

export function minutesToHHMM(minute: number): string {
  const m = ((minute % 1440) + 1440) % 1440;
  return `${String(Math.floor(m / 60)).padStart(2, "0")}:${String(m % 60).padStart(2, "0")}`;
}

/** "08:30" (from <input type="time">) to minutes after midnight. */
export function hhmmToMinutes(value: string): number | null {
  const m = /^(\d{1,2}):(\d{2})$/.exec(value.trim());
  if (!m) return null;
  const h = Number(m[1]);
  const min = Number(m[2]);
  if (h > 23 || min > 59) return null;
  return h * 60 + min;
}

/** A clock time in the user's format: 08:30 in English, 08.30 in Danish. */
export function formatClock(minute: number, locale: Locale): string {
  const d = new Date(Date.UTC(2024, 0, 1, Math.floor(minute / 60), minute % 60));
  return new Intl.DateTimeFormat(intlLocale(locale), {
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
    timeZone: "UTC",
  }).format(d);
}

/** A window crosses midnight when it ends at or before it starts. */
export function crossesMidnight(startMinute: number, endMinute: number): boolean {
  return endMinute <= startMinute;
}

export function formatDateTime(iso: string, locale: Locale): string {
  return new Intl.DateTimeFormat(intlLocale(locale), {
    weekday: "short",
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).format(new Date(iso));
}

/** A time of day in the user's format: 14:05 in English, 14.05 in Danish. */
export function formatTimeOfDay(iso: string, locale: Locale): string {
  return new Intl.DateTimeFormat(intlLocale(locale), { hour: "2-digit", minute: "2-digit", hourCycle: "h23" }).format(new Date(iso));
}

/** Android key attestation reports the OS security update as YYYYMM. */
export function formatPatchMonth(level: number | null | undefined, locale: Locale): string | null {
  if (!level || !Number.isInteger(level)) return null;
  const year = Math.floor(level / 100);
  const month = level % 100;
  if (year < 2000 || year > 9999 || month < 1 || month > 12) return null;
  return new Intl.DateTimeFormat(intlLocale(locale), { month: "long", year: "numeric", timeZone: "UTC" })
    .format(new Date(Date.UTC(year, month - 1)));
}

/** ISO weekday (1 = Monday ... 7 = Sunday) to a localised name. */
export function weekdayName(isoDay: number, locale: Locale, width: "short" | "long" = "short"): string {
  // 1 January 2024 was a Monday.
  const d = new Date(Date.UTC(2024, 0, isoDay, 12));
  return new Intl.DateTimeFormat(intlLocale(locale), { weekday: width, timeZone: "UTC" }).format(d);
}

export interface DurationWords {
  hm: string; // "{h} h {m} min"
  h: string; // "{h} h"
  m: string; // "{m} min"
  lessThanMinute: string;
}

/**
 * A countdown such as "23 h" or "1 h 5 min". Minutes round up, so it never says 0 too early.
 * From 10 hours on, whole hours are enough (the longest delay is 72 hours).
 */
export function formatDuration(ms: number, w: DurationWords): string {
  const totalMin = Math.ceil(Math.max(0, ms) / 60_000);
  if (totalMin < 1) return w.lessThanMinute;
  const fill = (s: string, h: number, m: number) => s.replace("{h}", String(h)).replace("{m}", String(m));
  if (totalMin >= 600) return fill(w.h, Math.round(totalMin / 60), 0);
  const h = Math.floor(totalMin / 60);
  const m = totalMin % 60;
  if (h > 0 && m > 0) return fill(w.hm, h, m);
  if (h > 0) return fill(w.h, h, 0);
  return fill(w.m, 0, m);
}

// Hermes (the native builds) has no Intl.RelativeTimeFormat or Intl.ListFormat. Where they are
// missing, these tables give the same text as ICU for the units and values formatRelative uses.
type RelUnit = "minute" | "hour" | "day";
interface RelWords {
  now: string;
  past: (n: string, unit: string) => string;
  future: (n: string, unit: string) => string;
  units: Record<RelUnit, [one: string, other: string]>;
  days: Record<number, string>;
}

const relWords: Record<Locale, RelWords> = {
  en: {
    now: "now",
    past: (n, u) => `${n} ${u} ago`,
    future: (n, u) => `in ${n} ${u}`,
    units: { minute: ["minute", "minutes"], hour: ["hour", "hours"], day: ["day", "days"] },
    days: { [-1]: "yesterday", 1: "tomorrow" },
  },
  da: {
    now: "nu",
    past: (n, u) => `for ${n} ${u} siden`,
    future: (n, u) => `om ${n} ${u}`,
    units: { minute: ["minut", "minutter"], hour: ["time", "timer"], day: ["dag", "dage"] },
    days: { [-2]: "i forgårs", [-1]: "i går", 1: "i morgen", 2: "i overmorgen" },
  },
  sv: {
    now: "nu",
    past: (n, u) => `för ${n} ${u} sedan`,
    future: (n, u) => `om ${n} ${u}`,
    units: { minute: ["minut", "minuter"], hour: ["timme", "timmar"], day: ["dag", "dagar"] },
    days: { [-2]: "i förrgår", [-1]: "i går", 1: "i morgon", 2: "i övermorgon" },
  },
  nb: {
    now: "nå",
    past: (n, u) => `for ${n} ${u} siden`,
    future: (n, u) => `om ${n} ${u}`,
    units: { minute: ["minutt", "minutter"], hour: ["time", "timer"], day: ["døgn", "døgn"] },
    days: { [-2]: "i forgårs", [-1]: "i går", 1: "i morgen", 2: "i overmorgen" },
  },
  de: {
    now: "jetzt",
    past: (n, u) => `vor ${n} ${u}`,
    future: (n, u) => `in ${n} ${u}`,
    units: { minute: ["Minute", "Minuten"], hour: ["Stunde", "Stunden"], day: ["Tag", "Tagen"] },
    days: { [-2]: "vorgestern", [-1]: "gestern", 1: "morgen", 2: "übermorgen" },
  },
  fr: {
    now: "maintenant",
    past: (n, u) => `il y a ${n} ${u}`,
    future: (n, u) => `dans ${n} ${u}`,
    units: { minute: ["minute", "minutes"], hour: ["heure", "heures"], day: ["jour", "jours"] },
    days: { [-2]: "avant-hier", [-1]: "hier", 1: "demain", 2: "après-demain" },
  },
};

function formatRelativeUnit(value: number, unit: RelUnit | "second", locale: Locale): string {
  if (typeof Intl.RelativeTimeFormat === "function") {
    return new Intl.RelativeTimeFormat(intlLocale(locale), { numeric: "auto" }).format(value, unit);
  }
  const w = relWords[locale];
  if (unit === "second") return w.now;
  if (unit === "day" && w.days[value]) return w.days[value];
  const n = Math.abs(value);
  const word = w.units[unit][n === 1 ? 0 : 1];
  const num = new Intl.NumberFormat(intlLocale(locale)).format(n);
  return value < 0 ? w.past(num, word) : w.future(num, word);
}

/** "5 minutes ago", "yesterday" and so on. */
export function formatRelative(iso: string, now: number, locale: Locale): string {
  const diffSec = Math.round((new Date(iso).getTime() - now) / 1000);
  const abs = Math.abs(diffSec);
  if (abs < 60) return formatRelativeUnit(0, "second", locale);
  if (abs < 3600) return formatRelativeUnit(Math.round(diffSec / 60), "minute", locale);
  if (abs < 86_400) return formatRelativeUnit(Math.round(diffSec / 3600), "hour", locale);
  return formatRelativeUnit(Math.round(diffSec / 86_400), "day", locale);
}

/**
 * "250 m" or "1.3 km". Not NumberFormat's style "unit": Hermes on iOS converts the unit itself
 * (250 m became "0,25 km", 1.25 km became "0.777mi"). "m" and "km" read the same in every app language.
 */
export function formatMeters(m: number, locale: Locale): string {
  const km = m >= 1000;
  const n = new Intl.NumberFormat(intlLocale(locale), { maximumFractionDigits: km ? 1 : 0 }).format(km ? m / 1000 : m);
  // French unit formatting uses a narrow no-break space; other app languages use a normal space.
  const gap = locale === "fr" ? "\u202f" : " ";
  return `${n}${gap}${km ? "km" : "m"}`;
}

export function formatMoney(minor: number, currency: string, locale: Locale): string {
  return new Intl.NumberFormat(intlLocale(locale), { style: "currency", currency, maximumFractionDigits: 0 }).format(
    minor / 100,
  );
}

export function installWindowOverrunSeconds(policy: string): string | undefined {
  return /^install window overran: (\d+)s$/.exec(policy)?.[1];
}

const listAnd: Record<Locale, string> = { en: "and", da: "og", sv: "och", nb: "og", de: "und", fr: "et" };

/** "a, b and c". Falls back to the same text where Intl.ListFormat is missing (Hermes). */
export function formatList(items: string[], locale: Locale): string {
  if (typeof Intl.ListFormat === "function") {
    return new Intl.ListFormat(intlLocale(locale), { style: "long", type: "conjunction" }).format(items);
  }
  if (items.length < 2) return items.join("");
  return `${items.slice(0, -1).join(", ")} ${listAnd[locale]} ${items[items.length - 1]}`;
}

export function formatCoord(n: number, locale: Locale): string {
  return new Intl.NumberFormat(intlLocale(locale), { minimumFractionDigits: 5, maximumFractionDigits: 5 }).format(n);
}

/** OpenStreetMap link for a position. A plain link: no tiles, no third-party requests from the app. */
export function osmUrl(lat: number, lon: number): string {
  const la = lat.toFixed(5);
  const lo = lon.toFixed(5);
  return `https://www.openstreetmap.org/?mlat=${la}&mlon=${lo}#map=17/${la}/${lo}`;
}

/** The pairing code as the phone shows it, e.g. "k7mp 4qxr" becomes "K7MP-4QXR". */
export function normaliseCode(raw: string): string {
  const s = raw.toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 8);
  return s.length > 4 ? `${s.slice(0, 4)}-${s.slice(4)}` : s;
}

/** Minutes as "45 min", "2 h" or "1 h 30 min". */
export function formatMinutes(min: number, w: DurationWords): string {
  const fill = (s: string, h: number, m: number) => s.replace("{h}", String(h)).replace("{m}", String(m));
  const h = Math.floor(min / 60);
  const m = min % 60;
  if (h > 0 && m > 0) return fill(w.hm, h, m);
  if (h > 0) return fill(w.h, h, 0);
  return fill(w.m, 0, m);
}

/** The minutes a limit gives on an ISO weekday. */
export function limitOn(limit: { minutes: number; days: Partial<Record<string, number>> }, isoDay: number): number {
  return limit.days[String(isoDay)] ?? limit.minutes;
}

/** Today's ISO weekday and date (YYYY-MM-DD) in a time zone. */
export function todayIn(timezone: string, now: Date = new Date()): { isoDay: number; date: string } {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: timezone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    weekday: "short",
  }).formatToParts(now);
  const get = (t: string) => parts.find((p) => p.type === t)?.value ?? "";
  const days = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];
  return { isoDay: days.indexOf(get("weekday")) + 1, date: `${get("year")}-${get("month")}-${get("day")}` };
}

/** Android reports provider identifiers, never account names. */
export function formatAccountTypes(types: string[], locale: Locale): string {
  const labels = types.map((type) => {
    if (type === "com.google") return "Google";
    if (type === "com.oneplus" || type.startsWith("com.oneplus.")) return "OnePlus";
    if (type === "com.samsung.android.account" || type === "com.osp.app.signin") return "Samsung";
    if (type === "com.xiaomi") return "Xiaomi";
    if (locale === "da") return "Anden konto";
    if (locale === "fr") return "Autre compte";
    if (locale === "de") return "Anderes Konto";
    if (locale === "sv") return "Annat konto";
    if (locale === "nb") return "Annen konto";
    return "Other account";
  });
  return formatList([...new Set(labels)], locale);
}
