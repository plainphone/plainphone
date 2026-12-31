// SPDX-License-Identifier: Apache-2.0
// The privacy policy must describe what the Plainphone Parent app sends to OpenStreetMap's tile
// servers (parent-app/src/components/MapTiles.tsx, parent-app/src/lib/tiles.ts) in every language
// the site is published in, using the app's own button labels for the map switch. It must also
// describe the website's own visit statistics, and no text may promise that there are none.
import { test } from "node:test";
import assert from "node:assert/strict";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import en from "../content/en.mjs";
import da from "../content/da.mjs";
import de from "../content/de.mjs";
import fr from "../content/fr.mjs";
import nb from "../content/nb.mjs";
import sv from "../content/sv.mjs";
import { brokenPromises } from "./promises.mjs";

const root = fileURLToPath(new URL("../../", import.meta.url));
const LANGS = { en, da, de, nb, sv, fr };

/** The parent app's label for a key in one language, read from its i18n file. */
function appLabel(lang, key) {
  const src = readFileSync(`${root}parent-app/src/i18n/app-${lang}.ts`, "utf8");
  const m = src.match(new RegExp(`"${key.replace(".", "\\.")}":\\s*"([^"]+)"`));
  assert.ok(m, `${key} missing in parent-app/src/i18n/app-${lang}.ts`);
  return m[1];
}

/** The location section's paragraphs of a language's privacy policy. */
function locationText(lang, t) {
  const id = lang === "da" ? "placering" : "location";
  const section = t.privacy.sections.find((s) => s.id === id);
  assert.ok(section, `privacy policy has no "${id}" section`);
  return section.body.join("\n");
}

// The code fetches tiles from this host only; the policy must name it and the operator's policy.
const tileUrl = readFileSync(`${root}parent-app/src/lib/tiles.ts`, "utf8").match(/return `https:\/\/([a-z.]+)\//);
assert.ok(tileUrl, "no tile URL found in parent-app/src/lib/tiles.ts");
const tileHost = tileUrl[1];

for (const [lang, t] of Object.entries(LANGS)) {
  test(`${lang}: the privacy policy explains the parent app's OpenStreetMap tile requests`, () => {
    const text = locationText(lang, t);
    assert.ok(text.includes(tileHost), `does not name ${tileHost}`);
    assert.ok(text.includes("osmfoundation.org/wiki/Privacy_Policy"), "does not link the OSMF privacy policy");
    assert.ok(text.includes("Plainphone Parent"), "does not name the Plainphone Parent app");
    // The map is opt-in and the choice is remembered: name both buttons as the app shows them.
    for (const key of ["native.showMap", "native.hideMap"]) {
      const label = appLabel(lang, key);
      assert.ok(text.includes(label), `does not use the app's own label "${label}" for ${key}`);
    }
    // How much a tile reveals: about 170 m at the closest zoom (17) to about 5 km at the widest (12).
    assert.match(text, /\b170 m\b/, "does not give the smallest area a tile reveals");
    assert.match(text, /\b5 km\b/, "does not give the largest area a tile reveals");
  });
}

const STATS_SCRIPT = '<script defer src="https://stats.mahoje.dk/s.js" data-website-id="8246a582-eccc-41b6-aa28-a807f6309a68" data-domains="plainphone.org,www.plainphone.org"></script>';

