<h1 align="center">Bambua</h1>

<p align="center"><b>Your money, clear and in order.</b><br>
A personal finance app for Android: simple to use, complete and open source. It works offline.
Bambua started as a fork of the open-source personal finance app by Hanry Franco (H3yK0),
and has since been renamed, reworked and extended for the Bambua brand.</p>

<p align="center">
  <b>English</b> ·
  <a href="docs/readme/README.pt-BR.md">Português</a> ·
  <a href="docs/readme/README.es.md">Español</a> ·
  <a href="docs/readme/README.fr.md">Français</a> ·
  <a href="docs/readme/README.de.md">Deutsch</a> ·
  <a href="docs/readme/README.it.md">Italiano</a> ·
  <a href="docs/readme/README.ja.md">日本語</a> ·
  <a href="docs/readme/README.ko.md">한국어</a> ·
  <a href="docs/readme/README.zh-CN.md">中文</a> ·
  <a href="docs/readme/README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="19%" alt="Home">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="19%" alt="Quick log">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> Attribution: based on Hanry Franco's (H3yK0) project, licensed AGPL-3.0. See [NOTICE](NOTICE).

## What it does

- **Log by typing or speaking.** Type or say "lunch 12.50 on debit" or "tv 500 in 10 installments on credit card". Bambua understands the amount, the category, the account, the date and the installments. You just check and save.
- **End-of-month forecast.** See how much should be left at your current pace and how much you can spend per day.
- **Accounts and transfers.** Cash, banks and wallets in one place, with transfers between accounts (the "caja" of v0.1).
- **Export CSV** in a fixed format (the interface with the Coach system): `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **Import bank statements.** OFX, CSV, spreadsheet (XLSX) or PDF: you review the list before anything goes in.
- **Consent on first launch** (Colombian Law 1581 habeas data): the onboarding explains what stays on the phone and what Saldito sends if you turn it on, and asks for explicit consent, with a "colombian tone" toggle (close-neutral by default).
- **Saldito, your money assistant (optional).** Ask in your own words and it proposes the changes; nothing is written until you confirm on screen, where you see which account, category or transaction each change touches. It is off until you turn it on. Free plan: 2 proposals a day. Saldito Pro: 10 a day, as a subscription in Google Play.
- **Credit cards, debts, planning, budgets, goals and investments**, all inherited from the original base.
- **10 languages and your currency.** English, Portuguese, Spanish, French, German, Italian, Japanese, Korean, Chinese and Hindi.
- **Material You**, light and dark themes and smooth animations.

## Privacy

- Your financial data stays on your phone. **The only part of the app that uses the internet is Saldito, and only if you turn it on.**
- **What Saldito sends:** what you type to it and an aggregate summary of your finances (state, months of coverage, weekly balance and income, day streak), the names of your categories and goals, and the type of each account. It never sends your account or card names, your transactions or your notes. Bambua's server processes it with an AI model provider and keeps none of it: only usage counters, for 30 days.
- No sign-up, no ads, no tracking, no analytics. The Google Play Billing library used for the Pro subscription is built without its usage logger, which would otherwise report to Google.
- Lock with fingerprint, face or your phone's screen lock.
- **Automatic backup** to a folder on your phone or to your cloud, daily, weekly or monthly.
- Voice entry uses the speech recognizer installed on your device, only after you agree on screen. Typing always works.
- Bambua organizes, analyzes and recommends habits. **It does not grant credit and does not replace an accountant or financial advisor.**

## Build from source

Requirements: JDK 21 and the Android SDK (platform 36).

```bash
./gradlew assembleDebug      # debug APK
./gradlew assembleRelease    # release APK (unsigned without a keystore)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # automated tests, really run
```

(The plain `testDebugUnitTest` often answers "up-to-date" or "from cache" without running anything.)

Package: `com.bambua.app`. License: [AGPL-3.0](LICENSE) — the source code of Bambua must stay
public under AGPL-3.0. To sign with your own key, create `keystore/keystore.properties` with
`storeFile`, `storePassword`, `keyAlias` and `keyPassword` (never published).

### How the code is organized

| Folder | Contents |
|---|---|
| `domain/` | Rules without Android: balances, forecast, money flow, the phrase interpreter and the Coach CSV export (`CoachCsv.kt`) |
| `importer/` | Statement reading (OFX, CSV, XLSX, PDF) |
| `data/` | Database (Room), settings, backup, default categories, Saldito client |
| `ui/` | Screens in Jetpack Compose with Material 3 (onboarding consent, Saldito and its confirmation sheet) |
| `notify/` | Reminders (WorkManager) |

The upstream project documents (PRD, visual guide, statement import) are in [docs/](docs), written in Portuguese.

Saldito's AI engine is not in this repository: the app only talks to the Bambua server, which holds the model provider's key. The prompts and the server are the operator's proprietary component.

## License

Copyright © 2026 Hanry Franco (original code). Modifications © 2026 the Bambua operator.

This program is free software: you can redistribute it and/or modify it under the terms of the
[GNU Affero General Public License](LICENSE) as published by the Free Software Foundation, either
version 3 of the License, or (at your option) any later version. It is distributed in the hope
that it will be useful, but **without any warranty**.

### Third-party components

The source in this repository is AGPL-3.0. The APK published on Google Play also links **Google
Play Billing Library** (© Google LLC, under the proprietary
Android Software Development Kit License), used only for the optional Saldito Pro subscription. It is
not part of Bambua's code and is not in this repository: Gradle downloads it at build time. Its usage
logger, which reports API usage to Google, is excluded from the build. Details in [NOTICE](NOTICE).
