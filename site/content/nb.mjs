// SPDX-License-Identifier: Apache-2.0
// Machine-translated copy. Needs native review. Strings may contain trusted inline HTML (links, <em>).
export default {
  lang: "nb",
  path: "/nb/",
  title: "Plainphone | Foreldrekontroll for barnets første mobil",
  description: "Gjør en Android til barnets første mobil eller en enkel telefon for deg selv. Behold samtaler og viktige apper og begrens resten.",
  ogAlt: "Plainphone: Telefonen din uten all støyen. Samtaler, SMS og kamera er på, sosiale medier og appbutikken er av.",
  landing: {
    setup: "Oppsett",
    faq: "Spørsmål",
    menu: "Meny",
    start: "Kom i gang",
    guide: "Slik setter du opp telefonen",
    code: "Se koden",
    security: "Sikkerhet",
    help: "Produkt og hjelp",
    project: "Prosjekt",
    languages: "Språk",
    day: ["Den første dagen med Plainphone", "Velg sterk eller lett modus i foreldrepanelet.", "Velg hvem som skal bruke telefonen.", "Følg veiledningen og koble til telefonen.", "Bli enige om reglene og prøv en samtale og appene dere trenger."],
    childSees: "På telefonen kan barnet se hvilke apper som er tilgjengelige, og hvor mye tid som er igjen for apper med en tidsgrense. Telefonen sier fra når tiden er ute og viser et varsel når den sender posisjonen sin.",
    privacyNote: "Nettstedet har ingen informasjonskapsler og ingen reklamesporing. Vi teller besøk anonymt på vår egen server i EU.",
    status: "Status",
    groups: {
      gettingStarted: "Kom i gang",
      safety: "Sikkerhet",
      privacy: "Personvern",
      price: "Pris",
      technical: "Teknisk",
      selfHosting: "Egen server",
    },
    questions: [
      ["gettingStarted", "Hvilke telefoner fungerer?", "Telefonen trenger Android 10 eller nyere. Se veiledningen for hvilken modell vi har testet og hva som gjelder for Android-versjonen din."],
      ["gettingStarted", "Kan jeg beholde skoleapper, Aula, MitID eller BankID?", "Du kan tillate apper barnet trenger. Aula og MitID ligger i den danske appkatalogen. Prøv innlogging og andre viktige funksjoner på den aktuelle telefonen, også hvis dere trenger BankID."],
      ["gettingStarted", "Kan jeg gjøre smarttelefonen om til en enkel mobil?", "Ja. Behold samtaler, SMS og appene du trenger. La distraherende apper stå utenfor listen. Velg For meg selv for din egen telefon."],
      ["safety", "Hva skjer hvis telefonen blir borte?", "Hvis Finn er aktivert, kan du be om telefonens posisjon. Telefonen trenger tilkobling for å sende en ny posisjon. Sjekk tidspunktet for siste oppdatering."],
      ["safety", "Kan barnet mitt fortsatt ringe 112?", "Ja. Plainphone tillater alltid 112. Android håndterer nødanropet."],
      ["safety", "Hva om jeg ombestemmer meg?", "Frigi telefonen i foreldrepanelet, og vent til den bekrefter når den er på nett. Deretter kan du avinstallere Plainphone eller tilbakestille telefonen i Android. Ta sikkerhetskopi av filene før du tilbakestiller."],
      ["privacy", "Hvilke opplysninger lagrer dere og hvor lenge?", "Kontoopplysninger og telefonregler lagres mens du bruker tjenesten. Avgjorte forespørsler lagres vanligvis i 30 dager, og vi beholder 30 nattlige sikkerhetskopier av databasen. Hvis posisjon er aktivert, lagrer vi bare den siste. Se hele listen i personvernerklæringen."],
      ["privacy", "Hvordan sletter jeg opplysningene mine?", "Velg Slett kontoen min under Innstillinger. Delte husstander beholder telefonene og reglene for de andre medlemmene. Er du eneste medlem i en husstand med en telefon med profilen For meg selv, må du først fjerne den med nøkkelen. Personvernerklæringen forklarer når sikkerhetskopiene utløper."],
      ["privacy", "Hvem står bak Plainphone?", "Mahoje i Danmark (CVR 39413892) vedlikeholder prosjektet og driver tjenesten. Kildekoden er offentlig."],
      ["technical", "Hvordan påvirkes batteriet?", "Telefonen synkroniserer i bakgrunnen. Nettfilter og posisjon kan også bruke strøm. Vi har ingen målinger av batteritiden. Noen telefoner trenger endrede batteriinnstillinger for å synkronisere pålitelig."],
      ["technical", "Virker reglene uten internett?", "Telefonen følger de sist mottatte reglene. Den trenger tilkobling for å hente endringer eller sende en ny posisjon."],
      ["selfHosting", "Kan jeg kjøre Plainphone på min egen server?", "Ja. Veiledningen dekker Docker, PostgreSQL, HTTPS og e-post for innlogging. Nettfiltrering krever en separat DNS-tjeneste."],
    ],
  },
  skip: "Gå til innhold",
  nav: { label: "Hovedmeny", source: "Kildekode", language: "Språk" },
  status: "Alfaversjon. Prøv den på en reservetelefon.",
  compatibility: {
    path: "/nb/apps/",
    title: "Fungerer appen min med Plainphone?",
    lead: "Finn Android-apper og se hvilke nettsteder nettfilteret blokkerer som standard.",
    label: "App eller nettsted",
    hint: "Prøv MitID eller youtube.com. Du kan også søke med pakkenavn eller lime inn en lenke.",
    catalog: "Apper i katalogen",
    websites: "Kjente nettsteder",
    noApps: "Ingen apper i katalogen samsvarer med søket. Du kan fortsatt tillate andre Android-apper på telefonen.",
    noWebsites: "Ingen kjente nettsteder samsvarer med søket. Vi vet derfor ikke hvordan filteret behandler nettstedet som standard.",
    limits: "Katalogen hjelper deg å finne og legge til apper. En app kan bruke flere domener, og listen dekker bare utvalgte nettsteder. Telefonens innstillinger og endringer i filterlistene kan påvirke hva som kan åpnes.",
    filters: {
      social: "Sosiale medier · blokkeres som standard på begge telefontypene.",
      adult: "Vokseninnhold · blokkeres som standard på begge telefontypene.",
      gambling: "Pengespill · blokkeres som standard på begge telefontypene.",
      games: "Spill · blokkeres som standard på begge telefontypene.",
      dating: "Dating · blokkeres som standard på begge telefontypene.",
      video: "Video · blokkeres som standard på begge telefontypene.",
      tracking: "Annonser og sporing · blokkeres som standard på begge telefontypene.",
      youtube: "Video · strengt begrenset modus som standard på barnets telefon og moderat begrenset modus på en telefon du administrerer selv.",
      help: "Helseinformasjon · alltid tilgjengelig gjennom nettfilteret.",
    },
  },
  hero: {
    title: "Telefonen din uten all støyen.",
    lead: "Plainphone gjør en Android-telefon til en telefon med samtaler, SMS og appene du velger.",
  },
  who: {
    title: "Hvem passer det for?",
    paths: [
      {
        id: "child",
        title: "For barnet mitt",
        body: "Velg apper og godkjente kontakter sammen. Gi barnet mer frihet etter hvert som det blir eldre.",
      },
      {
        id: "self",
        title: "For meg selv",
        body: "Vent en stund før du lemper på reglene, eller be noen du stoler på om å godkjenne endringen, for eksempel med en QR-kode. Du kan angre mens du venter.",
      },
    ],
  },
  how: {
    title: "Slik fungerer det",
    lead: "Du trenger Android 10 eller nyere. Velg hvordan du vil sette opp telefonen.",
    steps: [
      {
        title: "Sterk modus",
        body: "Start med en ny eller tilbakestilt telefon for å gjøre reglene vanskeligere å omgå.",
      },
      {
        title: "Lett modus",
        body: "Behold oppsettet ditt og begrens tilgangen til apper med enklere beskyttelse.",
      },
    ],
    guide: "Åpne oppsettveiledningen",
    available: "Du kan allerede velge godkjente kontakter, filtrere nettsteder etter kategori og slå på historikk for SMS, samtaler og kontakter. Telefonens filteradresse kan også brukes på en ruter eller med en VPN. Telefonen kan oppdatere seg selv, og serveren kan ta sikkerhetskopier.",
    note: "SOS: barnet ditt kan holde inne en knapp for å sende et hastende SOS eller en hjelpeforespørsel. Foreldrene får posisjonen hvis posisjonsdeling er på, og er telefonen frakoblet, kan en SMS sendes i stedet. 112 ligger på samme skjerm.",
  },
  open: {
    title: "Åpen kildekode",
    body: "Plainphones kildekode er offentlig under Apache-2.0-lisensen.",
    github: "Se kildekoden på GitHub",
    issues: "Meld fra om en feil offentlig eller foreslå en endring",
    privateReport: "Meld fra privat om en sikkerhets- eller personvernfeil",
    contribute: "Les hvordan du kan bidra",
  },
  hosting: {
    title: "Kjør Plainphone på din egen server",
    body: "Du trenger Docker med PostgreSQL, en HTTPS-adresse og SMTP for e-post til innlogging. Android-telefonen kobles til serveren din under oppsettet. Åpne foreldrepanelet på din egen adresse, eller bygg foreldreappen med den adressen. Nettfilter krever en egen DNS-tjeneste.",
    guide: "Les veiledningen til egen server",
  },
  price: {
    title: "Pris",
    body: "Plainphone er gratis nå. Det vil alltid være gratis å kjøre Plainphone på egen server og å ha én telefon med full beskyttelse på tjenesten vår. Senere tar vi betalt for flere telefoner på tjenesten vår. Tidlige brukere får beskjed i god tid.",
    items: [
      {
        q: "Hva koster det?",
        a: "Det er gratis nå. Senere koster det bare å legge til flere telefoner på tjenesten vår.",
      },
      {
        q: "Hva er alltid gratis?",
        a: "Å kjøre Plainphone på egen server og å ha én telefon med full beskyttelse på tjenesten vår.",
      },
      {
        q: "Hva om jeg kjører Plainphone på min egen server?",
        a: "Du betaler ingenting til Plainphone. Du dekker selv serveren og tjenestene du bruker.",
      },
    ],
  },
  privacySummary: {
    title: "Personvern",
    body: "Nettstedet bruker ingen informasjonskapsler og ingen reklamesporing. Vi teller bare besøk, anonymt og på vår egen server i EU. Plainphone viser ingen reklame og selger aldri opplysningene dine.",
    link: "Les personvernerklæringen",
  },
  phones: {
    title: "Testede telefoner",
    body:
      "En så langt: en OnePlus 5T på Android 10. Oppsett, låsen og tilkoblingen til dashbordet fungerer, som <a href=\"/nb/setup/#tested\">oppsettguiden</a> viser. Den har ikke vært gjennom <a href=\"https://github.com/plainphone/plainphone/blob/main/docs/bypass-checklist.md\">bypass-sjekklisten</a> på ekte maskinvare ennå, og en telefon teller som fullstendig testet først etter at den har bestått hver test på den listen. Inntil da bør du se på Plainphone som et eksperiment.",
  },
  faq: {
    title: "Spørsmål",
    items: [
      {
        group: "gettingStarted",
        q: "Fungerer det på iPhone?",
        a: "Ikke ennå. Telefonen som følger reglene, må være en Android. Støtte for iPhone er planlagt. Foreldre kan bruke foreldrepanelet i alle nettlesere, også Safari på en iPhone. Foreldreappen for iPhone og Android er ikke i appbutikkene ennå.",
      },
      {
        group: "safety",
        q: "Kan det omgås?",
        a: "Sterk modus beskytter Android-innstillingene og gjør det vanskeligere å installere apper. Lett modus bruker tillatelser som kan fjernes og er derfor lettere å slå av. Prøv oppsettet på deres egen telefon. En fabrikktilbakestilling utenfor Android-innstillingene kan fortsatt slette telefonen og fjerne Plainphone. Hvis tilbakestillingsbeskyttelsen er satt opp og fungerer på telefonen, kan oppsettet kreve forelderens tilknyttede Google-konto før telefonen kan brukes igjen.",
      },
      {
        group: "safety",
        q: "Hva med WhatsApp, Snapchat og andre chat-apper?",
        a: "Chat-apper forblir skjult med mindre du tillater dem, og godkjente kontakter gjelder for anrop og tekstmeldinger, ikke hva som skjer i disse appene. Hvis en hel klasse er på én app, vil ikke programvare fikse det. Å snakke med de andre foreldrene gjør det ofte.",
      },
    ],
  },
  why: {
    path: "/nb/why/",
    h1: "Hvorfor Plainphone fungerer slik den gjør",
    description: "Plainphone er for familier som vil gi barnet en mobil, men vente med en smarttelefon. Les hvordan forskning påvirker valgene våre.",
    lead: "Plainphone er for familier som vil at barnet deres skal ha en telefon mens de venter på å gi dem en full smarttelefon. Forskning hjelper oss å velge hva vi skal bygge.",
    sections: [
      ["Sengetid", "Å ha en telefon på soverommet er knyttet til dårligere søvn hos barn og tenåringer. Plainphones sengetidsplan begrenser hvilke apper som er tilgjengelige, og telefonen er stille: bare foreldre, 112 og hjelpelinjer ringer. Du kan slå det av. Den danske Sundhedsstyrelsen anbefaler å la telefonen ligge utenfor soverommet."],
      ["Hva forskningen kan fortelle oss", "Store studier finner små gjennomsnittlige sammenhenger mellom teknologibruk og velvære. En gjennomgang fra National Academies fant for lite bevis til å fastslå en årsakseffekt av sosiale medier på ungdomshelse i hele befolkningen. Vi vet ikke om en begrenset telefon som Plainphone forbedrer velvære. Den danske trivselskommisjonen anbefaler å vente til barnet fyller 13 år før det får egen smarttelefon eller eget nettbrett."],
      ["Skoletid", "Du velger selv når tidsplanen skal kjøres og hvilke apper som er tilgjengelige. Forskning på skoletelefonregler er blandet, og vi vet ikke om en timeplan som dette forbedrer trivselen."],
      ["Nettfiltrering", "Når det er konfigurert, blokkerer filteret forespørsler til nettadresser i kategoriene du velger. Det kan redusere noe eksponering, og studier har funnet lite bevis for at filtre endrer hvor ofte tenåringer møter seksuelt materiale. Filtre kan også blokkere nyttig helseinformasjon. Snakk med barnet ditt om hva de kan komme over."],
      ["Personvern, hjelp og økende uavhengighet", "Barn skal kunne forstå reglene, se når posisjonen deres deles og nå hjelp privat. Vi bruker disse prinsippene når vi designer Plainphone. Se reglene på nytt sammen etter hvert som barnet ditt vokser."],
      ["For voksne", "I en kort studie av en annen app ga en pause og muligheten til å avbryte folk en sjanse til å ombestemme seg om å åpne en app. Folk avbrøt sjeldnere ettersom studien pågikk. Det er en grunn til å gjøre det enkelt å kansellere når vi utformer en pause."],
    ],
    sourcesTitle: "Kilder",
    sources: [
      ["Carter et al. på enheter og søvn", "https://doi.org/10.1001/jamapediatrics.2016.2341"],
      ["Råd om skjermbruk fra den danske Sundhedsstyrelsen", "https://www.sst.dk/vidensbase/forebyggelse/anbefalinger-om-brug-af-skaerm"],
      ["Den danske velværekommisjonens anbefalinger", "https://regeringen.dk/aktuelt/nyheder/2025/trivselskommissionens-anbefalinger-er-klar/"],
      ["National Academies gjennomgang av sosiale medier og ungdomshelse", "https://www.nationalacademies.org/read/27396/chapter/2"],
      ["Orben og Przybylski om digital teknologi og trivsel", "https://www.nature.com/articles/s41562-018-0506-1"],
      ["Goodyear et al. om skoletelefonpolitikk", "https://doi.org/10.1016/j.lanepe.2025.101211"],
      ["Przybylski og Nash om internettfiltrering", "https://pubmed.ncbi.nlm.nih.gov/29995533/"],
      ["Richardson et al. på filtre og tilgang til helseopplysninger", "https://doi.org/10.1001/jama.288.22.2887"],
      ["EU-kommisjonens retningslinjer for mindreårige", "https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX%3A52025XC05519"],
      ["FNs komité for barnets rettigheter, generell kommentar nr. 25", "https://www.ohchr.org/en/documents/general-comments-and-recommendations/general-comment-no-25-2021-childrens-rights-relation"],
      ["Grüning et al. på ett sek-appen", "https://www.pnas.org/doi/10.1073/pnas.2213114120"],
    ],
  },
  privacy: {
    path: "/nb/privacy/",
    title: "Personvernerklæring: Plainphone",
    description:
      "Hva Plainphone lagrer om deg og telefonene du administrerer, hvor lenge, hvem andre er involvert, og hvordan du kan be oss om å rette eller slette det.",
    h1: "Personvernerklæring",
    updated: "Sist oppdatert 2. januar 2027",
    lead:
      "Plainphone holder så lite den kan, så kort tid den kan. Denne siden sier hva det betyr i praksis. Den er skrevet for å leses, ikke for å skjule ting.",
    status:
      "Plainphone er tidlig ute. Foreldreappen, serveren, nettfilteret og Plainphone-appen på telefonen fungerer alle sammen, men den er ikke klar for daglig bruk ennå. Når det Plainphone lagrer endres, endres denne siden først.",
    tocLabel: "På denne siden",
    short: {
      title: "Kortversjonen",
      list: [
        "Nettstedet setter ingen informasjonskapsler og har ingen reklamesporing. Vi teller besøk anonymt med Umami på vår egen server i EU. Statistikken lagrer ikke IP-adresser.",
        "Foreldreappen lagrer e-postadressen din og reglene du angir for hver telefon. Når en telefon fjernes, slettes alt som er lagret om den.",
        "Plassering, når den er på, er bare telefonens siste kjente posisjon. Det er ingen historie.",
        "Nettfilteret fører ikke en liste over nettstedene en telefon besøker.",
        "Vi selger ikke data, viser annonser eller bygger profiler.",
        `I alfaperioden beholder vi dataene på testtjenesten på app.plainphone.org. Vi sletter dem aldri uten minst 30 dagers varsel.`,
      ],
    },
    sections: [
      {
        id: "controller",
        title: "Hvem er ansvarlig",
        body: [
          "Plainphone er et åpen kildekode-prosjekt vedlikeholdt av <a href=\"https://mahoje.dk\">Mahoje</a> i Danmark. Vi er ansvarlige for dataene i den vertsbaserte tjenesten: foreldreappen på app.plainphone.org og nettfilteret på dns.plainphone.org.",
          "Skriv til <a href=\"mailto:privacy@plainphone.org\">privacy@plainphone.org</a> for alt om dataene dine, for eksempel en kopi av dem eller sletting av dem. For spørsmål som ikke er personlige, kan du også åpne et problem på <a href=\"https://github.com/plainphone/plainphone/issues\">github.com/plainphone/plainphone/issues</a>, men problemer er offentlige, så hold personlige opplysninger som e-postadressen din unna dem. Sikkerhetsproblemer går gjennom det private rapportskjemaet beskrevet i <a href=\"https://github.com/plainphone/plainphone/blob/main/SECURITY.md\">SECURITY.md</a>.",
        ],
      },
      {
        id: "why",
        title: "Hvorfor vi bruker dataene dine",
        body: [
          "Vi bruker den til å kjøre Plainphone for deg: for å logge deg på, for å bruke reglene du setter på telefonene du administrerer, og for å holde tjenesten fungerende og trygg. Det juridiske grunnlaget er avtalen mellom deg og tjenesten (GDPR artikkel 6(1)(b)) og vår legitime interesse i sikkerhet og stoppe misbruk (artikkel 6(1)(f)). For noen som er invitert av en annen person, er det vedkommendes forespørsel sammen med vår interesse i å levere den (artikkel 6(1)(f)). Vi bruker dataene til ingenting annet.",
        ],
      },
      {
        id: "account",
        title: "Din konto",
        body: [
          "Du logger på med e-postadressen din og en lenke vi sender deg. Det er ikke noe passord. Vi lagrer:",
          {
            list: [
              "din e-postadresse og ditt språk (norsk bokmål, engelsk, dansk, svensk, tysk eller fransk)",
              "påloggingslenken du ba om: e-postadressen din, en utløpstid og en hash av lenken. Den slettes omtrent en dag etter at den utløper, også når det ikke finnes noen konto for den adressen",
              "økten din: en hash av nøkkelen nettleseren din har og når den avsluttes (maks 60 dager, eller når du logger ut). Vi lagrer ikke din IP-adresse eller enheten din",
              "husstanden din: dens navn, hvem som er i den, og invitasjonene du har sendt, med den inviterte e-postadressen og utløpsdatoen. En invitasjon slettes når den er akseptert, og en dag etter at den utløper",
            ],
          },
          "Alle i en husholdning kan se hverandres e-postadresser og administrere alle telefonene deres. Påloggingslenker, økter og nøklene som telefonene bruker lagres som hashes.",
        ],
      },
      {
        id: "phones",
        title: "Telefoner og regler",
        body: [
          "En forelder, eller en voksen for sin egen telefon, legger til en telefon ved å taste inn koden den viser. Barn får ingen konto og blir aldri bedt om en e-postadresse. For hver telefon lagrer vi det den voksne setter opp:",
          {
            list: [
              "språket i Plainphone på telefonen, hvis den voksne har valgt et",
              "navnet den voksne gir telefonen, enten det er et barns eller en voksens egen telefon, dens tidssone og når den sist kontaktet serveren",
              "noen få korte fakta telefonen rapporterer når den pares, for eksempel modellen og Android-versjonen, og den nyeste statusen: batterinivå, appversjon, om låsen er intakt og hvilken nettfilteradresse den bruker. Hver rapport erstatter den før",
              "hvis du slår på beskyttelse mot tilbakestilling, beholder husstanden din numeriske Google-konto-ID og når den ble koblet til. Koble den fra i husholdningsinnstillingene for å slette den, eller slett Plainphone-kontoen din. Vi lagrer ikke Google-e-postadressen din eller påloggingstokener for denne funksjonen",
              "for en telefon i sterk modus, siste systemsjekk, inkludert om oppstartslasteren er låst, sikkerhetsoppdateringsnivået og sjekktiden. Hver sjekk erstatter den forrige, og fjerning av telefonen sletter den. Vi beholder ikke sertifikatkjeden",
              "appene på telefonen (navn og pakkenavn) og hvilke av dem som er tillatt",
              "godkjente kontakter: navnene og numrene en forelder skriver inn i foreldreappen. Serveren har ikke noe annet fra telefonens kontakter",
              "nettfilterinnstillinger: hvilke kategorier som er blokkert, og domenene forelderen tillater eller blokkerer",
              "skoletid og leggetid, og appene som er tillatt i løpet av dem",
              "på en voksens egen telefon: innstillingene til nøkkelen (en forsinkelse eller e-postadressen til en pålitelig person) og endringene som venter på nøkkelen. En endring som er tatt i bruk, kansellert eller avvist beholdes i 30 dager og slettes deretter",
              "forespørsler telefonen sender: en app fra sin egen liste, eller en kontakt (navn og nummer) noen på telefonen ber om å legge til. Hver forespørsel beholdes mens den er åpen, og i 30 dager etter at en forelder tillater eller avslår den",
              "etter hvor mange timer med stillhet teller telefonen som stille (en innstilling per telefon, delt av foreldrene), og for hver forelder om de vil ha varsler om det",
            ],
          },
          "En pålitelig person du navngir får en e-post. Når de er logget på, kan de se telefonens navn, hva som blir bedt om og e-postadressen din.",
        ],
      },
      {
        id: "children",
        title: "Barn",
        body: [
          "Barn lager ikke regnskap. En forelder gjør det, og forelderen bestemmer hva som lagres på barnets telefon. Vi samler ikke bevisst inn data direkte fra et barn, vi viser ingen annonser, og vi bygger ikke profiler av barn. De mest sensitive dataene om et barns telefon er dens siste kjente posisjon og listen over godkjente kontakter. Vi foreslår at du forteller barnet ditt hva telefonen deler, og hvorfor.",
        ],
      },
      {
        id: "location",
        title: "Sted",
        body: [
          "Plassering er en innstilling for hver telefon, med fire valg: av; bare når en forelder trykker på Finn; på Finn og når et \"Går det bra?\" går ubesvart; eller alltid på, hvert femte minutt, for en tid forelderen velger (en time, i dag eller en uke), hvoretter den går tilbake til Finn og \"Går det bra?\" av seg selv. Et barns telefon starter med Finn og \"Går det bra?\", ikke alltid på. En voksens egen telefon starter med plassering av, og å slå den på er eierens valg. En forelder kan endre det når som helst.",
          "Telefonen er åpen om det. Hver gang den sender en enkelt posisjon (Finn, eller et ubesvart \"Går det bra?\"), viser det en kort varsel som sier det. Når plassering alltid er på, viser telefonen det hele tiden, i et varsel og på Plainphones egen skjerm. Barnet kan åpne \"Hva kan foreldrene mine se?\" på telefonen: den forklarer gjeldende innstilling og viser hver gang posisjonen ble sendt i løpet av de siste 30 dagene. Den listen forblir på telefonen.",
          "\"Går det bra?\" ber barnet svare innen en tid forelderen velger. Svarer barnet, sendes ingen stilling. Hvis ingen svarer i tide, sender telefonen én posisjon. \"Ring the phone\" spiller av en alarmlyd og vibrerer i maksimalt fem minutter; den sender ingen posisjon. Serveren beholder en ring eller et spørsmål (tider og svaret, og det godkjente nummeret for \"Ring meg\") i en dag etter at det er slutt, og sletter det deretter.",
          "Serveren beholder kun den siste posisjonen: koordinater, nøyaktighet og tid. Hver ny stilling erstatter den gamle, og ingen historikk føres. Hvis du slår av plassering eller fjerner telefonen, slettes den lagrede posisjonen.",
          "Dashbordet viser posisjonen på et kart. Kartflisene kommer fra OpenFreeMap (tiles.openfreemap.org, OpenStreetMap-data), så lasting av dem forteller OpenFreeMap omtrent hvilket område som blir sett på, sammen med forelderens IP-adresse. Kartet lastes kun inn på lokasjonssiden. Appen Plainphone Parent viser ikke noe kart før forelderen trykker på Vis kart, og husker deretter valget på den enheten til forelderen trykker på Skjul kart. Mens kartet vises, henter appen ni kartfliser rundt posisjonen fra OpenStreetMap Foundations fliseservere (tile.openstreetmap.org). Hver forespørsel inneholder bare flisens zoomnivå og nummer, som avgrenser posisjonen til et kvadrat på omtrent 170 m til 5 km, avhengig av hvor nøyaktig den er, sammen med forelderens IP-adresse og appens navn og versjon. Det sendes ingen kontoopplysninger, navn eller nøyaktige koordinater. OpenStreetMap Foundations personvernerklæring gjelder for disse forespørslene (osmfoundation.org/wiki/Privacy_Policy). Hvis en forelder velger «Kjør dit» med Google Maps eller Apple Maps, eller kopierer posisjonen, går koordinatene til den appen, og dens egne retningslinjer gjelder derfra.",
        ],
      },
      {
        id: "filter",
        title: "Nettfilteret",
        body: [
          "Hver telefon får sin egen adresse på vår filtrerende DNS-tjeneste (dns.plainphone.org). Slik fungerer nettfilteret i hver app. Adressen inneholder en tilfeldig klient-ID, ikke ditt navn, nummer eller enhets-ID. For å svare ser filteret hvilke domener telefonen spør etter. Det redder dem ikke:",
          {
            list: [
              "Ingen spørringslogg. Den er slått av, og telefonene er også utelukket fra den i tilfelle den slås på ved en feiltakelse.",
              "Ingen IP-adresser. Telefonens adresse avkortes før den når filterets statistikk.",
              "Bare tellere: antall oppslag og blokkeringer, de mest etterspurte domenene og de travleste klient-ID-ene, som totaler. De slettes etter 24 timer.",
              "Filterets innstillinger for hver telefon (klient-ID, profil, tillatte og blokkerte domener) beholdes til telefonen fjernes.",
            ],
          },
          "Plainphone holder hjelpelinjeanrop, tekstmeldinger og aktivitet på hjelpeskjermen unna foreldrerapporter. Android kan fortsatt beholde nylige anrop og tekstsamtaler på telefonen. Oppslag etter beskyttet hjelp og helsedomener er ekskludert fra filterets statistikk.",
          "Tillatte oppslag sendes videre over krypterte forbindelser til Quad9 (Sveits), med Cloudflare som reserve. De ser domenet og serverens adresse, aldri telefonens, og ingen del av telefonens IP-adresse sendes videre. De tekniske detaljene er i <a href=\"https://github.com/plainphone/plainphone/blob/main/docs/privacy.md\">docs/privacy.md</a>.",
        ],
      },
      {
        id: "email",
        title: "E-post",
        body: [
          "Vi sender kun e-post for å kjøre tjenesten: påloggingslenker, invitasjoner, meldingene en pålitelig person får, og et varsel når en telefon rapporterer at en nødvendig innstilling er slått av eller det har vært stille lenge. Ingen nyhetsbrev og ingen annonser. Posten sendes fra vår egen mailserver i EU. Logoen i e-postene våre lastes inn fra plainphone.org, som Cloudflare er vert for, så hvis e-postprogrammet ditt viser bilder, ser Cloudflare IP-adressen din når den henter logoen. Logoens adresse har ingen identifikator og er lik for alle, så den forteller oss ikke hvem som åpnet en post.",
        ],
      },
      {
        id: "billing",
        title: "Betaling",
        body: [
          "Plainphone tar ikke betalt for noe ennå, og den driftede tjenesten har ingen betalte funksjoner i dag. Denne delen beskriver hva som lagres når betaling blir slått på. Når det skjer, endres denne siden først.",
          "For hver husholdning lagrer vi:",
          {
            list: [
              "abonnement, butikk og sluttdato for gjeldende periode",
              "app-ID, opprinnelig transaksjons-ID, produkt og abonnementsstatus",
              "hvis du betaler for å avslutte en ventetid tidlig på en telefon med profilen For meg selv: beløp og valuta, tidspunktet for samtykket ditt, betalingen, opplåsingen, en angring og en refusjon samt avtalenummeret",
            ],
          },
          "Apple eller Google sender kvitteringen. Sletting av kontoen stopper ikke fornyelsen. Si opp abonnementet i butikken der du kjøpte det.",
          "Apple eller Google håndterer betaling for abonnementer i appen. RevenueCat er databehandleren vår i USA og bruker husstandens ID, kjøpshistorikk og tekniske enhetsopplysninger for å bekrefte og gjenopprette Plus på familiens telefoner. Overføringen følger EUs standardavtaleklausuler. Vi sender ikke e-postadressen din til RevenueCat og bruker ikke kjøpsdata til reklame. Når en husstand slettes, sletter vi også husstandens ID og kjøpshistorikk hos RevenueCat.",
          "Vi mottar eller lagrer aldri kortopplysninger.",
          "Når en telefon eller en husholdning slettes, lagres kjøpsregistreringene for regnskapsformål, slik regnskapsloven krever. Når kontoen din er slettet, lagres de uten kobling til kontoen.",
        ],
      },
      {
        id: "cookies",
        title: "Denne nettsiden, informasjonskapsler og nettleserlagring",
        body: [
          "plainphone.org setter ingen informasjonskapsler og har ingen reklamesporing. Fonter og bilder kommer fra nettstedet selv. Det eneste som hentes fra en annen adresse, er et lite skript som teller besøk. Det kommer fra vår egen server på stats.mahoje.dk.",
          "Vi teller besøk med Umami, et program med åpen kildekode som vi selv drifter på en server i EU. Det registrerer adressen til siden som ble åpnet, også en eventuell kampanjekode i lenken, hvilket nettsted den besøkende kom fra, nettleser, operativsystem, enhetstype, skjermstørrelse og språk, og en omtrentlig plassering. Serveren bruker IP-adressen til å finne plasseringen og skille besøk fra hverandre, men lagrer den ikke i statistikken. Vi kan ikke se hvem du er, og vi deler ikke tallene med annonsører. Nettstedet fungerer like godt om du blokkerer skriptet eller slår av JavaScript.",
          "Nettstedet ligger hos Cloudflare Pages, så Cloudflare, som alle webverter, håndterer IP-adressen din og adressen du ber om når den leverer en side. Lenker til andre nettsteder, for eksempel GitHub, er vanlige lenker. Når du følger en, gjelder nettstedets retningslinjer.",
          "Foreldreappen på app.plainphone.org setter én informasjonskapsel, pp_session. Den holder deg pålogget, sendes kun til vår egen server, kan ikke leses av skript på siden (HttpOnly), sendes kun på forespørsler fra samme side (SameSite=Strict) og varer maksimalt 60 dager. Du trenger den for å logge på, så det er ingen informasjonskapselbanner.",
          "Appen husker også, i nettleseren din, språkvalget ditt og, hvis du slår på varsler, IDen til denne enhetens varslingsadresse (lokal lagring) og, bare mens du logger på, hvor du skal gå etterpå og en invitasjon eller sammenkoblingskode (øktlagring, tømmes når fanen lukkes). En servicearbeider beholder en kopi av appens egne filer slik at den åpnes uten nettverk. Den lagrer aldri dataene dine.",
          "Hvis du slår på varsler, gir nettleseren din oss en adresse på push-tjenesten (Google for Chrome, Apple for Safari, Mozilla for Firefox, Microsoft for Edge) og to taster. Vi lagrer dem, med en kort etikett som \"Chrome · Android\", til du slår av varsler, logger av på den enheten, fjerner enheten under Innstillinger, push-tjenesten sier at adressen ikke lenger er gyldig, eller du sletter kontoen din. Hver melding er kryptert for enheten din før den forlater serveren vår, slik at push-tjenesten kan levere den, men ikke lese den. Den ser at et varsel ble sendt, når og til hvilken adresse.",
        ],
      },
      {
        id: "solo",
        title: "Din egen telefon: Plainphone Launcher og Plainphone på iPhone",
        body: [
          "Plainphone Launcher for Android (tidligere Plainphone Solo), og Plainphone på iPhone når du bruker den for deg selv, virker uten konto. De har ingen kode som bruker internett, så de sender ingenting til oss eller andre.",
          "Plainphone Launcher leser listen over appene dine for å vise, søke i og åpne dem. Det gjelder også jobbapper og doble apper. Gir du tilgang til bruksdata, ser den hvilke apper som åpnes og når. Det brukes til pauser, tidsgrenser, skjermtid, opplåsinger og rekkefølgen i søket. Den lagrer de samlede tallene for hver dag i opptil 30 dager. Slår du av tilgangen, blir de lagrede tallene liggende til du gir tilgang igjen eller sletter appen. For hver app med pause eller tidsgrense husker den også den siste åpningen etter en pause og det siste varselet. Skriver du hvorfor du åpner en app, blir ikke svaret lagret. Den ser også om en samtale pågår, så pausen kan vente, men ikke hvem du snakker med.",
          "Valgene og tallene dine blir på telefonen. I Plainphone Launcher er valgene apper med pause, tider, tidsgrenser, favoritter, mapper, navn, skjulte apper, Små ærend, dine egne forslag til pausen, huskelinjen, widgeter og utseende. På iPhone er det det du setter på pause, tidene og innstillingene dine. Der viser Apples Skjermtid minuttene og hvor mange ganger telefonen er tatt opp, og Plainphone kan ikke hente tallene ut. Valgene dine på iPhone kan være med i din egen sikkerhetskopi av telefonen.",
          "I Plainphone Launcher kan du lagre en kopi av valgene dine i en fil. Den inneholder også skjulte apper, mapper, navn du selv har gitt, tidsgrenser, Små ærend og dine egne forslag. Appene står med sine tekniske navn. Skjermtid, widgeter og teksten i huskelinjen er ikke med. Den teksten blir på telefonen, også når linjen er slått av, til du krysser den av, sletter den eller sletter appen. Filen ligger der du legger den. Widgeter fra andre apper følger de appenes egne regler og kan selv bruke internett.",
          "Skriver du til oss fra appen, er det din egen e-postapp som sender meldingen. Du ser først alt som står i den: teksten din, appversjonen, systemversjonen og telefonmodellen. Vi lagrer den bare så lenge vi trenger den for å svare og rette feilen.",
          "Sletter du appen, blir også alt den har lagret på telefonen, slettet. En kopi du selv har lagret i en fil, må du slette selv.",
        ],
      },
      {
        id: "others",
        title: "Hvem andre er involvert",
        body: [
          "Vi selger ikke data, deler dem for reklame eller bruker dem til å profilere noen. Disse hjelper oss å kjøre tjenesten:",
          {
            list: [
              "Hetzner (Tyskland) leier oss serverne der foreldreappen, databasen og nettfilteret kjører. Sikkerhetskopier oppbevares i objektlager i EU.",
              "Vår egen e-postserver i EU sender e-postene. Det er ikke en tredjeparts e-posttjeneste.",
              "Cloudflare er vert for denne nettsiden (plainphone.org) og logoen i e-postene våre.",
              "Quad9, med Cloudflare som reserve, besvarer tillatte oppslag i nettfilteret, som beskrevet ovenfor.",
              "Hvis du slår på varsler: push-tjenesten til nettleseren din (Google, Apple, Mozilla eller Microsoft) leverer dem. Innholdet er kryptert ende til ende.",
              "Apple eller Google håndterer betalinger. RevenueCat bekrefter abonnementer i appen.",
            ],
          },
          "Konto- og telefondata oppbevares på servere i EU.",
        ],
      },
      {
        id: "retention",
        title: "Hvor lenge vi beholder ting",
        body: [
          {
            table: {
              caption: "Hvor lenge hver type data lagres",
              cols: ["Hva", "Hvor lenge"],
              rows: [
                ["Påloggingslenker", "Omtrent en dag etter at de utløper (de utløper etter 15 minutter)"],
                ["Økter", "Inntil de utløper (60 dager) eller du logger ut"],
                [
                  "Paringskoder",
                  "Slettet innen en dag. Dette inkluderer nøkkelen en telefon samler inn én gang. Inntil da er den lagret i lesbar form",
                ],
                [
                  "Din konto (e-postadresse, språk)",
                  "Helt til du sletter kontoen under Innstillinger i appen, eller ber oss om det",
                ],
                [
                  "Husholdning, telefoner, apper, kontakter, skoletid, filterinnstillinger",
                  "Inntil telefonen er fjernet (på telefonens side i appen) eller kontoen din slettes. En husstand slettes med kontoen til det siste medlemmet. En fjernet kontakt eller tidsplan slettes når fjerningen trer i kraft",
                ],
                [
                  "Siste stilling",
                  "Bare den siste. Slettes når du slår av plassering eller fjerner telefonen",
                ],
                [
                  "Endringer som ventet på nøkkelen på en voksens egen telefon",
                  "Mens endringene venter, og i 30 dager etter at de er gjennomført, avbrutt eller avvist",
                ],
                [
                  "Forespørsler fra en telefon (en app eller en kontakt)",
                  "Mens de er åpne, og 30 dager etter at de er tillatt eller avslått",
                ],
                [
                  "Varslingsadresser (én per enhet)",
                  "Inntil du slår av varsler eller logger av den enheten, eller fjerner den, avviser push-tjenesten det, eller du sletter kontoen din",
                ],
                [
                  "Invitasjoner",
                  "Slettes når den er akseptert. Ellers slutter de å fungere etter 7 dager og slettes en dag senere. Du kan når som helst trekke tilbake en åpen invitasjon",
                ],
                [
                  "Hashverdier for oppsettskoder og lagrede oppsettinnstillinger",
                  "Kan ryddes opp 30 dager etter at koden utløper. De slettes når telefonen fjernes",
                ],
                ["Nettfiltertellere", "24 timer"],
                ["Besøksstatistikk for nettstedet", "24 måneder, deretter slettes den automatisk. Den kan ligge i sikkerhetskopiene våre i opptil 90 dager til"],
                [
                  "Sikkerhetskopier av databasen",
                  "Tas hver natt og oppbevares i opptil 30 dager. Slettede data kan forbli i en sikkerhetskopi til de roterer ut",
                ],
                ["Sikkerhetskopier av nettfilterinnstillingene", "De siste 14 daglige eksemplarene"],
              ],
            },
          },
          "Som en hvilken som helst nettjeneste, skriver nettserveren foran appen vanlige tekniske logger (IP-adresse, klokkeslett, adressen som er bedt om). Vi bruker dem kun for å holde tjenesten i gang og for å stoppe misbruk. Selve appen skriver aldri IP-adresser til databasen. Grenser for hvor ofte noen kan be om en innloggingslenke eller starte oppsett av en telefon, telles i stedet med et kodet fingeravtrykk av adressen, laget med en hemmelig nøkkel som byttes hver dag. Det kan ikke gjøres om til adressen eller kobles med dagen før, og det slettes innen et døgn. Før en innloggingslenke sendes, løser dashbordet eller appen selv en liten oppgave, så skript ikke kan sende e-post i store mengder. Sjekken bruker ingen ekstern tjeneste og ingen informasjonskapsel og forteller oss ingenting om enheten din. En ny familie kan ikke registrere seg med en midlertidig e-postadresse.",
        ],
      },
      {
        id: "test-service",
        title: `Data på testtjenesten`,
        body: [
          `app.plainphone.org er en testtjeneste mens Plainphone er en alfaversjon. Vi beholder dataene i alfaperioden, og tidene på denne siden gjelder fortsatt.`,
          `Vi sletter aldri testtjenesten uten å si fra minst 30 dager før. Meldingen sendes på e-post til alle som har en konto, og legges ut i <a href="https://github.com/plainphone/plainphone/discussions/categories/announcements">Discussions → Announcements</a> på GitHub. Den sier hva som slettes og når, hva som skjer med telefonene dine og hvordan du kommer deg ut. Det samme gjelder hvis testtjenesten stenger. Det står også i <a href="/nb/terms/">vilkårene for testtjenesten</a>.`,
          `Hvis dataene slettes, beholder telefonen de siste reglene den har fått, og fortsetter å bruke dem uten serveren: Det går fortsatt an å ringe 112 og godkjente kontakter, og tidsplanene slår seg fortsatt av og på til riktig tid. Reglene kan da ikke lenger endres fra foreldrepanelet eller foreldreappen.`,
          `Vil du ut før en sletting, slipp telefonen i foreldrepanelet. På en voksens egen telefon venter dette på nøkkelen, så begynn i god tid. Etter en sletting kan du åpne Vedlikehold på telefonen med PIN-koden fra oppsettet og frigjøre telefonen i sterk modus eller slå av Plainphone i lett modus, eller koble telefonen til en ny konto. Virker ikke det, forklarer <a href="/nb/help/#recovery">hjelpesiden</a> hvordan du tilbakestiller telefonen.`,
        ],
      },
      {
        id: "rights",
        title: "Dine rettigheter",
        body: [
          "Du kan be oss gratis om å få en kopi av dataene vi har om deg, for å korrigere dem, slette dem, begrense hvordan vi bruker dem, utlevere dem i et vanlig format, eller stoppe en bruk du protesterer mot. Du kan også klage til <a href=\"https://www.datatilsynet.dk/\">Datatilsynet</a>, Datatilsynet eller til myndigheten i ditt eget land.",
          "I foreldreappen kan du allerede gjøre noe av dette selv:",
          {
            list: [
              "endre telefonens kontakter, apper, nettfilter og tidsplaner",
              "slå av plassering, som sletter den lagrede posisjonen",
              "trekke tilbake en åpen invitasjon",
              "endre navn på eller fjerne en telefon. Hvis du fjerner det, slettes alt som er lagret om det, og nettfilteret blir bedt om å glemme klient-ID-en til det bekreftes. På en voksens egen telefon venter fjerningen på nøkkelen",
              "forlate en husstand (det siste medlemmet kan ikke forlate, men kan slette kontoen sin)",
              "slett kontoen din under Innstillinger. En husholdning du deler med en annen forelder blir hos dem, med sine telefoner. En husstand bare du tilhører blir slettet med telefonene. Hvis du er noens betrodde person, blir nøkkelen deres en forsinkelse i stedet. I en husstand bare du tilhører, må telefoner med nøkkel (en voksens egen telefon) fjernes først, gjennom nøkkelen",
              "logge ut, som avslutter økten",
            ],
          },
          "Det er ingen knapp ennå for å laste ned dataene dine. Spør oss om det, eller om noe annet på denne listen (se Hvem er ansvarlig). Vi sjekker at du kontrollerer e-postadressen før vi endrer eller sletter noe, og vi tar sikte på å svare innen en måned.",
        ],
      },
      {
        id: "selfhost",
        title: "Kjører din egen server",
        body: [
          "Plainphone kan kjøres på din egen server. Hvis du gjør det, er du ansvarlig for den serveren og dens data, og denne policyen dekker ikke det. Programvaren lagrer det denne siden beskriver, men du velger selv hvor den skal kjøres, hvor lenge sikkerhetskopier lagres (eksempeloppsettet beholder 14 daglige og 8 ukentlige kopier) og hvilke e-post- og DNS-tjenester den bruker. Guidene er <a href=\"https://github.com/plainphone/plainphone/blob/main/docs/self-hosting.md\">self-hosting.md</a> og <a href=\"https://github.com/plainphone/plainphone/blob/main/docs/self-hosting-dns.md\">self-hosting-dns.md</a>.",
        ],
      },
      {
        id: "changes",
        title: "Endringer i denne policyen",
        body: [
          "Hvis det vi gjør endres, endrer vi denne siden og datoen øverst før endringen trer i kraft. Siden er en del av det offentlige prosjektet, så hver endring kan sees i <a href=\"https://github.com/plainphone/plainphone/commits/main/site/content\">historien på GitHub</a>.",
        ],
      },
    ],
  },
  setup: {
    path: "/nb/setup/",
    title: "Sett opp en telefon: Plainphone",
    h1: "Sett opp en telefon",
    description: "Konfigurer Plainphone på en ny Android-telefon eller en som allerede er i bruk, med en privat oppsettkode fra dashbordet.",
    lead: "Du trenger en Android 10 eller nyere telefon og dashbordet åpent på en annen enhet.",
    question: "Er telefonen ny eller allerede i bruk?",
    strong: "Den er ny eller tilbakestilt",
    strongHelp: "Anbefalt. Plainphone kan beskytte flere innstillinger på en fersk telefon.",
    strongLanguage: "Velg språk for telefonen før du viser QR-koden. Android bruker språket under oppsettet. Du kan senere endre språket i Plainphone i telefoninnstillingene på dashbordet.",
    light: "Den er allerede i bruk",
    lightHelp: "Behold telefonens data og slå på beskyttelse i Android-innstillingene.",
    startStrong: "Start oppsettet for en ny eller tilbakestilt telefon",
    startLight: "Start oppsettet for en telefon som er i bruk",
    stepsLink: "Se trinnene",
    start: "I dashbordet sier du hvem telefonen er for og oppretter en oppsettkobling.",
    lightSteps: [
      ["Åpne nedlastingen på telefonen", "Skann koden fra dashbordet med telefonens kamera, eller åpne den private lenken i Chrome på den telefonen.", "lightScan"],
      ["Installer Plainphone", "Last ned appen og åpne filen. Hvis Android blokkerer det, trykker du på Innstillinger, slår på Tillat fra denne kilden, går tilbake og trykker på Installer.", "download"],
      ["Gå tilbake til Chrome og trykk på Åpne Plainphone", "Velg Barn eller Meg selv på telefonen. Sjekk den maskerte kontoen og husstanden, velg deretter en PIN-kode på 6 til 12 sifre og skriv den inn to ganger. Følg instruksjonene for å fullføre oppsettet.", "permissions"],
    ],
    lightHelpItems: [
      ["Android sier at en innstilling er begrenset", "På Android 13 eller nyere kan dette påvirke telefonappen, meldingsappen eller vakten. Åpne appinformasjon fra Plainphone. Trykk på ⋮ (øverst til høyre), og deretter Tillat begrensede innstillinger. Gå tilbake til Plainphone og prøv igjen."],
      ["Jeg har satt opp feil telefon", "Trykk på Angre oppsett i Plainphone innen ti minutter etter fullført lysmodusoppsett. Dette slår Plainphone av og fjerner telefonen fra dashbordet når den kan kobles til."],
      ["Android ber om å starte en VPN-tilkobling", "Trykk på OK. Det er slik Plainphone sjekker nettadresser mot nettfilteret ditt."],
      ["Jeg åpnet appen fra installasjonsprogrammet", "Gå tilbake til Chrome og trykk på Åpne Plainphone på oppsettsiden. Hvis du allerede har skrevet inn en PIN-kode på telefonen, bruk den samme PIN-koden i dashbordet."],
    ],
    nextTitle: "Når telefonen er koblet til",
    next: "Legg til kontakter i dashbordet, velg apper fra katalogen eller angi skoletider.",
    steps: [
      {
        title: "Tilbakestill telefonen",
        body: [
          "På en telefon må du tilbakestille, sikkerhetskopiere alt du vil beholde, og velg deretter Innstillinger → System → Tilbakestill → Slett alle data. Vent til velkomstskjermen vises.",
          "Menynavnene varierer litt mellom merkene. Hvis en Google-konto er på telefonen, fjern den først (Innstillinger → Kontoer), eller telefonen ber om den etter tilbakestillingen.",
        ],
        fig: "reset",
      },
      {
        title: "Trykk på velkomstskjermen 6 ganger",
        body: [
          "På den første velkomstskjermen trykker du raskt på det samme tomme stedet 6 ganger på rad. Ikke trykk på Start. En QR-leser åpnes. På noen telefoner ber den først om å laste den ned.",
        ],
        fig: "welcome",
      },
      {
        title: "Skann QR-koden",
        body: [
          "Skann koden fra dashbordet, og velg deretter et Wi-Fi-nettverk. Telefonen laster ned Plainphone. Når Plainphone åpnes, bekrefter du hvem sin telefon det er og kontrollerer dashbordkontoen som vises på telefonen.",
          "Hvis telefonen sier at den vil bli administrert av en organisasjon, er det Plainphone. Godta: det er slik låsen fungerer.",
        ],
        fig: "scan",
      },
      {
        title: "Bare Android 10 til 13: Angi standard telefonapp",
        body: [
          "Etter at du har bekreftet dashbordkontoen, spør telefonen <em>Set Plainphone som standard telefonapp?</em> Trykk på <strong>Set as default</strong>. Gikk du glipp av det? Åpne Plainphone-appen og den spør igjen.",
          "På Android 14 og nyere skjer dette av seg selv.",
        ],
        fig: "dialog",
      },
      {
        title: "Tillat at Plainphone kjører i bakgrunnen",
        body: ["Trykk på <strong>Continue</strong> og gi deretter tillatelse i Android, slik at Plainphone kan oppdatere seg selv på en trygg måte. Hvis du hopper over trinnet, kan du åpne Plainphone igjen for å få spørsmålet på nytt."],
      },
    ],
    figs: {
      lightScan: "Et telefonkamera som rammer inn en oppsettkode.",
      download: "En telefonskjerm med en nedlastingspil.",
      permissions: "En telefonskjerm med to innstillingsbrytere.",
      reset: "En tegning av en telefon som viser en innstillingsliste, med raden for sletting av alle data merket.",
      welcome: "En tegning av en telefon på den første velkomstskjermen. Seks trykk på samme tomme sted, merket \"6×\".",
      scan: "To tegninger av en telefon. På den første rammer en QR-leser en QR-kode. På den andre, en liste over Wi-Fi-nettverk med ett valgt.",
      dialog: "En tegning av en telefon med en dialogboks som har to knapper, \"Angi som standard\" og \"Avbryt\".",
    },
    drawing: { taps: "6×", set: "Sett som standard", cancel: "Kansellere" },
    troubleTitle: "Hvis noe går galt",
    trouble: [
      [
        "QR-koden er utløpt eller fungerer ikke",
        "En kode fungerer én gang, og i 24 timer. Åpne telefonen i dashbordet og velg <strong>Vis oppsett-QR-koden</strong> for å få en ny. En ny kode stopper den gamle fra å fungere.",
      ],
      [
        "Telefonen sier \"Kan ikke konfigurere enheten\"",
        "Sjekk at telefonen har Android 10 eller nyere (Innstillinger → Om telefonen). Eldre telefoner kan ikke brukes.",
      ],
      [
        "Telefonen viser en kode i stedet for å koble til",
        "I dashbordet velger du <strong>Legg til telefon</strong>, deretter <strong>Skriv inn koden</strong> nederst, og skriv inn koden telefonen viser.",
      ],
      [
        "Å trykke 6 ganger gjør ingenting",
        "Telefonen må være på sin aller første velkomstskjerm. Trykk raskt på ett sted i midten, og ikke trykk på Start.",
      ],
    ],
    help: "Fortsatt fast? <a href=\"https://github.com/plainphone/plainphone/issues\">Åpne et problem på GitHub</a>.",
    testedTitle: "Testede telefoner",
    tested: {
      caption: "Telefoner som Plainphone er satt opp på",
      cols: ["Telefon", "Android", "Resultat"],
      rows: [["OnePlus 5T (A5010)", "Android 10", "Fungerer"]],
      body: [
        "Fungerer betyr at oppsett, låsen og tilkoblingen til dashbordet bekreftes på denne telefonen. Den har ikke vært gjennom hele bypass-sjekklisten ennå.",
        "Android 14 eller nyere anbefales. Den gjør alt av seg selv og låser telefonappen i Innstillinger.",
        "Android 10 til 13 har ett kjent gap: barnet kan bytte til den innebygde telefonappen i Innstillinger. Samtaler filtreres ikke før Plainphone velges igjen. Dashbordet viser det innen 15 minutter.",
      ],
    },
  },
  footer: {
    maintained: "Plainphone vedlikeholdes av <a href=\"https://mahoje.dk\">Mahoje</a> i Danmark.",
    setup: "Veiledning: <a href=\"/nb/setup/\">Konfigurer en telefon</a>.",
    privacy: "Nettstedet setter ingen informasjonskapsler og har ingen reklamesporing, bare anonym besøksstatistikk på vår egen server. <a href=\"/nb/privacy/\">Personvernerklæring</a>.",
    license: "Kode under <a href=\"https://github.com/plainphone/plainphone/blob/main/LICENSE\">Apache-2.0</a>. Skrifttyper: Schibsted Grotesk og IBM Plex Mono, <a href=\"/fonts/OFL.txt\">SIL OFL</a>.",
  },
  notFound: {
    title: "Siden ikke funnet",
    body: "Det er ingenting på denne adressen.",
    back: "Gå til forsiden",
  },
};
