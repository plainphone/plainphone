// SPDX-License-Identifier: Apache-2.0
// Sentences the website may no longer use, because it counts visits with our own Umami:
// "no analytics", "no statistics" or "nothing from other sites", in all five languages.
const PROMISES = [
  // English
  /\b(?:no|without|or|any) (?:\w+, )*(?:analytics|visit statistics|third-party requests)\b/i,
  /\bloads? (?:nothing|no scripts)\b/i,
  // Danish
  /\b(?:ingen|uden|eller) (?:\S+, )*(?:statistik|besøgsstatistik|besøgsmåling|analyse\w*)(?![\wæøå])/i,
  /\bmåler ingen besøg/i,
  /\bhenter ikke noget fra andre/i,
  // Norwegian Bokmål
  /\b(?:ingen|uten|eller) (?:\S+, )*(?:statistikk|besøksstatistikk|besøksmåling|besøksanalyse\w*|analyser?)(?![\wæøå])/i,
  /\blaster (?:ingenting|ingen skript)/i,
  // Swedish
  /\b(?:ingen|inga|utan|eller) (?:\S+, )*(?:statistik|besöksstatistik|besöksanalys\w*|analys\w*)(?![\wåäö])/i,
  /\bladdar (?:ingenting|inga skript)/i,
  // German
  /\b(?:keine?|ohne|noch) (?:\S+, )*(?:Statistik\w*|Besuchsstatistik\w*|Besuchsanalyse\w*|Analyse\w*|Anfragen an Drittanbieter)(?![\wäöüß])/i,
  /\blädt (?:nichts|keine Skripte)/i,
];

/** The forbidden promises found in a text or an HTML page. */
export function brokenPromises(text) {
  return PROMISES.flatMap((re) => text.match(re)?.[0] ?? []);
}