// The website counts visits with our own Umami. The first three promises in each language were on
// the site before that. Any others are close variants.
const OLD_PROMISES = {
  en: [
    "No cookies, analytics, tracking or third-party requests on this website.",
    "This website uses no cookies or analytics.",
    "This website sets no cookies, runs no analytics and loads nothing from other sites.",
    "We do not use analytics.",
    "This site has no visitor statistics.",
  ],
  da: [
    "Dette websted har ingen cookies, besøgsmåling, sporing eller forespørgsler til tredjeparter.",
    "Hjemmesiden bruger ingen cookies og måler ingen besøg.",
    "Denne side sætter ingen cookies, bruger ingen statistik og henter ikke noget fra andre sider.",
    "Vi bruger ikke statistik.",
    "Siden har ingen sporing eller forespørgsler til tredjeparter.",
  ],
  de: [
    "Diese Website verwendet keine Cookies, keine Besuchsstatistik, kein Tracking und keine Anfragen an Drittanbieter.",
    "Diese Website verwendet weder Cookies noch Besuchsanalysen.",
    "Diese Website setzt keine Cookies, führt keine Analysen durch und lädt nichts von anderen Websites.",
  ],
  nb: [
    "Dette nettstedet bruker ingen informasjonskapsler, besøksmåling, sporing eller forespørsler til tredjeparter.",
    "Nettstedet bruker ingen informasjonskapsler eller besøksanalyse.",
    "Dette nettstedet setter ingen informasjonskapsler, kjører ingen analyser og laster ingenting fra andre nettsteder.",
    "Vi bruker ikke statistikk.",
    "Nettstedet har ingen sporing eller forespørsler til tredjeparter.",
  ],
  sv: [
    "Den här webbplatsen använder inga kakor, ingen besöksstatistik, ingen spårning och inga anrop till tredje part.",
    "Webbplatsen använder inga kakor eller besöksanalyser.",
    "Den här webbplatsen sätter inga cookies, kör inga analyser och laddar ingenting från andra webbplatser.",
    "Webbplatsen har ingen besöksmätning.",
    "Vi använder inte statistik.",
  ],
  fr: [
    "Pas de cookies, d’analytique, de suivi ni de requêtes tierces sur ce site.",
    "Ce site n’utilise ni cookies ni analytique.",
    "Ce site ne pose pas de cookies, n’exécute pas d’analytique et ne charge rien d’autres sites.",
    "Nous n’utilisons pas d’analytique.",
    "Ce site n’a pas de statistiques de visite.",
  ],
};

// Only the statistics are known not to store IP addresses, not every log on the server.
const NO_IP_IN_STATISTICS = {
  en: "The statistics do not store IP addresses.",
  da: "Statistikken gemmer ikke IP-adresser.",
  de: "Die Statistik speichert keine IP-Adressen.",
  nb: "Statistikken lagrer ikke IP-adresser.",
  sv: "Statistiken sparar inga IP-adresser.",
  fr: "La statistique ne stocke pas d’adresses IP.",
};

const VISIT_STATISTICS = { en: "Visit statistics", da: "Besøgsstatistik", de: "Besuchsstatistik", nb: "Besøksstatistikk", sv: "Besöksstatistik", fr: "Statistiques de visite" };

/** Every string in a content module. */
const strings = (value) => typeof value === "string" ? [value]
  : value && typeof value === "object" ? Object.values(value).flatMap(strings) : [];

for (const [lang, t] of Object.entries(LANGS)) {
  test(`${lang}: the check recognises the old promises of no visit statistics`, () => {
    for (const promise of OLD_PROMISES[lang]) assert.notDeepEqual(brokenPromises(promise), [], promise);
  });

  test(`${lang}: no text promises that there are no visit statistics`, () => {
    for (const text of strings(t)) assert.deepEqual(brokenPromises(text), [], text);
  });

  test(`${lang}: the privacy policy explains the visit statistics`, () => {
    const text = t.privacy.sections.find((s) => s.id === "cookies").body.join("\n");
    for (const fact of ["Umami", "stats.mahoje.dk", lang === "fr" ? "UE" : "EU", "IP"]) assert.ok(text.includes(fact), `does not mention ${fact}`);
    assert.ok(t.privacy.short.list[0].includes("Umami"), "the short version does not mention Umami");
    assert.ok(t.privacy.short.list[0].endsWith(NO_IP_IN_STATISTICS[lang]), "the short version must limit the IP address promise to the statistics");
  });

  test(`${lang}: the privacy policy says how long visit statistics are kept`, () => {
    const rows = t.privacy.sections.flatMap((s) => s.body).flatMap((b) => b.table?.rows ?? []);
    assert.equal(rows.filter(([what]) => what.startsWith(VISIT_STATISTICS[lang])).length, 1);
  });
}

// Reads dist/, so run `npm run build` first, as `npm run check` needs anyway.
test("every built page loads the visit statistics script once, in <head>", () => {
  const dist = `${root}site/dist/`;
  assert.ok(existsSync(dist), "no dist/: run npm run build first");
  const pages = readdirSync(dist, { recursive: true }).filter((f) => f.endsWith(".html"));
  assert.ok(pages.length > 50, `only ${pages.length} pages`);
  for (const page of pages) {
    const html = readFileSync(`${dist}${page}`, "utf8");
    assert.equal(html.split(STATS_SCRIPT).length, 2, `${page}: script missing or repeated`);
    assert.ok(html.indexOf(STATS_SCRIPT) < html.indexOf("</head>"), `${page}: script is not in <head>`);
  }
});
