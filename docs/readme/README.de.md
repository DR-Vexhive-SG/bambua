<h1 align="center">Bambua</h1>

<p align="center"><b>Dein Geld, klar und in Ordnung.</b><br>
Eine persönliche Finanz-App für Android: einfach zu bedienen, vollständig und Open Source. Sie funktioniert offline.
Bambua begann als Fork der Open-Source-Finanz-App von Hanry Franco (H3yK0)
und wurde seitdem umbenannt, überarbeitet und für die Marke Bambua erweitert.</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.it.md">Italiano</a> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/de-DE/images/phoneScreenshots/1.png" width="19%" alt="Start">
  <img src="../../fastlane/metadata/android/de-DE/images/phoneScreenshots/2.png" width="19%" alt="Schnelle Eingabe">
  <img src="../../fastlane/metadata/android/de-DE/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> Attribution: basierend auf dem Projekt von Hanry Franco (H3yK0), lizenziert unter AGPL-3.0. Siehe [NOTICE](../../NOTICE).
> Diese Übersetzung wurde mit KI-Hilfe erstellt. Wenn dir in deiner Sprache etwas seltsam vorkommt, [öffne ein Issue](https://github.com/DR-Vexhive-SG/bambua/issues).

## Was sie kann

- **Erfassen durch Tippen oder Sprechen.** Tippe oder sage „Mittagessen 12,50 auf Girokonto“ oder „Fernseher 500 in 10 Raten auf Kreditkarte“. Bambua versteht Betrag, Kategorie, Konto, Datum und Raten. Du prüfst nur und speicherst.
- **Monatsendprognose.** Sieh, wie viel bei deinem aktuellen Tempo übrig bleiben sollte und wie viel du pro Tag ausgeben kannst.
- **Konten und Überweisungen.** Bargeld, Banken und Wallets an einem Ort, mit Überweisungen zwischen Konten (die „caja“ aus v0.1).
- **CSV-Export** in einem festen Format (die Schnittstelle zum Coach-System): `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **Bankumsätze importieren.** OFX, CSV, Tabelle (XLSX) oder PDF: Du prüfst die Liste, bevor etwas eingetragen wird.
- **Zustimmung beim ersten Start** (kolumbianisches Gesetz 1581 zum Schutz persönlicher Daten, habeas data): Die Einführung erklärt, was auf dem Telefon bleibt und was Saldito sendet, wenn du es einschaltest, und fragt ausdrücklich um Zustimmung, mit einem Schalter für den „kolumbianischen Ton“ (standardmäßig nah-neutral).
- **Saldito, dein Geld-Assistent (optional).** Frag in deinen eigenen Worten, und er schlägt die Änderungen vor; geschrieben wird nichts, bis du auf dem Bildschirm bestätigst, wo du siehst, welches Konto, welche Kategorie oder Buchung jede Änderung betrifft. Er ist aus, bis du ihn einschaltest. Kostenloser Plan: 2 Vorschläge pro Tag. Saldito Pro: 10 pro Tag, als Abo bei Google Play.
- **Kreditkarten, Schulden, Planung, Budgets, Ziele und Investitionen**, alles übernommen aus der ursprünglichen Basis.
- **10 Sprachen und deine Währung.** Englisch, Portugiesisch, Spanisch, Französisch, Deutsch, Italienisch, Japanisch, Koreanisch, Chinesisch und Hindi.
- **Material You**, helles und dunkles Design und flüssige Animationen.

## Datenschutz

- Deine Finanzdaten bleiben auf deinem Telefon. **Der einzige Teil der App, der das Internet nutzt, ist Saldito, und nur wenn du ihn einschaltest.**
- **Was Saldito sendet:** was du ihm schreibst, und eine zusammengefasste Übersicht deiner Finanzen (Zustand, Monate an Abdeckung, Wochensaldo und -einkommen, Tage in Folge), die Namen deiner Kategorien und Ziele und die Art jedes Kontos. Nie sendet er die Namen deiner Konten oder Karten, deine Buchungen oder deine Notizen. Bambuas Server verarbeitet das mit einem KI-Modellanbieter und behält nichts davon: nur Nutzungszähler, für 30 Tage.
- Keine Registrierung, keine Werbung, kein Tracking, keine Analyse. Die für das Pro-Abo genutzte Google-Play-Billing-Bibliothek wird ohne ihr Nutzungslog gebaut, das sonst an Google melden würde.
- Sperre mit Fingerabdruck, Gesicht oder der Displaysperre deines Telefons.
- **Automatische Sicherung** in einen Ordner auf deinem Telefon oder in deine Cloud, täglich, wöchentlich oder monatlich.
- Die Spracheingabe nutzt die auf deinem Gerät installierte Spracherkennung, erst nachdem du auf dem Bildschirm zugestimmt hast. Tippen funktioniert immer.
- Bambua organisiert, analysiert und empfiehlt Gewohnheiten. **Es vergibt keine Kredite und ersetzt keinen Steuerberater oder Finanzberater.**

## Aus dem Quellcode bauen

Voraussetzungen: JDK 21 und das Android SDK (Plattform 36).

```bash
./gradlew assembleDebug      # Debug-APK
./gradlew assembleRelease    # Release-APK (ohne Keystore unsigniert)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # automatisierte Tests, wirklich ausgeführt
```

(Der einfache Befehl `testDebugUnitTest` antwortet oft „up-to-date“ oder „from cache“, ohne etwas auszuführen.)

Paket: `com.bambua.app`. Lizenz: [AGPL-3.0](../../LICENSE): Der Quellcode von Bambua muss unter AGPL-3.0 öffentlich bleiben. Um mit deinem eigenen Schlüssel zu signieren, lege `keystore/keystore.properties` mit `storeFile`, `storePassword`, `keyAlias` und `keyPassword` an (nie veröffentlichen).

### Wie der Code aufgebaut ist

| Ordner | Inhalt |
|---|---|
| `domain/` | Regeln ohne Android: Salden, Prognose, Geldfluss, der Satz-Interpreter und der CSV-Export für den Coach (`CoachCsv.kt`) |
| `importer/` | Einlesen von Umsätzen (OFX, CSV, XLSX, PDF) |
| `data/` | Datenbank (Room), Einstellungen, Sicherungen, Standardkategorien, Saldito-Client |
| `ui/` | Bildschirme in Jetpack Compose mit Material 3 (Zustimmung in der Einführung, Saldito und sein Bestätigungs-Sheet) |
| `notify/` | Erinnerungen (WorkManager) |

Die Dokumente des ursprünglichen Projekts (PRD, visueller Leitfaden, Umsatzimport) liegen in [docs/](../), geschrieben auf Portugiesisch.

Salditos KI-Engine ist nicht in diesem Repository: Die App spricht nur mit Bambuas Server, der den Schlüssel des Modellanbieters hält. Die Prompts und der Server sind der proprietäre Bestandteil des Betreibers.

## Lizenz

Copyright © 2026 Hanry Franco (ursprünglicher Code). Änderungen © 2026 der Bambua-Betreiber.

Dieses Programm ist freie Software: Du kannst es unter den Bedingungen der [GNU Affero General Public License](../../LICENSE) weitergeben und/oder verändern, wie von der Free Software Foundation veröffentlicht, entweder Version 3 der Lizenz oder (nach deiner Wahl) jede neuere Version. Es wird in der Hoffnung verbreitet, dass es nützlich ist, aber **ohne jede Gewährleistung**.

### Komponenten von Dritten

Der Quellcode in diesem Repository ist AGPL-3.0. Das auf Google Play veröffentlichte APK bindet zusätzlich die **Google Play Billing Library** ein (© Google LLC, unter der proprietären Android Software Development Kit License), genutzt nur für das optionale Abo Saldito Pro. Sie ist nicht Teil des Codes von Bambua und nicht in diesem Repository: Gradle lädt sie beim Bauen herunter. Ihr Nutzungslog, das die API-Nutzung an Google meldet, ist vom Build ausgeschlossen. Details in [NOTICE](../../NOTICE).
