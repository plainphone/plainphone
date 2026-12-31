// SPDX-License-Identifier: Apache-2.0
//
// Shown on the login page (dashboard and parent app) when the hosted service has taken today's
// new households (SIGNUP_DAILY_CAP, #241), or cannot send mail right now (MAIL_HOURLY_CAP,
// MAIL_DAILY_CAP or a busy mail server, #240). Kept in its own file so the main catalogues only
// spread it in. Never use em dashes in copy.

export const signupCapEn = {
  "signupCap.title": "Full for today",
  "signupCap.body": "The test service takes a limited number of new families each day, and today's places are taken. Try again tomorrow.",
  "signupCap.selfHost": "Running Plainphone on your own server has no such limit.",
  "mailUnavailable.error": "We can't send mail right now. Try again in a little while.",
} as const;

export const signupCapDa: Record<keyof typeof signupCapEn, string> = {
  "signupCap.title": "Fuldt for i dag",
  "signupCap.body": "Testtjenesten tager et begrænset antal nye familier om dagen, og dagens pladser er brugt. Prøv igen i morgen.",
  "signupCap.selfHost": "Kører du Plainphone på din egen server, er der ingen sådan grænse.",
  "mailUnavailable.error": "Vi kan ikke sende mails lige nu. Prøv igen om lidt.",
};

export const signupCapSv: Record<keyof typeof signupCapEn, string> = {
  "signupCap.title": "Fullt för i dag",
  "signupCap.body": "Testtjänsten tar emot ett begränsat antal nya familjer per dag, och dagens platser är tagna. Försök igen i morgon.",
  "signupCap.selfHost": "Kör du Plainphone på din egen server finns ingen sådan gräns.",
  "mailUnavailable.error": "Vi kan inte skicka e-post just nu. Försök igen om en stund.",
};

export const signupCapNb: Record<keyof typeof signupCapEn, string> = {
  "signupCap.title": "Fullt for i dag",
  "signupCap.body": "Testtjenesten tar imot et begrenset antall nye familier per dag, og dagens plasser er tatt. Prøv igjen i morgen.",
  "signupCap.selfHost": "Kjører du Plainphone på din egen server, finnes det ingen slik grense.",
  "mailUnavailable.error": "Vi kan ikke sende e-post akkurat nå. Prøv igjen om litt.",
};

export const signupCapDe: Record<keyof typeof signupCapEn, string> = {
  "signupCap.title": "Für heute voll",
  "signupCap.body": "Der Testdienst nimmt jeden Tag nur eine begrenzte Zahl neuer Familien auf, und die Plätze für heute sind vergeben. Versuchen Sie es morgen noch einmal.",
  "signupCap.selfHost": "Auf Ihrem eigenen Plainphone-Server gibt es keine solche Grenze.",
  "mailUnavailable.error": "Wir können gerade keine E-Mails senden. Versuchen Sie es gleich noch einmal.",
};

export const signupCapFr: Record<keyof typeof signupCapEn, string> = {
  "signupCap.title": "Complet pour aujourd’hui",
  "signupCap.body": "Le service de test n’accepte qu’un nombre limité de nouveaux foyers chaque jour, et les places d’aujourd’hui sont prises. Réessayez demain.",
  "signupCap.selfHost": "Si vous hébergez Plainphone sur votre propre serveur, cette limite n’existe pas.",
  "mailUnavailable.error": "Nous ne pouvons pas envoyer de mail pour le moment. Réessayez dans un instant.",
};
