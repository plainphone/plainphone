# Plainphone Plus

PR-titel: Sell family subscriptions through RevenueCat in both apps

PR-beskrivelse: Add in-app monthly and yearly Plus subscriptions and restore purchases in Expo and the PIN-protected Android Play edition. Apply verified provider events to the shared household plan. Preserve existing families, keyless builds, the web dashboard and safety functions. Keep the legacy providers disabled in mobile mode.

## Kræver hovedsessionen

1. Opret RevenueCat-projektet **Plainphone** med tre apps. Brug Android `org.plainphone.parent` (Expo), Android `org.plainphone.app` (børnetelefon) og iOS-appen fra App Store Connect. Kontrollér det signerede bundle-id først. Opgaven angiver `org.plainphone.parent` på iOS, mens app.config.ts, APNs og den eksisterende test bruger `org.plainphone.app`. Jeg har bevaret den nuværende identitet. Brug kun `PLAINPHONE_BUNDLE_ID`, hvis det er det id, som den eksisterende app er signeret med.
2. Opret to automatisk fornyede abonnementer i samme gruppe i App Store Connect, `plainphone_plus_monthly` og `plainphone_plus_yearly`. Brug i hver Play-app det allerede valgte abonnement `plus_household` med automatisk fornyede basisabonnementer `monthly` og `yearly`. Vælg priser, lande og lokaliseringer i butikkerne. Importér produkterne pr. app i RevenueCat. Knyt alle seks varianter til entitlement `plus`. Gør offering `default` aktiv med én månedsvariant pr. app i `$rc_monthly` og én årsvariant i `$rc_annual`. Vælg “Keep with original App User ID” ved gendannelse. Overførsel mellem familier er ikke understøttet.
3. Aktivér Google Play Android Developer API og Pub/Sub i Google Cloud. Giv RevenueCats servicekonto de nødvendige rettigheder til begge Play-apps, herunder at se ordrer og økonomidata og administrere ordrer og abonnementer. Indlæs JSON-nøglen direkte i RevenueCat. Sæt RTDN op for begge pakker med emnet i RevenueCat, giv Google Play publiceringsret, og send testnotifikation fra begge apps. Brug ikke Plainphones gamle Play-endpoint.
4. Tilknyt Apples In-App Purchase-nøgle og App Store Connect API-nøgle med nøgle-id og udsteder-id. Kopiér den appspecifikke URL til App Store Server Notifications fra RevenueCat til både produktion og sandbox i App Store Connect. Vælg V2 og test begge.
5. Gem tre forskellige offentlige nøgler som CI-secrets. Expo skal have `EXPO_PUBLIC_REVENUECAT_IOS_KEY` og `EXPO_PUBLIC_REVENUECAT_ANDROID_KEY` under bundling og native byg. Android Play skal have `PLAINPHONE_REVENUECAT_ANDROID_KEY` i GitHub Actions før Play-releasekontrollen. GitHub/F-Droid og lokale debugbyg uden nøgle sælger intet. Undlad at udlevere secrets til ukendt PR-kode.
6. Opret en separat webhook til **familieplanen** på `https://app.plainphone.org/api/billing/revenuecat/webhook`, alle tre apps, kun produktion, alle abonnementshændelser. Brug `Authorization: Bearer <REVENUECAT_WEBHOOK_SECRET>` med et nyt tilfældigt secret på mindst 24 tegn. Gem værdien uden Bearer i servermiljøet og i Bitwarden. Fastsæt `BILLING_GRANDFATHER_BEFORE` til det endelige lanceringstidspunkt i UTC. Behold `BILLING_ENABLED=false` indtil særskilt go. Aktivér først efter opsætning og kontrol. Ingen SQL-migration kræves. De eksisterende providerfelter er tekst. Tilbagerulning er at slå flaget fra og genafspille eventuelle manglende hændelser før genåbning.
7. Opret også webhooken til **notifikationer** med alle hændelser og begge miljøer på `https://<relay-host>/notify-relay-revenuecat?projekt=plainphone`. Find værtsnavnet i mahope-automation/docs/notify-relay.md. Brug relæets egen `RELAY_REVENUECAT_TOKEN` i Authorization. Tilføj følgende under `projekter` i mahope-automation/config/revenuecat.json med faktiske RevenueCat-id’er og det relevante Umami-website. Send en testhændelse og kontrollér #produkter og rc_test.

