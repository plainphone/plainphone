// SPDX-License-Identifier: Apache-2.0
//
// Play edition: the parent's side of the child's answer to sharing the list of apps and the minutes
// (docs/play/play-edition.md). Kept in its own file so the main catalogues only spread it in.
// The quoted name is the phone's own ("sharing_title" in android/…/strings_safety.xml).
// Never use em dashes in copy.

export const appDataEn = {
  "appData.off": "The apps and screen time on this phone are not shared. Nobody has said yes to it on the phone, so Plainphone does not send them.",
  "appData.apps": "The list below can be out of date, and new apps do not show up. What you have already chosen still applies.",
  "appData.time": "You cannot see minutes used here or in the weekly summary. Your limits still count on the phone.",
  "appData.phone": "You cannot see new apps, or minutes used here or in the weekly summary. It does not change your rules.",
  "appData.how": "It can be changed in Plainphone on the phone, under “What can my parents see?”.",
} as const;

export const appDataDa: Record<keyof typeof appDataEn, string> = {
  "appData.off": "Apps og skærmtid på denne telefon deles ikke. Ingen har sagt ja til det på telefonen, så Plainphone sender dem ikke.",
  "appData.apps": "Listen nedenfor kan være forældet, og nye apps dukker ikke op. Det, du allerede har valgt, gælder stadig.",
  "appData.time": "Du kan ikke se brugte minutter her eller i den ugentlige oversigt. Dine grænser tæller stadig på telefonen.",
  "appData.phone": "Du kan ikke se nye apps og heller ikke brugte minutter her eller i den ugentlige oversigt. Det ændrer ikke dine regler.",
  "appData.how": "Det kan ændres i Plainphone på telefonen under “Hvad kan mine forældre se?”.",
};

export const appDataSv: Record<keyof typeof appDataEn, string> = {
  "appData.off": "Appar och skärmtid på den här telefonen delas inte. Ingen har sagt ja till det på telefonen, så Plainphone skickar dem inte.",
  "appData.apps": "Listan nedan kan vara inaktuell, och nya appar visas inte. Det du redan har valt gäller fortfarande.",
  "appData.time": "Du kan inte se använda minuter här eller i veckoöversikten. Dina gränser räknas fortfarande på telefonen.",
  "appData.phone": "Du kan inte se nya appar och inte heller använda minuter här eller i veckoöversikten. Det ändrar inte dina regler.",
  "appData.how": "Det kan ändras i Plainphone på telefonen under ”Vad kan mina föräldrar se?”.",
};

export const appDataNb: Record<keyof typeof appDataEn, string> = {
  "appData.off": "Apper og skjermtid på denne telefonen deles ikke. Ingen har sagt ja til det på telefonen, så Plainphone sender dem ikke.",
  "appData.apps": "Listen nedenfor kan være utdatert, og nye apper dukker ikke opp. Det du allerede har valgt, gjelder fortsatt.",
  "appData.time": "Du kan ikke se brukte minutter her eller i den ukentlige oversikten. Grensene dine teller fortsatt på telefonen.",
  "appData.phone": "Du kan ikke se nye apper og heller ikke brukte minutter her eller i den ukentlige oversikten. Det endrer ikke reglene dine.",
  "appData.how": "Det kan endres i Plainphone på telefonen under «Hva kan foreldrene mine se?».",
};

export const appDataDe: Record<keyof typeof appDataEn, string> = {
  "appData.off": "Apps und Bildschirmzeit dieses Telefons werden nicht geteilt. Auf dem Telefon hat niemand zugestimmt, deshalb sendet Plainphone sie nicht.",
  "appData.apps": "Die Liste unten kann veraltet sein, und neue Apps erscheinen nicht. Was Sie bereits gewählt haben, gilt weiterhin.",
  "appData.time": "Sie sehen genutzte Minuten weder hier noch in der wöchentlichen Übersicht. Ihre Limits zählen auf dem Telefon weiter.",
  "appData.phone": "Sie sehen keine neuen Apps und genutzte Minuten weder hier noch in der wöchentlichen Übersicht. An Ihren Regeln ändert das nichts.",
  "appData.how": "Das lässt sich in Plainphone auf dem Telefon unter „Was können meine Eltern sehen?“ ändern.",
};

export const appDataFr: Record<keyof typeof appDataEn, string> = {
  "appData.off": "Les applications et le temps d’écran de ce téléphone ne sont pas partagés. Personne n’a dit oui sur le téléphone, donc Plainphone ne les envoie pas.",
  "appData.apps": "La liste ci-dessous peut être périmée, et les nouvelles applications n’apparaissent pas. Ce que vous avez déjà choisi s’applique toujours.",
  "appData.time": "Vous ne pouvez pas voir les minutes utilisées ici ni dans le résumé hebdomadaire. Vos limites comptent toujours sur le téléphone.",
  "appData.phone": "Vous ne pouvez pas voir les nouvelles applications, ni les minutes utilisées ici ou dans le résumé hebdomadaire. Cela ne change pas vos règles.",
  "appData.how": "Cela se change dans Plainphone sur le téléphone, sous « Que peuvent voir mes parents ? ».",
};
