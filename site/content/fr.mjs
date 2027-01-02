// SPDX-License-Identifier: Apache-2.0
// Machine-translated French copy. Needs native review. Strings may contain trusted inline HTML (links, <em>).
export default {
  lang: "fr",
  path: "/fr/",
  title: "Plainphone | Contrôle parental Android et un téléphone plus simple",
  description: "Configurez un Android comme premier téléphone de votre enfant ou comme téléphone plus simple pour vous-même. Gardez les appels et les applis essentielles, et choisissez quelles applis et sites limiter.",
  ogAlt: "Plainphone : Votre téléphone, sans le bruit. Appels, messages et appareil photo sont activés ; les réseaux sociaux et le store sont désactivés.",
  landing: {
    setup: "Configuration",
    faq: "FAQ",
    menu: "Menu",
    start: "Commencer",
    guide: "Comment le configurer",
    code: "Voir le code",
    security: "Sécurité",
    help: "Produit et aide",
    project: "Projet",
    languages: "Langues",
    day: ["Le premier jour avec Plainphone", "Choisissez le mode fort ou léger dans le tableau de bord parent.", "Choisissez qui utilisera le téléphone.", "Suivez le guide de configuration et associez le téléphone.", "Convenez des règles ensemble et essayez un appel et les applis dont vous avez besoin."],
    childSees: "Le téléphone montre quelles applis sont disponibles et combien de temps reste pour les applis avec une limite. Il indique à votre enfant quand le temps est écoulé et affiche une notification quand il envoie sa position.",
    privacyNote: "Pas de cookies ni de suivi publicitaire sur ce site. Nous comptons les visites de façon anonyme sur notre propre serveur dans l’UE.",
    status: "État",
    groups: {
      gettingStarted: "Pour commencer",
      safety: "Sécurité",
      privacy: "Confidentialité",
      price: "Prix",
      technical: "Technique",
      selfHosting: "Auto-hébergement",
    },
    questions: [
      ["gettingStarted", "Quels téléphones fonctionnent ?", "Commencez avec Android 10 ou plus récent. Consultez le guide de configuration pour le modèle testé et les limites selon votre version d’Android."],
      ["gettingStarted", "Puis-je garder les applis scolaires, Aula, MitID ou BankID ?", "Vous pouvez autoriser les applis dont un enfant a besoin. Aula et MitID sont dans le catalogue danois. Testez la connexion et les fonctions essentielles sur votre téléphone avant de vous y fier, y compris pour BankID."],
      ["gettingStarted", "Puis-je utiliser Plainphone comme téléphone simple ?", "Oui. Gardez les appels, SMS et les applis dont vous avez besoin, et laissez les applis distrayantes hors de la liste. Choisissez Moi-même si vous configurez votre propre téléphone."],
      ["safety", "Et si le téléphone est perdu ?", "Si Localiser est activé, vous pouvez demander sa position. Le téléphone a besoin d’une connexion pour envoyer une nouvelle position. Vérifiez l’horodatage pour voir quand la position a été mise à jour."],
      ["safety", "Mon enfant peut-il encore appeler le 112 ?", "Oui. Plainphone autorise toujours le 112. Android place l’appel d’urgence."],
      ["safety", "Et si je change d’avis ?", "Libérez le téléphone dans le tableau de bord parent et attendez que le téléphone en ligne confirme. Vous pouvez ensuite retirer Plainphone ou réinitialiser le téléphone dans Android. Sauvegardez vos fichiers avant une réinitialisation."],
      ["privacy", "Quelles données gardez-vous et combien de temps ?", "Nous conservons les détails du compte et les règles des téléphones tant que vous utilisez le service. Les demandes tranchées sont normalement gardées 30 jours et nous conservons 30 sauvegardes nocturnes de la base. Si la localisation est activée, nous ne stockons que la dernière position. Voir la politique de confidentialité pour la liste complète."],
      ["privacy", "Comment supprimer mes données ?", "Dans Réglages, choisissez Supprimer mon compte. Les foyers partagés gardent leurs téléphones et règles pour les autres membres. Si vous êtes le seul membre d’un foyer avec un téléphone Moi-même, retirez d’abord ce téléphone via sa clé. La politique de confidentialité explique quand les sauvegardes expirent."],
      ["privacy", "Qui est derrière Plainphone ?", "Mahoje au Danemark (CVR 39413892) maintient le projet et opère le service hébergé. Le code source est public."],
      ["technical", "Quel effet sur la batterie ?", "Il se synchronise en arrière-plan. Le filtre web et la localisation facultative peuvent aussi consommer de la batterie. Nous n’avons pas d’estimation d’autonomie. Certains téléphones nécessitent un changement des réglages batterie Android pour une sync fiable."],
      ["technical", "Les règles fonctionnent-elles hors ligne ?", "Le téléphone garde les dernières règles reçues. Il a besoin d’une connexion pour recevoir des changements ou envoyer une nouvelle position."],
      ["selfHosting", "Puis-je héberger Plainphone moi-même ?", "Oui. Le guide d’auto-hébergement couvre Docker, PostgreSQL, HTTPS et l’e-mail pour la connexion. Le filtre web nécessite un service DNS séparé."],
    ],
  },
  skip: "Aller au contenu",
  nav: { label: "Principal", source: "Code source", language: "Langue" },
  status: "Alpha. Essayez-le sur un téléphone de rechange.",
  compatibility: {
    path: "/fr/apps/",
    title: "Mon appli fonctionne-t-elle avec Plainphone ?",
    description: "Vérifiez si une appli Android fonctionne avec Plainphone et voyez quels sites le filtre web bloque par défaut.",
    lead: "Trouvez des applis Android et vérifiez quels sites le filtre web bloque par défaut.",
    label: "Appli ou site",
    hint: "Essayez MitID ou youtube.com. Les noms de paquets et les liens collés fonctionnent aussi.",
    catalog: "Applis du catalogue",
    websites: "Sites connus",
    noApps: "Aucune correspondance dans le catalogue. Vous pouvez quand même autoriser d’autres applis Android sur le téléphone.",
    noWebsites: "Aucun site connu ne correspond. Le statut de filtre par défaut est inconnu.",
    limits: "Les entrées du catalogue aident à trouver et ajouter des applis. Une appli peut utiliser plusieurs domaines, et cette liste ne couvre que des sites sélectionnés. Les réglages de chaque téléphone et les changements de listes de filtres peuvent affecter ce qui s’ouvre.",
    filters: {
      social: "Réseaux sociaux · bloqués par défaut sur les deux profils.",
      adult: "Contenu pour adultes · bloqué par défaut sur les deux profils.",
      gambling: "Jeux d’argent · bloqués par défaut sur les deux profils.",
      games: "Jeux · bloqués par défaut sur les deux profils.",
      dating: "Rencontres · bloquées par défaut sur les deux profils.",
      video: "Vidéo · bloquée par défaut sur les deux profils.",
      youtube: "Vidéo · mode restreint strict par défaut sur le téléphone d’un enfant et mode restreint modéré par défaut sur un téléphone géré soi-même.",
      tracking: "Pubs et suivi · bloqués par défaut sur les deux profils.",
      help: "Informations de santé · toujours accessibles via le filtre web.",
    },
  },
  hero: {
    title: "Votre téléphone, sans le bruit.",
    lead: "Plainphone transforme un téléphone Android en un téléphone avec appels, SMS et les applis que vous choisissez.",
  },
  who: {
    title: "Pour qui",
    paths: [
      {
        id: "child",
        title: "Pour mon enfant",
        body: "Choisissez ensemble les applis et les contacts approuvés. Donnez plus de liberté à votre enfant à mesure qu’il grandit.",
      },
      {
        id: "self",
        title: "Pour moi-même",
        body: "Utilisez Moi-même pour mettre un délai sur les changements de règles ou demander à une personne de confiance de les approuver, y compris par QR code. Vous pouvez annuler un changement en attente.",
      },
    ],
  },
  how: {
    title: "Comment ça marche",
    lead: "Il vous faut Android 10 ou plus récent. Choisissez un mode de configuration pour votre téléphone.",
    steps: [
      {
        title: "Mode fort",
        body: "Commencez avec un téléphone neuf ou réinitialisé pour rendre les règles plus difficiles à contourner.",
      },
      {
        title: "Mode léger",
        body: "Gardez votre configuration existante et utilisez des limites d’applis avec une protection plus douce.",
      },
    ],
    guide: "Ouvrir le guide de configuration",
    available: "Disponible maintenant : contacts approuvés, filtre web par catégories, et historique facultatif des SMS, appels et contacts. Vous pouvez aussi utiliser l’adresse de filtre du téléphone sur un routeur ou un VPN. Les mises à jour du téléphone et les sauvegardes serveur sont prises en charge.",
    note: "SOS : votre enfant peut maintenir un bouton pour envoyer un SOS urgent ou une demande d’aide. Les parents reçoivent la position si le partage est activé, et si le téléphone est hors ligne il peut envoyer un SMS à la place. Le 112 est sur le même écran.",
  },
  open: {
    title: "Code source ouvert",
    body: "Le code source de Plainphone est public sous licence Apache-2.0.",
    github: "Voir le code sur GitHub",
    issues: "Signaler un bug publiquement ou proposer un changement",
    privateReport: "Signaler une faille de sécurité ou de confidentialité en privé",
    contribute: "Lire le guide de contribution",
  },
  hosting: {
    title: "Le faire tourner sur votre propre serveur",
    body: "Il vous faut Docker avec PostgreSQL, une adresse HTTPS et SMTP pour les e-mails de connexion. Le téléphone Android se connecte à votre serveur pendant la configuration. Ouvrez le tableau de bord parent à votre propre adresse, ou compilez l’appli parent native avec cette adresse. Faites tourner un service DNS séparé si vous voulez le filtre web.",
    guide: "Lire le guide d’auto-hébergement",
  },
  price: {
    title: "Prix",
    body: "Plainphone est gratuit aujourd’hui. Le faire tourner sur votre propre serveur et garder un téléphone entièrement protégé sur notre service hébergé restera toujours gratuit. Plus tard, nous facturerons les téléphones supplémentaires sur notre service. Nous préviendrons les premiers utilisateurs bien à l’avance.",
    items: [
      {
        q: "Combien ça coûte ?",
        a: "C’est gratuit aujourd’hui. Plus tard, seuls les téléphones supplémentaires sur notre service hébergé coûteront de l’argent.",
      },
      {
        q: "Qu’est-ce qui restera toujours gratuit ?",
        a: "L’auto-hébergement et un téléphone entièrement protégé sur notre service hébergé.",
      },
      {
        q: "Et si je le fais tourner sur mon propre serveur ?",
        a: "Plainphone ne vous facture rien. Vous couvrez votre propre serveur et les services que vous utilisez.",
      },
    ],
  },
  privacySummary: {
    title: "Confidentialité",
    body: "Ce site n’utilise ni cookies ni suivi publicitaire. Nous comptons seulement les visites, de façon anonyme et sur notre propre serveur dans l’UE. Plainphone n’affiche pas de publicité et ne vend jamais vos données.",
    link: "Lire la politique de confidentialité",
  },
  phones: {
    title: "Téléphones testés",
    body:
      "Un pour l’instant : un OnePlus 5T sous Android 10. La configuration, le verrouillage et la connexion au tableau de bord fonctionnent, comme le montre le <a href=\"/fr/setup/#tested\">guide de configuration</a>. Il n’a pas encore passé notre <a href=\"https://github.com/plainphone/plainphone/blob/main/docs/bypass-checklist.md\">liste de contournement</a> sur du vrai matériel, et un téléphone n’est pleinement testé qu’après avoir réussi chaque test de cette liste. En attendant, considérez Plainphone comme une expérience.",
  },
  faq: {
    title: "Questions",
    items: [
      {
        group: "gettingStarted",
        q: "Ça marche sur iPhone ?",
        a: "Pas encore. Le téléphone qui suit les règles doit être un Android. Le support iPhone est prévu. Les parents peuvent utiliser le tableau de bord parent dans n’importe quel navigateur, y compris Safari sur iPhone. L’appli parent pour iPhone et Android n’est pas encore dans les stores.",
      },
      {
        group: "safety",
        q: "Peut-on le contourner ?",
        a: "Le mode fort rend les changements plus difficiles en protégeant les réglages Android et l’installation d’applis. Le mode léger utilise des autorisations que l’on peut retirer, donc plus facile à désactiver. Essayez la configuration sur votre propre téléphone avant de vous y fier. Une réinitialisation d’usine hors des Réglages Android peut encore effacer le téléphone et retirer Plainphone. Avec la protection contre la réinitialisation en place et active sur ce téléphone, la configuration peut exiger le compte Google parent associé avant de pouvoir réutiliser le téléphone.",
      },
      {
        group: "safety",
        q: "Et WhatsApp, Snapchat et les autres messageries ?",
        a: "Les messageries restent masquées sauf si vous les autorisez, et les contacts approuvés couvrent appels et SMS, pas ce qui se passe dans ces applis. Si toute une classe est sur une appli, le logiciel ne résoudra pas ça. En parler avec les autres parents le fait souvent.",
      },
    ],
  },
  why: {
    path: "/fr/why/",
    h1: "Pourquoi Plainphone fonctionne ainsi",
    lead: "Plainphone est pour les familles qui veulent que leur enfant ait un téléphone en attendant de lui donner un smartphone complet. La recherche nous aide à choisir quoi construire.",
    sections: [
      ["Coucher", "Avoir un téléphone dans la chambre est lié à un moins bon sommeil chez les enfants et les adolescents. L’horaire de coucher de Plainphone limite les applis disponibles, et le téléphone reste silencieux : seuls les parents, le 112 et les lignes d’écoute sonnent. Vous pouvez désactiver cela. L’autorité sanitaire danoise recommande de laisser le téléphone hors de la chambre."],
      ["Ce que la recherche peut nous dire", "De grandes études trouvent de petits liens moyens entre usage des technologies et bien-être. Une revue des National Academies a trouvé trop peu de preuves pour établir un effet causal des réseaux sociaux sur la santé des adolescents dans toute la population. Nous ne savons pas si un téléphone restreint comme Plainphone améliore le bien-être. La commission danoise sur le bien-être recommande d’attendre 13 ans pour un smartphone ou une tablette propre à l’enfant."],
      ["Temps scolaire", "Vous choisissez quand l’horaire s’applique et quelles applis sont disponibles. La recherche sur les règles de téléphone à l’école est mitigée, et nous ne savons pas si un horaire de ce type améliore le bien-être."],
      ["Filtrage web", "Une fois configuré, le filtre bloque les requêtes vers les adresses web des catégories que vous choisissez. Il peut réduire une partie de l’exposition, et des études ont trouvé peu de preuves que les filtres changent la fréquence à laquelle les adolescents croisent du contenu sexuel. Les filtres peuvent aussi bloquer des informations utiles sur la santé. Parlez avec votre enfant de ce qu’il pourrait rencontrer."],
      ["Confidentialité, aide et indépendance croissante", "Les enfants devraient pouvoir comprendre les règles, voir quand leur position est partagée et joindre de l’aide en privé. Nous utilisons ces principes pour concevoir Plainphone. Revenez sur les règles ensemble à mesure que votre enfant grandit."],
      ["Pour les adultes", "Dans une courte étude d’une autre appli, une pause et la possibilité d’annuler ont donné aux gens une chance de changer d’avis avant d’ouvrir une appli. Les gens annulaient moins souvent au fil de l’étude. C’est une raison de rendre l’annulation facile quand nous concevons une pause."],
    ],
    sourcesTitle: "Sources",
    sources: [
      ["Carter et al. sur les appareils et le sommeil", "https://doi.org/10.1001/jamapediatrics.2016.2341"],
      ["Conseils de l’autorité sanitaire danoise sur l’écran", "https://www.sst.dk/vidensbase/forebyggelse/anbefalinger-om-brug-af-skaerm"],
      ["Recommandations de la commission danoise sur le bien-être", "https://regeringen.dk/aktuelt/nyheder/2025/trivselskommissionens-anbefalinger-er-klar/"],
      ["Revue des National Academies sur les réseaux sociaux et la santé des adolescents", "https://www.nationalacademies.org/read/27396/chapter/2"],
      ["Orben et Przybylski sur la technologie numérique et le bien-être", "https://www.nature.com/articles/s41562-018-0506-1"],
      ["Goodyear et al. sur les règles de téléphone à l’école", "https://doi.org/10.1016/j.lanepe.2025.101211"],
      ["Przybylski et Nash sur le filtrage Internet", "https://pubmed.ncbi.nlm.nih.gov/29995533/"],
      ["Richardson et al. sur les filtres et l’accès aux infos santé", "https://doi.org/10.1001/jama.288.22.2887"],
      ["Lignes directrices de la Commission européenne sur les mineurs", "https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=CELEX%3A52025XC05519"],
      ["Comité des droits de l’enfant de l’ONU, Observation générale n° 25", "https://www.ohchr.org/en/documents/general-comments-and-recommendations/general-comment-no-25-2021-childrens-rights-relation"],
      ["Grüning et al. sur l’appli one sec", "https://www.pnas.org/doi/10.1073/pnas.2213114120"],
    ],
  },
  privacy: {
    path: "/fr/privacy/",
    title: "Politique de confidentialité : Plainphone",
    description:
      "Ce que Plainphone stocke sur vous et les téléphones que vous gérez, combien de temps, qui d’autre est impliqué, et comment nous demander de corriger ou supprimer.",
    h1: "Politique de confidentialité",
    updated: "Dernière mise à jour le 2 janvier 2027",
    lead:
      "Plainphone garde aussi peu que possible, aussi peu longtemps que possible. Cette page dit ce que cela signifie en pratique. Elle est écrite pour être lue, pas pour cacher des choses.",
    status:
      "Plainphone est encore jeune. L’appli parent, le serveur, le filtre web et l’appli Plainphone sur le téléphone fonctionnent ensemble, mais ce n’est pas encore prêt pour un usage quotidien. Quand ce que Plainphone stocke change, cette page change en premier.",
    tocLabel: "Sur cette page",
    short: {
      title: "La version courte",
      list: [
        "Ce site ne pose pas de cookies et n’a pas de suivi publicitaire. Nous comptons les visites de façon anonyme avec Umami sur notre propre serveur dans l’UE. La statistique ne stocke pas d’adresses IP.",
        "L’appli parent stocke votre adresse e-mail et les règles que vous définissez pour chaque téléphone. Quand un téléphone est retiré, tout ce qui est stocké à son sujet est supprimé.",
        "La localisation, quand elle est activée, n’est que la dernière position connue du téléphone. Il n’y a pas d’historique.",
        "Le filtre web ne conserve pas de liste des sites visités par un téléphone.",
        "Nous ne vendons pas de données, n’affichons pas de publicité et ne construisons pas de profils.",
        `Pendant l’alpha, nous conservons les données du service de test sur app.plainphone.org. Nous ne les effaçons jamais sans au moins 30 jours de préavis.`,
      ],
    },
    sections: [
      {
        id: "controller",
        title: "Qui est responsable",
        body: [
          `Plainphone est un projet open source maintenu par <a href="https://mahoje.dk">Mahoje</a> au Danemark. Nous sommes responsables des données du service hébergé : l’appli parent sur app.plainphone.org et le filtre web sur dns.plainphone.org.`,
          `Pour tout ce qui concerne vos données, comme une copie ou une suppression, écrivez à <a href="mailto:privacy@plainphone.org">privacy@plainphone.org</a>. Pour des questions qui ne sont pas personnelles, vous pouvez aussi ouvrir une issue sur <a href="https://github.com/plainphone/plainphone/issues">github.com/plainphone/plainphone/issues</a>, mais les issues sont publiques : n’y mettez pas de détails personnels comme votre adresse e-mail. Les problèmes de sécurité passent par le formulaire privé décrit dans <a href="https://github.com/plainphone/plainphone/blob/main/SECURITY.md">SECURITY.md</a>.`,
        ],
      },
      {
        id: "why",
        title: "Pourquoi nous utilisons vos données",
        body: [
          "Nous les utilisons pour faire tourner Plainphone pour vous : vous connecter, appliquer les règles que vous définissez aux téléphones que vous gérez, et garder le service en état de marche et sûr. La base légale est l’accord entre vous et le service (RGPD article 6(1)(b)) et notre intérêt légitime pour la sécurité et la prévention des abus (article 6(1)(f)). Pour une personne invitée par quelqu’un d’autre, c’est la demande de cette personne avec notre intérêt à la livrer (article 6(1)(f)). Nous n’utilisons les données pour rien d’autre.",
        ],
      },
      {
        id: "account",
        title: "Votre compte",
        body: [
          "Vous vous connectez avec votre adresse e-mail et un lien que nous vous envoyons. Il n’y a pas de mot de passe. Nous stockons :",
          {
            list: [
              "votre adresse e-mail et votre langue (anglais, danois, suédois, norvégien bokmål, allemand ou français)",
              "le lien de connexion que vous avez demandé : votre adresse e-mail, une date d’expiration et un hash du lien. Il est supprimé environ un jour après expiration, aussi quand aucun compte n’existe pour cette adresse",
              "votre session : un hash de la clé que votre navigateur détient et quand elle se termine (60 jours au plus, ou à la déconnexion). Nous ne stockons pas votre adresse IP ni votre appareil",
              "votre foyer : son nom, qui en fait partie, et les invitations que vous avez envoyées, avec l’adresse invitée et la date d’expiration. Une invitation est supprimée quand elle est acceptée, et un jour après expiration",
            ],
          },
          "Tout le monde dans un foyer peut voir les adresses e-mail des autres et gérer tous ses téléphones. Les liens de connexion, sessions et clés utilisées par les téléphones sont stockés sous forme de hash.",
        ],
      },
      {
        id: "phones",
        title: "Téléphones et règles",
        body: [
          "Un parent, ou un adulte pour son propre téléphone, ajoute un téléphone en saisissant le code qu’il affiche. Les enfants n’ont pas de compte et ne sont jamais invités à donner une adresse e-mail. Pour chaque téléphone, nous stockons ce que l’adulte configure :",
          {
            list: [
              "le nom que l’adulte donne au téléphone, s’il s’agit du téléphone d’un enfant ou du propre téléphone d’un adulte, son fuseau horaire et quand il a contacté le serveur pour la dernière fois",
              "la langue choisie pour Plainphone sur le téléphone, si l’adulte en choisit une",
              "quelques faits courts que le téléphone signale à l’association, comme son modèle et sa version d’Android, et son dernier état : niveau de batterie, version de l’appli, si le verrouillage est intact et quelle adresse de filtre web il utilise. Chaque rapport remplace le précédent",
              "si vous activez la protection contre la réinitialisation, votre foyer conserve votre identifiant numérique de compte Google et quand il a été associé. Déconnectez-le dans les réglages du foyer pour le supprimer, ou supprimez votre compte Plainphone. Nous ne stockons pas votre adresse e-mail Google ni de jetons de connexion pour cette fonction",
              "pour un téléphone en mode fort, la dernière vérification système, y compris si le bootloader est verrouillé, le niveau du correctif de sécurité et l’heure de la vérification. Chaque vérification remplace la précédente, et retirer le téléphone la supprime. Nous ne gardons pas sa chaîne de certificats",
              "les applis sur le téléphone (nom et nom de paquet) et lesquelles sont autorisées",
              "contacts approuvés : les noms et numéros qu’un parent saisit dans l’appli parent. Le serveur ne détient rien d’autre des contacts du téléphone",
              "réglages du filtre web : quelles catégories sont bloquées, et les domaines que le parent autorise ou bloque",
              "temps scolaire et coucher, et les applis autorisées pendant ces périodes",
              "sur le propre téléphone d’un adulte : les réglages de la clé (un délai, ou l’adresse e-mail d’une personne de confiance) et les changements qui attendent la clé. Un changement appliqué, annulé ou refusé est gardé 30 jours puis supprimé",
              "demandes envoyées par le téléphone : une appli de sa liste, ou un contact (nom et numéro) que quelqu’un sur le téléphone demande d’ajouter. Chaque demande est gardée tant qu’elle est ouverte, et 30 jours après qu’un parent l’a autorisée ou refusée",
              "après combien d’heures de silence le téléphone compte comme silencieux (un réglage par téléphone, partagé par ses parents), et pour chaque parent s’il veut des notifications à ce sujet",
            ],
          },
          "Une personne de confiance que vous nommez reçoit un e-mail. Une fois connectée, elle peut voir le nom du téléphone, ce qui est demandé, et votre adresse e-mail.",
        ],
      },
      {
        id: "children",
        title: "Enfants",
        body: [
          "Les enfants ne créent pas de comptes. C’est un parent qui le fait, et le parent décide de ce qui est stocké sur le téléphone de l’enfant. Nous ne collectons pas sciemment de données directement auprès d’un enfant, nous n’affichons pas de publicité, et nous ne construisons pas de profils d’enfants. Les données les plus sensibles sur le téléphone d’un enfant sont sa dernière position connue et sa liste de contacts approuvés. Nous suggérons de dire à votre enfant ce que le téléphone partage, et pourquoi.",
        ],
      },
      {
        id: "location",
        title: "Localisation",
        body: [
          "La localisation est un réglage par téléphone, avec quatre choix : désactivée ; seulement quand un parent appuie sur Localiser ; sur Localiser et quand « Ça va ? » reste sans réponse ; ou toujours activée, toutes les cinq minutes, pendant une durée choisie par le parent (une heure, aujourd’hui ou une semaine), après quoi elle revient toute seule à Localiser et « Ça va ? ». Le téléphone d’un enfant commence avec Localiser et « Ça va ? », pas toujours activée. Le propre téléphone d’un adulte commence avec la localisation désactivée, et l’activer est le choix du propriétaire. Un parent peut la changer à tout moment.",
          "Le téléphone est transparent. Chaque fois qu’il envoie une seule position (Localiser, ou un « Ça va ? » sans réponse), il affiche un court avis. Quand la localisation est toujours activée, le téléphone l’indique tout le temps, dans une notification et sur l’écran de Plainphone. L’enfant peut ouvrir « Que peuvent voir mes parents ? » sur le téléphone : cela explique le réglage actuel et liste chaque envoi de position des 30 derniers jours. Cette liste reste sur le téléphone.",
          "« Ça va ? » demande à l’enfant de répondre dans un délai choisi par le parent. S’il répond, aucune position n’est envoyée. Si personne ne répond à temps, le téléphone envoie une position. « Faire sonner le téléphone » joue une alarme et vibre au plus cinq minutes ; cela n’envoie aucune position. Le serveur garde une sonnerie ou une question (horaires et réponse, et le numéro approuvé pour « Appelle-moi ») un jour après la fin, puis la supprime.",
          "Un enfant peut envoyer un SOS avec une heure, un niveau de batterie et une position quand la localisation est activée. Les parents peuvent en accuser réception. L’historique SOS, y compris l’accusé et la position, est supprimé après 30 jours ou quand le téléphone est retiré. Quand le serveur est injoignable, un SMS de secours peut inclure un lien de carte. Les notifications natives passent par Expo et Apple ou Google. Les coordonnées de carte ne sont envoyées à Google Maps que quand un parent ouvre le lien.",
          "Le serveur ne garde que la dernière position : coordonnées, précision et heure. Chaque nouvelle position remplace l’ancienne, et aucun historique n’est conservé. Désactiver la localisation, ou retirer le téléphone, supprime la position stockée.",
          "Le tableau de bord montre la position sur une carte. Les tuiles viennent d’OpenFreeMap (tiles.openfreemap.org, données OpenStreetMap), donc les charger indique à OpenFreeMap approximativement quelle zone est regardée, avec l’adresse IP du parent. La carte n’est chargée que sur la page de localisation. L’appli Plainphone Parent n’affiche aucune carte tant que le parent n’appuie pas sur Afficher la carte, puis mémorise ce choix sur cet appareil jusqu’à Masquer la carte. Pendant que la carte est affichée, l’appli récupère neuf tuiles autour de la position depuis les serveurs de tuiles de la Fondation OpenStreetMap (tile.openstreetmap.org). Chaque requête ne contient que le niveau de zoom et le numéro de tuile, ce qui réduit la position à un carré d’environ 170 m à 5 km de côté selon la précision, avec l’adresse IP du parent et le nom et la version de l’appli. Aucun détail de compte, nom ou coordonnées exactes n’est envoyé. La politique de confidentialité de la Fondation OpenStreetMap s’applique à ces requêtes (osmfoundation.org/wiki/Privacy_Policy). Si un parent choisit « Y aller » avec Google Maps ou Apple Maps, ou copie la position, les coordonnées vont à cette appli, et sa propre politique s’applique ensuite.",
        ],
      },
      {
        id: "filter",
        title: "Le filtre web",
        body: [
          "Chaque téléphone reçoit sa propre adresse sur notre service DNS de filtrage (dns.plainphone.org). C’est ainsi que le filtre web fonctionne dans toutes les applis. L’adresse contient un ClientID aléatoire, pas votre nom, numéro ou identifiant d’appareil. Pour répondre, le filtre voit quels domaines le téléphone demande. Il ne les enregistre pas :",
          {
            list: [
              "Pas de journal de requêtes. Il est désactivé, et les téléphones en sont aussi exclus au cas où il serait activé par erreur.",
              "Pas d’adresses IP. L’adresse du téléphone est tronquée avant d’atteindre les statistiques du filtre.",
              "Compteurs seulement : le nombre de recherches et de blocages, les domaines les plus demandés et les ClientID les plus actifs, en totaux. Ils sont supprimés après 24 heures.",
              "Les réglages du filtre pour chaque téléphone (ClientID, profil, domaines autorisés et bloqués) sont gardés jusqu’au retrait du téléphone.",
            ],
          },
          "Plainphone garde les appels et les SMS aux lignes d’écoute, ainsi que l’activité de l’écran Aide, hors des rapports aux parents. Android peut encore garder les appels et conversations SMS récents sur le téléphone. Les recherches de domaines d’aide et de santé protégés sont exclues des statistiques du filtre.",
          `Les recherches autorisées sont transmises via des connexions chiffrées à Quad9 (Suisse), avec Cloudflare en secours. Ils voient le domaine et l’adresse de notre serveur, jamais celle du téléphone, et aucune partie de l’IP du téléphone n’est transmise. Les détails techniques sont dans <a href="https://github.com/plainphone/plainphone/blob/main/docs/privacy.md">docs/privacy.md</a>.`,
        ],
      },
      {
        id: "email",
        title: "E-mail",
        body: [
          "Nous n’envoyons des e-mails que pour faire tourner le service : liens de connexion, invitations, messages destinés à une personne de confiance, et une alerte quand un téléphone signale qu’un réglage requis a été désactivé ou qu’il est silencieux depuis longtemps. Pas de newsletters ni de publicité. Le mail part de notre propre serveur de messagerie dans l’UE. Le logo de nos e-mails est chargé depuis plainphone.org, hébergé par Cloudflare : si votre programme de mail affiche les images, Cloudflare voit votre adresse IP quand il récupère le logo. L’adresse du logo n’a pas d’identifiant et est la même pour tout le monde, donc elle ne nous dit pas qui a ouvert un mail.",
        ],
      },
      {
        id: "billing",
        title: "Facturation et paiements",
        body: [
          "Plainphone ne facture encore rien, et le service hébergé n’a pas de fonctions payantes aujourd’hui. Cette section décrit ce qui est stocké une fois la facturation activée. Quand cela arrivera, cette page changera en premier.",
          "Pour chaque foyer, nous stockons :",
          {
            list: [
              "son offre, le store et la fin de la période d’abonnement en cours",
              "l’id de l’appli, l’id de transaction d’origine, le produit et le statut de l’abonnement",
              "si vous payez pour terminer une attente plus tôt sur un téléphone Moi-même : le montant et la devise, l’heure de votre consentement, le paiement, le déblocage, une rétractation et un remboursement, et le numéro de contrat",
            ],
          },
          "Apple ou Google émet le reçu. Supprimer votre compte n’annule pas le renouvellement. Résiliez dans le store où vous vous êtes abonné.",
          "Pour les abonnements dans l’appli, Apple ou Google gère le paiement. RevenueCat, notre sous-traitant aux États-Unis, utilise l’id du foyer, l’historique d’achat et des informations techniques sur l’appareil pour vérifier et restaurer Plus sur les téléphones de la famille. Nous utilisons les clauses contractuelles types de l’UE pour ce transfert. Nous n’envoyons pas votre e-mail à RevenueCat et n’utilisons pas les données d’achat pour la publicité. Quand un foyer est supprimé, nous supprimons aussi son id de foyer et son historique d’achat chez RevenueCat.",
          "Nous ne recevons ni ne stockons jamais de données de carte.",
          "Quand un téléphone ou un foyer est supprimé, les enregistrements d’achat sont conservés pour la comptabilité, comme la loi comptable l’exige. Une fois votre compte supprimé, ils sont gardés sans aucun lien avec le compte.",
        ],
      },
      {
        id: "cookies",
        title: "Ce site, cookies et stockage navigateur",
        body: [
          "plainphone.org ne pose pas de cookies et n’a pas de suivi publicitaire. Ses polices et images viennent du site lui-même. La seule chose qu’il charge depuis une autre adresse est un petit script qui compte les visites, depuis notre propre serveur stats.mahoje.dk.",
          "Nous comptons les visites avec Umami, un programme open source que nous faisons tourner nous-mêmes sur un serveur dans l’UE. Il enregistre l’adresse de la page ouverte, y compris tout tag de campagne dans le lien, le site d’où vient le visiteur, le navigateur, le système, le type d’appareil, la taille d’écran et la langue, et une localisation approximative. Le serveur utilise l’adresse IP pour estimer la localisation et distinguer les visites, mais ne la stocke pas dans la statistique. Nous ne pouvons pas voir qui vous êtes, et nous ne partageons pas les chiffres avec des annonceurs. Le site fonctionne de la même façon si vous bloquez le script ou désactivez JavaScript.",
          "Le site est hébergé sur Cloudflare Pages, donc Cloudflare, comme tout hébergeur web, traite votre adresse IP et l’adresse demandée quand il délivre une page. Les liens vers d’autres sites, comme GitHub, sont des liens ordinaires. Une fois que vous en suivez un, la politique de ce site s’applique.",
          "L’appli parent sur app.plainphone.org pose un cookie, pp_session. Il vous maintient connecté, n’est envoyé qu’à notre propre serveur, ne peut pas être lu par les scripts de la page (HttpOnly), n’est envoyé que sur des requêtes same-site (SameSite=Strict) et dure 60 jours au plus. Vous en avez besoin pour vous connecter, donc il n’y a pas de bannière de cookies.",
          "L’appli mémorise aussi, dans votre navigateur, votre choix de langue et, si vous activez les notifications, l’id de l’adresse de notification de cet appareil (stockage local) et, seulement pendant la connexion, où aller ensuite et un code d’invitation ou d’association (stockage de session, effacé à la fermeture de l’onglet). Un service worker garde une copie des propres fichiers de l’appli pour qu’elle s’ouvre sans réseau. Il ne stocke jamais vos données.",
          "Si vous activez les notifications, votre navigateur nous donne une adresse chez son service push (Google pour Chrome, Apple pour Safari, Mozilla pour Firefox, Microsoft pour Edge) et deux clés. Nous les stockons, avec une courte étiquette comme « Chrome · Android », jusqu’à ce que vous désactiviez les notifications, vous déconnectiez sur cet appareil, retiriez l’appareil sous Réglages, que le service push dise que l’adresse n’est plus valide, ou que vous supprimiez votre compte. Chaque notification est chiffrée pour votre appareil avant de quitter notre serveur, donc le service push peut la livrer mais pas la lire. Il voit qu’une notification a été envoyée, quand, et à quelle adresse.",
        ],
      },
      {
        id: "solo",
        title: "Votre propre téléphone : Plainphone Launcher et Plainphone sur iPhone",
        body: [
          "Plainphone Launcher pour Android (anciennement Plainphone Solo), et Plainphone sur iPhone lorsque vous l’utilisez pour vous-même, fonctionnent sans compte. Ils ne contiennent aucun code utilisant Internet et n’envoient donc rien, ni à nous ni à d’autres.",
          "Plainphone Launcher lit la liste de vos applications pour les afficher, les rechercher et les ouvrir, y compris les applications professionnelles et les applications en double. Si vous donnez accès aux données d’utilisation, il voit quelles applications sont ouvertes et quand. Cela sert aux pauses, aux limites de temps, au temps d’écran, au comptage des déverrouillages et à l’ordre des résultats de recherche. Il conserve les totaux de chaque jour pendant 30 jours au maximum. Si vous retirez l’accès, les totaux enregistrés restent jusqu’à ce que vous le redonniez ou supprimiez l’application. Pour chaque application avec pause ou limite, il retient aussi la dernière ouverture après une pause et le dernier avertissement. Si vous écrivez pourquoi vous ouvrez une application, la réponse n’est pas enregistrée. Il voit aussi si un appel est en cours, pour que la pause attende, mais pas avec qui vous parlez.",
          "Vos choix et vos chiffres restent sur votre téléphone. Dans Plainphone Launcher, il s’agit des applications en pause, des horaires, des limites de temps, des favoris, des dossiers, des noms, des applications masquées, du groupe « Petites choses pratiques », de vos propres suggestions pour la pause, du pense-bête, des widgets et de l’apparence. Sur iPhone, il s’agit de ce que vous mettez en pause, des horaires et de vos réglages. Temps d’écran d’Apple y affiche les minutes et le nombre d’activations, et Plainphone ne peut pas les extraire. Vos choix sur iPhone peuvent figurer dans votre propre sauvegarde du téléphone.",
          "Dans Plainphone Launcher, vous pouvez enregistrer une copie de vos choix dans un fichier. Il contient aussi les applications masquées, les dossiers, les noms que vous avez donnés, les limites de temps, « Petites choses pratiques » et vos propres suggestions. Les applications y figurent sous leur nom technique. Le temps d’écran, les widgets et le texte du pense-bête n’y sont pas. Ce texte reste sur le téléphone, même quand la ligne est désactivée, jusqu’à ce que vous le cochiez, le supprimiez ou supprimiez l’application. Le fichier reste là où vous le placez. Les widgets d’autres applications suivent les règles de ces applications et peuvent eux-mêmes utiliser Internet.",
          "Si vous nous écrivez depuis l’application, c’est votre propre application de messagerie qui envoie le message. Vous voyez d’abord tout son contenu : votre texte, la version de l’application, celle du système et le modèle du téléphone. Nous ne le conservons que le temps nécessaire pour répondre et corriger le problème.",
          "Si vous supprimez l’application, tout ce qu’elle a enregistré sur le téléphone est également supprimé. Une copie que vous avez enregistrée dans un fichier est à supprimer vous-même.",
        ],
      },
      {
        id: "others",
        title: "Qui d’autre est impliqué",
        body: [
          "Nous ne vendons pas de données, ne les partageons pas pour la publicité et ne les utilisons pas pour profiler qui que ce soit. Voici qui nous aide à faire tourner le service :",
          {
            list: [
              "Hetzner (Allemagne) nous loue les serveurs où tournent l’appli parent, sa base et le filtre web. Les sauvegardes sont dans un stockage objet dans l’UE.",
              "Notre propre serveur de messagerie dans l’UE envoie les e-mails. Ce n’est pas un service de mail tiers.",
              "Cloudflare héberge ce site (plainphone.org) et le logo de nos e-mails.",
              "Quad9, avec Cloudflare en secours, répond aux recherches autorisées du filtre web, comme décrit plus haut.",
              "Si vous activez les notifications : le service push de votre navigateur (Google, Apple, Mozilla ou Microsoft) les livre. Le contenu est chiffré de bout en bout.",
              "Apple ou Google traite les paiements. RevenueCat vérifie les abonnements dans l’appli.",
            ],
          },
          "Les données de compte et de téléphone sont conservées sur des serveurs dans l’UE.",
        ],
      },
      {
        id: "retention",
        title: "Combien de temps nous gardons les choses",
        body: [
          {
            table: {
              caption: "Combien de temps chaque type de données est gardé",
              cols: ["Quoi", "Combien de temps"],
              rows: [
                ["Liens de connexion", "Environ un jour après expiration (ils expirent après 15 minutes)"],
                ["Sessions", "Jusqu’à expiration (60 jours) ou déconnexion"],
                [
                  "Codes d’association",
                  "Supprimés sous un jour. Cela inclut la clé qu’un téléphone récupère une fois. Jusque-là elle est stockée sous forme lisible",
                ],
                [
                  "Votre compte (adresse e-mail, langue)",
                  "Jusqu’à ce que vous supprimiez le compte sous Réglages dans l’appli, ou que vous nous le demandiez",
                ],
                [
                  "Foyer, téléphones, applis, contacts, temps scolaire, réglages du filtre",
                  "Jusqu’au retrait du téléphone (sur sa page dans l’appli) ou à la suppression de votre compte. Un foyer est supprimé avec le compte de son dernier membre. Un contact ou horaire retiré est supprimé quand le retrait prend effet",
                ],
                [
                  "Dernière position",
                  "Seulement la dernière. Supprimée quand vous désactivez la localisation ou retirez le téléphone",
                ],
                [
                  "Changements qui attendaient la clé sur le propre téléphone d’un adulte",
                  "Pendant qu’ils attendent, et 30 jours après avoir été appliqués, annulés ou refusés",
                ],
                [
                  "Demandes d’un téléphone (une appli ou un contact)",
                  "Tant qu’elles sont ouvertes, et 30 jours après avoir été autorisées ou refusées",
                ],
                [
                  "Adresses de notification (une par appareil)",
                  "Jusqu’à désactivation des notifications ou déconnexion sur cet appareil, ou retrait, rejet par le service push, ou suppression de votre compte",
                ],
                [
                  "Invitations",
                  "Supprimées à l’acceptation. Sinon elles cessent de fonctionner après 7 jours et sont supprimées un jour plus tard. Vous pouvez retirer une invitation ouverte à tout moment",
                ],
                [
                  "Hash des codes de configuration et réglages de configuration enregistrés",
                  "Éligibles au nettoyage 30 jours après expiration du code. Retirer le téléphone les supprime",
                ],
                ["Compteurs du filtre web", "24 heures"],
                ["Statistiques de visite de ce site", "24 mois, puis elles sont supprimées automatiquement. Elles peuvent rester dans nos sauvegardes jusqu’à 90 jours de plus"],
                [
                  "Sauvegardes de la base",
                  "Prises chaque nuit et gardées jusqu’à 30 jours. Les données supprimées peuvent rester dans une sauvegarde jusqu’à sa rotation",
                ],
                ["Sauvegardes des réglages du filtre web", "Les 14 dernières copies quotidiennes"],
              ],
            },
          },
          "Comme tout service web, le serveur web devant l’appli écrit des journaux techniques ordinaires (adresse IP, heure, adresse demandée). Nous les utilisons seulement pour faire tourner le service et arrêter les abus. L’appli elle-même n’écrit jamais d’adresses IP dans sa base. Les limites sur la fréquence des demandes de lien de connexion ou de démarrage d’association sont comptées avec une empreinte codée de l’adresse, faite avec une clé secrète qui change chaque jour, donc elle ne peut pas être reconvertie en adresse ni rapprochée du jour d’avant, et elle est supprimée sous un jour. Avant l’envoi d’un lien de connexion, le tableau de bord ou l’appli résout un petit puzzle tout seul, pour que des scripts ne puissent pas envoyer du mail en masse. Ce contrôle n’utilise aucun service extérieur ni cookie, et ne nous dit rien sur votre appareil. Une nouvelle famille ne peut pas s’inscrire avec une adresse jetable.",
        ],
      },
      {
        id: "test-service",
        title: `Données sur le service de test`,
        body: [
          `app.plainphone.org est un service de test tant que Plainphone est en alpha. Nous en conservons les données pendant l’alpha, et les délais de cette page s’appliquent toujours.`,
          `Nous n’effaçons jamais le service de test sans vous prévenir au moins 30 jours avant. L’avis part par e-mail à toutes les personnes ayant un compte et est publié dans <a href="https://github.com/plainphone/plainphone/discussions/categories/announcements">Discussions → Announcements</a> sur GitHub. Il dit ce qui sera supprimé et quand, ce qui arrive à vos téléphones et comment sortir. Il en va de même si le service de test ferme. Les <a href="/fr/terms/">conditions du service de test</a> disent la même chose.`,
          `Si les données sont effacées, un téléphone garde les dernières règles reçues et continue de les appliquer sans le serveur : le 112 et les contacts approuvés restent joignables, et les horaires basculent toujours à l’heure. Les règles ne peuvent alors plus être changées depuis le tableau de bord ou l’appli parent.`,
          `Pour sortir avant un effacement, libérez le téléphone dans le tableau de bord parent. Sur le propre téléphone d’un adulte, la libération attend la clé, donc commencez à temps. Après un effacement, ouvrez la maintenance sur le téléphone avec le PIN de configuration et choisissez Libérer le propriétaire de l’appareil en mode fort ou Désactiver Plainphone en mode léger, ou associez le téléphone à nouveau avec un nouveau compte. Si cela ne fonctionne pas, la <a href="/fr/help/#recovery">page d’aide</a> explique une réinitialisation d’usine.`,
        ],
      },
      {
        id: "rights",
        title: "Vos droits",
        body: [
          "Vous pouvez nous demander, gratuitement, une copie des données que nous détenons sur vous, de les corriger, de les supprimer, de limiter leur usage, de les remettre dans un format courant, ou d’arrêter un usage auquel vous vous opposez. Vous pouvez aussi vous plaindre auprès de <a href=\"https://www.datatilsynet.dk/\">Datatilsynet</a>, l’autorité danoise de protection des données, ou auprès de l’autorité de votre propre pays.",
          "Dans l’appli parent, vous pouvez déjà faire une partie de cela vous-même :",
          {
            list: [
              "modifier les contacts, applis, filtre web et horaires d’un téléphone",
              "désactiver la localisation, ce qui supprime la position stockée",
              "retirer une invitation ouverte",
              "renommer ou retirer un téléphone. Le retirer supprime tout ce qui est stocké à son sujet, et le filtre web est invité à oublier son ClientID jusqu’à confirmation. Sur le propre téléphone d’un adulte, le retrait attend la clé",
              "quitter un foyer (le dernier membre ne peut pas quitter, mais peut supprimer son compte)",
              "supprimer votre compte sous Réglages. Un foyer que vous partagez avec un autre parent reste avec lui, avec ses téléphones. Un foyer auquel vous seul·e appartenez est supprimé avec ses téléphones. Si vous êtes la personne de confiance de quelqu’un, sa clé devient un délai à la place. Dans un foyer auquel vous seul·e appartenez, les téléphones avec une clé (propre téléphone d’un adulte) doivent d’abord être retirés, via la clé",
              "vous déconnecter, ce qui termine la session",
            ],
          },
          "Il n’y a pas encore de bouton pour télécharger vos données. Demandez-nous cela, ou tout autre point de cette liste (voir Qui est responsable). Nous vérifions que vous contrôlez l’adresse e-mail avant de changer ou supprimer quoi que ce soit, et nous visons une réponse sous un mois.",
        ],
      },
      {
        id: "selfhost",
        title: "Faire tourner votre propre serveur",
        body: [
          `Plainphone peut tourner sur votre propre serveur. Si vous le faites, vous êtes responsable de ce serveur et de ses données, et cette politique ne le couvre pas. Le logiciel stocke ce que cette page décrit, mais vous choisissez où il tourne, combien de temps les sauvegardes sont gardées (la configuration d’exemple garde 14 copies quotidiennes et 8 hebdomadaires) et quels services de mail et DNS il utilise. Les guides sont <a href="https://github.com/plainphone/plainphone/blob/main/docs/self-hosting.md">self-hosting.md</a> et <a href="https://github.com/plainphone/plainphone/blob/main/docs/self-hosting-dns.md">self-hosting-dns.md</a>.`,
        ],
      },
      {
        id: "changes",
        title: "Modifications de cette politique",
        body: [
          `Si ce que nous faisons change, nous changeons cette page et la date en haut avant que le changement prenne effet. La page fait partie du projet public, donc chaque changement est visible dans son <a href="https://github.com/plainphone/plainphone/commits/main/site/content">historique sur GitHub</a>.`,
        ],
      },
    ],
  },
  setup: {
    path: "/fr/setup/",
    title: "Configurer un téléphone : Plainphone",
    h1: "Configurer un téléphone",
    description: "Activez Plainphone sur un téléphone Android neuf ou déjà utilisé avec le code de configuration privé de votre tableau de bord.",
    lead: "Il vous faut un téléphone Android 10 ou plus récent et le tableau de bord ouvert sur un second appareil.",
    question: "Le téléphone est-il neuf ou déjà utilisé ?",
    strong: "Il est neuf ou réinitialisé",
    strongHelp: "Recommandé. Plainphone peut protéger davantage de réglages sur un téléphone frais.",
    strongLanguage: "Avant d’afficher le QR code, choisissez la langue du téléphone. Android l’utilise pendant la configuration. Vous pourrez changer la langue dans Plainphone plus tard depuis les réglages du téléphone dans le tableau de bord.",
    light: "Il est déjà utilisé",
    lightHelp: "Gardez les données du téléphone et activez la protection dans les réglages Android.",
    startStrong: "Démarrer la configuration pour un téléphone neuf ou réinitialisé",
    startLight: "Démarrer la configuration pour un téléphone déjà utilisé",
    stepsLink: "Voir les étapes",
    start: "Dans le tableau de bord, indiquez à qui est destiné le téléphone et créez un lien de configuration.",
    lightSteps: [
      ["Ouvrir le téléchargement sur le téléphone", "Scannez le code du tableau de bord avec l’appareil photo du téléphone, ou ouvrez le lien privé dans Chrome sur ce téléphone.", "lightScan"],
      ["Installer Plainphone", "Téléchargez l’appli et ouvrez le fichier. Si Android bloque, touchez Réglages, activez Autoriser depuis cette source, revenez et touchez Installer.", "download"],
      ["Revenir dans Chrome et toucher Ouvrir Plainphone", "Choisissez Enfant ou Moi-même sur le téléphone. Vérifiez le compte et le foyer masqués, puis choisissez un PIN de 6 à 12 chiffres et saisissez-le deux fois. Suivez les invites pour terminer la configuration.", "permissions"],
    ],
    lightHelpItems: [
      ["Android dit qu’un réglage est restreint", "Sur Android 13 ou plus récent, cela peut concerner l’appli Téléphone, Messages ou la garde. Ouvrez Infos sur l’appli depuis Plainphone. Touchez ⋮ (en haut à droite), puis Autoriser les réglages restreints. Revenez dans Plainphone et réessayez."],
      ["J’ai configuré le mauvais téléphone", "Touchez Annuler la configuration dans Plainphone dans les dix minutes après la fin de la configuration en mode léger. Cela désactive Plainphone et retire le téléphone du tableau de bord quand il peut se connecter."],
      ["Android demande de démarrer une connexion VPN", "Touchez OK. C’est ainsi que Plainphone vérifie les adresses web par rapport à votre filtre web."],
      ["J’ai ouvert l’appli depuis l’installateur", "Revenez dans Chrome et touchez Ouvrir Plainphone sur la page de configuration. Si vous avez déjà saisi un PIN sur le téléphone, utilisez ce même PIN dans le tableau de bord."],
    ],
    nextTitle: "Une fois le téléphone connecté",
    next: "Dans le tableau de bord, ajoutez des contacts, choisissez des applis dans le catalogue ou définissez les heures scolaires.",
    steps: [
      {
        title: "Réinitialiser le téléphone",
        body: [
          "Sur un téléphone à réinitialiser, sauvegardez ce que vous voulez garder, puis choisissez Réglages → Système → Réinitialiser → Effacer toutes les données. Attendez que l’écran de bienvenue apparaisse.",
          "Les noms de menus varient un peu selon les marques. Si un compte Google est sur le téléphone, retirez-le d’abord (Réglages → Comptes), sinon le téléphone le demandera après la réinitialisation.",
        ],
        fig: "reset",
      },
      {
        title: "Toucher l’écran de bienvenue 6 fois",
        body: [
          "Sur l’écran de bienvenue, touchez le même endroit vide 6 fois de suite, rapidement. Ne touchez pas Démarrer. Un lecteur QR s’ouvre. Sur certains téléphones, il demande d’abord de le télécharger.",
        ],
        fig: "welcome",
      },
      {
        title: "Scanner le QR code",
        body: [
          "Scannez le code du tableau de bord, puis choisissez un réseau Wi-Fi. Le téléphone télécharge Plainphone. Quand Plainphone s’ouvre, confirmez à qui appartient le téléphone et vérifiez le compte du tableau de bord affiché sur le téléphone.",
          "Si le téléphone dit qu’il sera géré par une organisation, c’est Plainphone. Acceptez : c’est ainsi que fonctionne le verrouillage.",
        ],
        fig: "scan",
      },
      {
        title: "Android 10 à 13 seulement : définir l’appli Téléphone par défaut",
        body: [
          "Après confirmation du compte du tableau de bord, le téléphone demande <em>Définir Plainphone comme appli Téléphone par défaut ?</em> Touchez <strong>Définir par défaut</strong>. Vous l’avez manqué ? Ouvrez l’appli Plainphone et elle redemande.",
          "Sur Android 14 et plus récent, cela se fait tout seul.",
        ],
        fig: "dialog",
      },
      {
        title: "Autoriser Plainphone à tourner en arrière-plan",
        body: ["Touchez <strong>Continuer</strong>, puis autorisez-le dans Android pour que Plainphone puisse se mettre à jour en toute sécurité. Si vous sautez cette étape, rouvrez Plainphone pour obtenir l’invite."],
      },
    ],
    figs: {
      lightScan: "Un appareil photo de téléphone cadrant un code de configuration.",
      download: "Un écran de téléphone avec une flèche de téléchargement.",
      permissions: "Un écran de téléphone avec deux interrupteurs de réglages.",
      reset: "Un dessin de téléphone montrant une liste de réglages, avec la ligne Effacer toutes les données marquée.",
      welcome: "Un dessin de téléphone sur son écran de bienvenue. Six touches au même endroit vide, marquées « 6× ».",
      scan: "Deux dessins de téléphone. Sur le premier, un lecteur QR cadre un QR code. Sur le second, une liste de réseaux Wi-Fi avec un choisi.",
      dialog: "Un dessin de téléphone avec une boîte de dialogue à deux boutons, « Définir par défaut » et « Annuler ».",
    },
    drawing: { taps: "6×", set: "Définir par défaut", cancel: "Annuler" },
    troubleTitle: "Si quelque chose ne va pas",
    trouble: [
      ["Les mises à jour ne se lancent toujours pas", "OnePlus, Oppo, Xiaomi et Samsung peuvent avoir des réglages batterie supplémentaires. Autorisez l’activité en arrière-plan pour Plainphone et retirez-la des applis en veille si cette option existe. Trouvez les instructions pour votre modèle sur <a href=\"https://dontkillmyapp.com/\">Don’t kill my app!</a>."],
      [
        "Le QR code a expiré ou ne fonctionne pas",
        "Un code fonctionne une fois, et pendant 24 heures. Ouvrez le téléphone dans le tableau de bord et choisissez <strong>Afficher le QR code de configuration</strong> pour en obtenir un nouveau. Un nouveau code empêche l’ancien de fonctionner.",
      ],
      [
        "Le téléphone dit « Impossible de configurer l’appareil »",
        "Vérifiez que le téléphone a Android 10 ou plus récent (Réglages → À propos du téléphone). Les téléphones plus anciens ne peuvent pas être utilisés.",
      ],
      [
        "Le téléphone affiche un code au lieu de se connecter",
        "Dans le tableau de bord, choisissez <strong>Ajouter un téléphone</strong>, puis <strong>Saisir le code</strong> en bas, et entrez le code affiché par le téléphone.",
      ],
      [
        "Toucher 6 fois ne fait rien",
        "Le téléphone doit être sur son écran de bienvenue. Touchez un endroit au milieu, rapidement, et ne touchez pas Démarrer.",
      ],
    ],
    help: "Toujours bloqué·e ? <a href=\"https://github.com/plainphone/plainphone/issues\">Ouvrez une issue sur GitHub</a>.",
    testedTitle: "Téléphones testés",
    tested: {
      caption: "Téléphones sur lesquels Plainphone a été configuré",
      cols: ["Téléphone", "Android", "Résultat"],
      rows: [["OnePlus 5T (A5010)", "Android 10", "Fonctionne"]],
      body: [
        "Fonctionne signifie que la configuration, le verrouillage et la connexion au tableau de bord sont confirmés sur ce téléphone. Il n’a pas encore passé toute la liste de contournement.",
        "Android 14 ou plus récent est recommandé. Il fait tout tout seul et verrouille l’appli Téléphone dans Réglages.",
        "Android 10 à 13 a une lacune connue : l’enfant peut passer à l’appli Téléphone intégrée dans Réglages. Les appels ne sont alors plus filtrés jusqu’à ce que Plainphone soit à nouveau choisi. Le tableau de bord le montre sous 15 minutes.",
      ],
    },
  },
  footer: {
    maintained: "Plainphone est maintenu par <a href=\"https://mahoje.dk\">Mahoje</a> au Danemark.",
    setup: "Guide : <a href=\"/fr/setup/\">Configurer un téléphone</a>.",
    privacy: "Ce site ne pose pas de cookies et n’a pas de suivi publicitaire, seulement une statistique de visite anonyme sur notre propre serveur. <a href=\"/fr/privacy/\">Politique de confidentialité</a>.",
    license: "Code sous <a href=\"https://github.com/plainphone/plainphone/blob/main/LICENSE\">Apache-2.0</a>. Polices : Schibsted Grotesk et IBM Plex Mono, <a href=\"/fonts/OFL.txt\">SIL OFL</a>.",
  },
  notFound: {
    title: "Page introuvable",
    body: "Il n’y a rien à cette adresse.",
    back: "Aller à la page d’accueil",
  },
};