```json
"plainphone": {
  "navn": "Plainphone",
  "rc_projekt": "<RevenueCat-projekt-id>",
  "app_ids": ["<iOS-app-id>", "<Android-parent-app-id>", "<Android-child-app-id>"],
  "umami_website": "<website-id>"
}
```

8. Gennemgå privatlivsudkastet og databehandleraftalen med EU-standardkontraktbestemmelser. Opdatér Apple App Privacy og Play Data safety som beskrevet i README. Ingen formularer er udfyldt. Ingen af de to apps har Umami, så der er ingen klienthændelser for køb. Relæet står for omsætningen.
9. Test på enheder før udgivelse. Brug et separat testmiljø til simulerede serverhændelser, da produktionsruten ignorerer SANDBOX. Kontrollér priser på begge platforme, fortrydelse, gendannelse, skift mellem husstande, fornyelse, udløb og køb i den ene app med genindlæsning på den anden. Konto-sletning stopper ikke et butiksabonnement. Gennemgå opsigelsesvejledningen inden lancering.

## Review-note

Familier oprettet før den faste skæringsdato har fortsat alt gratis efter geninstallation. Expo gemmer ved første opstart, om der allerede var en gemt session, og Play om telefonen allerede var parret. Det lokale flag fritager installationen for køb. Det kan aldrig give en betalt serverplan. Web og nøgleløse klienter kan fortsat tilføje telefoner gratis. Headeren X-Plainphone-Store vælger mobilgrænserne og er ikke adgangskontrol. Kun den autentificerede webhook kan tildele en købt plan. Hverken Expo eller Play bruger den gamle engangsbetaling for tidligere oplåsning.

## Pakkevurdering

RevenueCat har vedligeholdt react-native-purchases siden 2018. npm latest var 12.4.0 fra 18/12 kl. 08.47 UTC, mere end 72 timer gammel ved installationen 21/12. De foregående versioner kom 14/12 og 16/12. Tre nye transitive npm-pakker, alle fra RevenueCat, udgivet 16.–17/12. Ingen installationsscripts i de publicerede pakker. TypeScript-prepare er til kildebyg. Gennemgang af distribueret JavaScript viste ingen læsning af process.env eller direkte netværkskald ved indlæsning. Browserkoden indeholder fetch til SDK-funktioner. Konklusion: installér med `--ignore-scripts`. pnpm tilføjede fire pakker og meldte eksisterende forældede underpakker og peer-advarsler. Android bruger RevenueCats officielle Maven-artefakt purchases 11.10.1 fra 16/12. Det medtager Play Billing 9.1.0 transitivt.

## Bevis

