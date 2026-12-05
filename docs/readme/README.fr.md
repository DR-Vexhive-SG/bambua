<h1 align="center">Bambua</h1>

<p align="center"><b>Votre argent, clair et en ordre.</b><br>
Une application de finances personnelles pour Android : simple à utiliser, complète et open source. Elle fonctionne hors ligne.
Bambua a commencé comme un fork de l'app de finances personnelles de Hanry Franco (H3yK0),
depuis renommée, retravaillée et étendue pour la marque Bambua.</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <a href="README.es.md">Español</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.it.md">Italiano</a> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/fr-FR/images/phoneScreenshots/1.png" width="19%" alt="Accueil">
  <img src="../../fastlane/metadata/android/fr-FR/images/phoneScreenshots/2.png" width="19%" alt="Saisie rapide">
  <img src="../../fastlane/metadata/android/fr-FR/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> Attribution : basé sur le projet de Hanry Franco (H3yK0), sous licence AGPL-3.0. Voir [NOTICE](../../NOTICE).
> Cette traduction a été faite avec l'aide d'une IA. Si quelque chose sonne étrange dans votre langue, [ouvrez une issue](https://github.com/DR-Vexhive-SG/bambua/issues).

## Ce qu'elle fait

- **Saisissez en tapant ou en parlant.** Tapez ou dites « déjeuner 12,50 sur le débit » ou « télé 500 en 10 mensualités sur la carte de crédit ». Bambua comprend le montant, la catégorie, le compte, la date et les mensualités. Vous vérifiez et vous enregistrez.
- **Prévision de fin de mois.** Voyez combien il devrait rester à votre rythme actuel et combien vous pouvez dépenser par jour.
- **Comptes et virements.** Espèces, banques et portefeuilles au même endroit, avec des virements entre comptes (la « caja » de la v0.1).
- **Export CSV** dans un format fixe (l'interface avec le système Coach) : `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **Import de relevés bancaires.** OFX, CSV, tableur (XLSX) ou PDF : vous vérifiez la liste avant qu'une écriture n'entre.
- **Consentement au premier lancement** (loi colombienne 1581 sur la protection des données personnelles, habeas data) : l'introduction explique ce qui reste sur le téléphone et ce que Saldito envoie si vous l'activez, et demande un consentement explicite, avec un interrupteur de « ton colombien » (proche-neutre par défaut).
- **Saldito, votre assistant argent (facultatif).** Demandez avec vos mots et il propose les changements ; rien n'est écrit tant que vous ne confirmez pas à l'écran, où vous voyez quel compte, quelle catégorie ou quelle opération chaque changement touche. Il est désactivé tant que vous ne l'activez pas. Plan gratuit : 2 propositions par jour. Saldito Pro : 10 par jour, en abonnement sur Google Play.
- **Cartes de crédit, dettes, planification, budgets, objectifs et investissements**, tous hérités de de la base d'origine.
- **10 langues et votre devise.** Anglais, portugais, espagnol, français, allemand, italien, japonais, coréen, chinois et hindi.
- **Material You**, thèmes clair et sombre et animations fluides.

## Confidentialité

- Vos données financières restent sur votre téléphone. **La seule partie de l'application qui utilise Internet est Saldito, et seulement si vous l'activez.**
- **Ce que Saldito envoie :** ce que vous lui écrivez et un résumé agrégé de vos finances (état, mois de couverture, solde et revenus de la semaine, série de jours), les noms de vos catégories et objectifs, et le type de chaque compte. Il n'envoie jamais le nom de vos comptes ou de vos cartes, ni vos opérations, ni vos notes. Le serveur de Bambua traite cela avec un fournisseur de modèle d'IA et n'en garde rien : seulement des compteurs d'utilisation, pendant 30 jours.
- Pas d'inscription, pas de publicité, pas de pistage, pas d'analytique. La bibliothèque Google Play Billing utilisée pour l'abonnement Pro est compilée sans son journal d'utilisation, qui sinon rendrait compte à Google.
- Verrouillage par empreinte, visage ou le verrou d'écran de votre téléphone.
- **Sauvegarde automatique** dans un dossier de votre téléphone ou dans votre cloud, chaque jour, chaque semaine ou chaque mois.
- La saisie vocale utilise le module de reconnaissance vocale installé sur votre appareil, seulement après votre accord à l'écran. La saisie au clavier fonctionne toujours.
- Bambua organise, analyse et recommande des habitudes. **Elle n'accorde pas de crédit et ne remplace pas un comptable ni un conseiller financier.**

## Compiler depuis les sources

Prérequis : JDK 21 et le SDK Android (plateforme 36).

```bash
./gradlew assembleDebug      # APK de debug
./gradlew assembleRelease    # APK de release (non signé sans keystore)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # tests automatisés, réellement exécutés
```

(Le `testDebugUnitTest` seul répond souvent « up-to-date » ou « from cache » sans rien exécuter.)

Paquet : `com.bambua.app`. Licence : [AGPL-3.0](../../LICENSE) : le code source de Bambua doit rester public sous AGPL-3.0. Pour signer avec votre propre clé, créez `keystore/keystore.properties` avec `storeFile`, `storePassword`, `keyAlias` et `keyPassword` (jamais publiés).

### Comment le code est organisé

| Dossier | Contenu |
|---|---|
| `domain/` | Règles sans Android : soldes, prévision, flux d'argent, l'interpréteur de phrases et l'export CSV du Coach (`CoachCsv.kt`) |
| `importer/` | Lecture des relevés (OFX, CSV, XLSX, PDF) |
| `data/` | Base de données (Room), paramètres, sauvegardes, catégories par défaut, client Saldito |
| `ui/` | Écrans en Jetpack Compose avec Material 3 (consentement de l'introduction, Saldito et sa feuille de confirmation) |
| `notify/` | Rappels (WorkManager) |

Les documents du projet d'origine (PRD, guide visuel, import de relevés) sont dans [docs/](../), écrits en portugais.

Le moteur d'IA de Saldito n'est pas dans ce dépôt : l'application ne parle qu'au serveur de Bambua, qui garde la clé du fournisseur du modèle. Les prompts et le serveur sont le composant propriétaire de l'opérateur.

## Licence

Copyright © 2026 Hanry Franco (code d'origine). Modifications © 2026 l'opérateur de Bambua.

Ce programme est un logiciel libre : vous pouvez le redistribuer et/ou le modifier selon les termes de la [GNU Affero General Public License](../../LICENSE) publiée par la Free Software Foundation, soit la version 3 de la Licence, soit (à votre choix) toute version ultérieure. Il est distribué dans l'espoir qu'il soit utile, mais **sans aucune garantie**.

### Composants tiers

Le code source de ce dépôt est sous AGPL-3.0. L'APK publié sur Google Play lie aussi la **Google Play Billing Library** (© Google LLC, sous la licence propriétaire Android Software Development Kit License), utilisée uniquement pour l'abonnement facultatif Saldito Pro. Elle ne fait pas partie du code de Bambua et n'est pas dans ce dépôt : Gradle la télécharge à la compilation. Son journal d'utilisation, qui rend compte à Google de l'usage de l'API, est exclu de la compilation. Détails dans [NOTICE](../../NOTICE).
