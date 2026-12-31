// SPDX-License-Identifier: Apache-2.0
// Sentences the website may no longer use, because it counts visits with our own Umami:
// "no analytics", "no statistics" or "nothing from other sites", in all six languages.
// The patterns cannot tell the website from the apps. A true sentence such as "The parent app has
// no analytics" is also caught, so word it differently, e.g. "We do not measure how you use the app".
const PROMISES = [
  // English
  /\b(?:no|without|or|any) (?:\w+, )*(?:analytics|visit(?:or)? statistics|third-party requests)\b/i,
  /\b(?:not|never) (?:use|run) (?:any )?(?:analytics|statistics)\b/i,
  /\bloads? (?:nothing|no scripts)\b/i,
  // Danish
  /\b(?:ingen|uden|eller) (?:\S+, )*(?:statistik|besøgsstatistik|besøgsmåling|analyse\w*)(?![\wæøå])/i,
  /\bikke (?:nogen )?(?:statistik|besøgsstatistik|besøgsmåling)(?![\wæøå])/i,
  /\b(?:ingen|eller) forespørgsler til tredjeparter/i,
  /\bmåler ingen besøg/i,
  /\bhenter ikke noget fra andre/i,
  // Norwegian Bokmål
  /\b(?:ingen|uten|eller) (?:\S+, )*(?:statistikk|besøksstatistikk|besøksmåling|besøksanalyse\w*|analyser?)(?![\wæøå])/i,
  /\bikke (?:noen )?(?:statistikk|besøksstatistikk|besøksmåling)(?![\wæøå])/i,
  /\b(?:ingen|eller) forespørsler til tredjeparter/i,
  /\blaster (?:ingenting|ingen skript)/i,
  // Swedish
  /\b(?:ingen|inga|utan|eller) (?:\S+, )*(?:statistik|besöksstatistik|besöksmätning|besöksanalys\w*|analys\w*)(?![\wåäö])/i,
  /\binte (?:någon )?(?:statistik|besöksstatistik|besöksmätning)(?![\wåäö])/i,
  /\b(?:inga|eller) anrop till tredje part/i,
  /\bladdar (?:ingenting|inga skript)/i,
  // German
  /\b(?:keine?|ohne|noch) (?:\S+, )*(?:Statistik\w*|Besuchsstatistik\w*|Besuchsanalyse\w*|Analyse\w*|Anfragen an Drittanbieter)(?![\wäöüß])/i,
  /\blädt (?:nichts|keine Skripte)/i,
  // French
  /\b(?:pas de|sans|ni|pas d['’]) (?:\S+, )*(?:d['’])?(?:analytique|statistiques?(?: de visite)?)/i,
  /analytique/i,
  /\bne charge (?:rien|aucun script)/i,
];

/** The forbidden promises found in a text or an HTML page. */
export function brokenPromises(text) {
  return PROMISES.flatMap((re) => text.match(re)?.[0] ?? []);
}