- `pnpm --dir server build`, `pnpm --dir server lint` (inklusive typecheck), `pnpm --dir packages/api-client check` og `pnpm --dir packages/{shared,i18n} typecheck` enkeltvis gav exit 0.
- `pnpm --dir server exec vitest run --maxWorkers=3` gav 1.092 beståede og seks fejl. Fire kom fra miljøtesten, som nu klassificerer RevenueCat som kun til hosting og stadig kontrollerer Dokploy. To ramte 20 sekunders timeout. `pnpm --dir server exec vitest run test/revenuecat.test.ts test/env-wiring.test.ts test/family-inbox.test.ts test/live-events.test.ts` gav derefter 51/51 med uændret timeout. Efter ekstra assertions for tilføjelse af telefoner bestod 14/14 i revenuecat og env-wiring. Betalingstesten fejlede mod gammel kode med 401 i stedet for 200. Der er brugt lokale testdatabaser og syntetiske hændelser.
- `pnpm --dir parent-app typecheck` og `pnpm --dir parent-app lint` gav exit 0. `pnpm --dir parent-app exec jest --ci --maxWorkers=2 --testTimeout=30000` gav 548/548 i 36 filer. `pnpm --dir parent-app exec expo export --platform all --max-workers 2 --output-dir /tmp/pp-expo-export` gav exit 0 for iOS, Android og web. Butikstesten fejlede inden korrektion af SDK-importen. Den bruger nu en simuleret butik i fælles Jest-opsætning. Testen for eksisterende installation og testen af iOS-byggescriptet blev ikke kørt mod gammel kode.
- `pnpm --dir site build` og `pnpm --dir site check` gav exit 0, 30 tests bestod, 51 sider kontrolleret. Ingen eksterne links hentet.
- Fra android gav `./gradlew --no-daemon --max-workers=3 :app:compilePlayDebugKotlin :app:compileGithubDebugKotlin` exit 0. `./gradlew --no-daemon --max-workers=1 testPlayDebugUnitTest --tests 'org.plainphone.app.billing.*' testGithubDebugUnitTest --tests 'org.plainphone.app.billing.*' lintPlayDebug lintGithubDebug --continue` gav exit 0, 20/20 i hver variant. Lint rapporterede advarsler, ingen fejl. Kun Play havde RevenueCat og BillingClient i Gradles biblioteksoversigt og betalingstilladelsen i det flettede manifest. Den nye parser-test blev ikke kørt mod gammel kode.
- Den første samlede Android-kørsel med tre workers mistede sin Gradle-daemon. En separat arbejdskopi af 95dcd713 bekræftede tre fejl blandt 18 FailsafeTest-tests i hver variant med `./gradlew --no-daemon --max-workers=2 testGithubDebugUnitTest --tests '*FailsafeTest' testPlayDebugUnitTest --tests '*FailsafeTest' --continue`. De gamle SMS-tests bruger en fast dato uden for opbevaringsperioden. Arbejdskopien er fjernet igen.
- Skærmbilleder i /mnt/data/plainphone/before.png og /mnt/data/plainphone/after.png viser PlanCard før og efter i React Native Web via en isoleret lokal testside. Butikken og priserne er simuleret. Det er ikke en købsmulighed på webben. Ingen tilsluttet Android-enhed eller KVM, ingen iOS-simulator. Ingen billeder af den native vedligeholdelsesskærm eller butiksvinduer. Ingen køb, releasebyg, udgivelser, deploys eller ændringer i butikkerne.
- Den samlede genkørsel med `./gradlew --no-daemon --max-workers=1 testPlayDebugUnitTest testGithubDebugUnitTest --continue` gav exit 1. Play havde 1.489 tests med fire fejl og ti sprunget over. GitHub havde 1.488 tests med tre fejl og syv sprunget over. De tre SMS-fejl i FailsafeTest var fælles og er reproduceret på startversionen. Den ekstra Play-fejl i AdminEnabledSetupWindowTest bestod isoleret med `./gradlew --no-daemon --max-workers=1 testPlayDebugUnitTest --tests '*AdminEnabledSetupWindowTest'` (exit 0). Ingen tidsgrænser eller tests blev ændret for de to klasser.

## Retterunde efter review

Alle tre P1, alle tre P2 og den lille P3 er med. Der er ingen afviste fund.

- Serveren registrerer en CANCELLATION med BILLING_ERROR til dubletkontrol, men lader BILLING_ISSUE fastsætte fristen. Det virker også, hvis annulleringen kommer først med et nyere tidsstempel. Enhedens plan læses direkte fra serverens kontekst.
- Expo og Play henter planen igen efter login og før køb. Kun en bekræftet gratisplan kan åbne butikken. Play tjekker også familie og parring. Det forhindrer et nyt køb efter en registreret opgradering. To samtidige køb inden den første webhook er stadig mulige.
- Play bruger samme betingelser for køb og for headeren på QR-invitationer. GitHub/F-Droid, egne servere, nøgleløse og eksisterende installationer er fritaget.
- CI kører Play-debug, test og lint uden nøgle. Play-release kræver main uden for en PR og en nøgle. APK-kontrollen kræver et gennemført byg.
- Før sletning viser Expo og web på alle fem sprog, hvordan abonnementet opsiges i butikken. Dokumentationen skelner mellem RevenueCat og de gamle direkte integrationer.

### Bevis for retterunden

- Betalings- og sletningstests er udvidet. Før rettelsen fejlede tre af fire fristforløb, begge Expo-købsforsøg fra en gammel skærm, slettevejledningen og Android-testen for manglende plan. Serverens QR-grænse virkede allerede med header. De nye Kotlin-tests med simuleret butik og HTTP-forbindelse er ikke kørt mod gammel kode.
- `pnpm --dir server exec vitest run test/revenuecat.test.ts` gav 7/7. `pnpm --dir parent-app exec jest --ci --maxWorkers=2 --runTestsByPath __tests__/billing.test.tsx __tests__/flows.test.tsx` gav 37/37.
- `pnpm --dir packages/i18n typecheck`, `pnpm --dir parent-app typecheck` og `pnpm --dir parent-app lint` gav exit 0. `pnpm --dir parent-app exec jest --ci --maxWorkers=2 --testTimeout=30000` gav 550/550.
- `pnpm --dir web build` og `pnpm --dir web lint` gav exit 0 med en Vite-advarsel om filer over 500 kB. `pnpm --dir web exec vitest run --maxWorkers=2` gav 446/446.
- `node /tmp/pp-rc-shot.cjs` gav exit 0. Lokale komponenter med simuleret session i Chromium, Expo via React Native Web. Skærmbilleder i /mnt/data/plainphone/delete-expo-before.png, delete-expo-after.png, delete-web-before.png og delete-web-after.png. Ingen native køb eller enhedstest i butikkerne.
- `python3 /tmp/pp-rc-ci.py` gav exit 0. YAML, gren- og PR-betingelser og simuleret Gradle med manglende nøgle, succes og fejl. Ingen GitHub Actions-kørsel, release eller deploy.
- Fra android gav `./gradlew --no-daemon --max-workers=1 testPlayDebugUnitTest --tests 'org.plainphone.app.billing.*' testGithubDebugUnitTest --tests 'org.plainphone.app.billing.*' --continue` exit 0. Der blev derefter tilføjet to tests for netværksfejl og GitHub-varianten til den fulde kørsel.
- `pnpm --dir server build` og `pnpm --dir server lint` inklusive typecheck gav exit 0. `pnpm --dir server exec vitest run --maxWorkers=3` gav 1.103/1.103 i 80 filer.
- Fra android gav `./gradlew --no-daemon --max-workers=1 :app:compilePlayDebugKotlin :app:compileGithubDebugKotlin lintPlayDebug lintGithubDebug testPlayDebugUnitTest testGithubDebugUnitTest --continue` exit 1. Begge kompilerede. Lint havde 0 fejl, 33 advarsler i Play og 31 i GitHub. Play havde 1.495 tests, 3 fejl og 10 sprunget over. GitHub havde 1.491 tests, 3 fejl og 7 sprunget over. Alle betalingstests bestod (26 Play, 22 GitHub), også den separate GitHub-fritagelsestest bestod. Sammenligning af fejlnavne i /tmp/pp-baseline og /tmp/pp-rc-fullgradle viste præcis de samme tre SMS-fejl i FailsafeTest i begge varianter. De ligger uden for reviewet og er uændrede.
