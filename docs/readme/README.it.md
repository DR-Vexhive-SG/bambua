<h1 align="center">Bambua</h1>

<p align="center"><b>I tuoi soldi, chiari e in ordine.</b><br>
Un'app di finanze personali per Android: semplice da usare, completa e open source. Funziona offline.
Bambua è nato come fork dell'app di finanze personali di Hanry Franco (H3yK0),
da allora rinominata, rivista e ampliata per il marchio Bambua.</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <b>Italiano</b> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/it-IT/images/phoneScreenshots/1.png" width="19%" alt="Home">
  <img src="../../fastlane/metadata/android/it-IT/images/phoneScreenshots/2.png" width="19%" alt="Registro rapido">
  <img src="../../fastlane/metadata/android/it-IT/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> Attribuzione: basato sul progetto di Hanry Franco (H3yK0), con licenza AGPL-3.0. Vedi [NOTICE](../../NOTICE).
> Questa traduzione è stata fatta con l'aiuto di un'IA. Se qualcosa suona strano nella tua lingua, [apri una issue](https://github.com/DR-Vexhive-SG/bambua/issues).

## Cosa fa

- **Registra scrivendo o parlando.** Scrivi o di' "pranzo 12,50 sul débito" o "tv 500 in 10 rate sulla carta di credito". Bambua capisce l'importo, la categoria, il conto, la data e le rate. Tu controlli e salvi.
- **Previsione di fine mese.** Guarda quanto dovrebbe avanzare al tuo ritmo attuale e quanto puoi spendere al giorno.
- **Conti e trasferimenti.** Contanti, banche e portafogli in un unico posto, con trasferimenti tra conti (la "caja" della v0.1).
- **Export CSV** in un formato fisso (l'interfaccia con il sistema Coach): `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **Importazione di estratti bancari.** OFX, CSV, foglio di calcolo (XLSX) o PDF: controlli l'elenco prima che qualcosa venga inserito.
- **Consenso al primo avvio** (legge colombiana 1581 sulla protezione dei dati personali, habeas data): l'introduzione spiega cosa resta sul telefono e cosa invia Saldito se lo attivi, e chiede un consenso esplicito, con un interruttore per il "tono colombiano" (vicino-neutro per impostazione predefinita).
- **Saldito, il tuo assistente del denaro (facoltativo).** Chiedi con le tue parole e propone le modifiche; non viene scritto nulla finché non confermi sullo schermo, dove vedi quale conto, categoria o transazione tocca ogni modifica. È spento finché non lo accendi. Piano gratuito: 2 proposte al giorno. Saldito Pro: 10 al giorno, come abbonamento su Google Play.
- **Carte di credito, debiti, pianificazione, budget, obiettivi e investimenti**, tutto ereditato da dalla base originale.
- **10 lingue e la tua valuta.** Inglese, portoghese, spagnolo, francese, tedesco, italiano, giapponese, coreano, cinese e hindi.
- **Material You**, temi chiaro e scuro e animazioni fluide.

## Privacy

- I tuoi dati finanziari restano sul tuo telefono. **L'unica parte dell'app che usa internet è Saldito, e solo se lo accendi.**
- **Cosa invia Saldito:** quello che gli scrivi e un riepilogo aggregato delle tue finanze (stato, mesi di copertura, saldo e entrate settimanali, serie di giorni), i nomi delle tue categorie e dei tuoi obiettivi e il tipo di ogni conto. Non invia mai i nomi dei tuoi conti o delle tue carte, le tue transazioni o le tue note. Il server di Bambua li elabora con un fornitore di modelli di IA e non ne conserva nulla: solo i contatori di utilizzo, per 30 giorni.
- Nessuna registrazione, nessuna pubblicità, nessun tracciamento, nessuna analisi. La libreria Google Play Billing usata per l'abbonamento Pro è compilata senza il suo registro di utilizzo, che altrimenti riporterebbe a Google.
- Blocco con impronta, volto o il blocco schermo del telefono.
- **Backup automatico** in una cartella del telefono o nel tuo cloud, ogni giorno, ogni settimana o ogni mese.
- L'inserimento vocale usa il riconoscimento vocale installato sul tuo dispositivo, solo dopo che hai acconsentito sullo schermo. Scrivere funziona sempre.
- Bambua organizza, analizza e consiglia abitudini. **Non concede credito e non sostituisce un commercialista o un consulente finanziario.**

## Compilare dai sorgenti

Requisiti: JDK 21 e l'SDK di Android (piattaforma 36).

```bash
./gradlew assembleDebug      # APK di debug
./gradlew assembleRelease    # APK di release (non firmato senza keystore)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # test automatici, eseguiti davvero
```

(Il semplice `testDebugUnitTest` risponde spesso "up-to-date" o "from cache" senza eseguire nulla.)

Pacchetto: `com.bambua.app`. Licenza: [AGPL-3.0](../../LICENSE): il codice sorgente di Bambua deve restare pubblico sotto AGPL-3.0. Per firmare con la tua chiave, crea `keystore/keystore.properties` con `storeFile`, `storePassword`, `keyAlias` e `keyPassword` (mai pubblicati).

### Com'è organizzato il codice

| Cartella | Contenuto |
|---|---|
| `domain/` | Regole senza Android: saldi, previsione, flusso del denaro, l'interprete delle frasi e l'export CSV per il Coach (`CoachCsv.kt`) |
| `importer/` | Lettura degli estratti (OFX, CSV, XLSX, PDF) |
| `data/` | Database (Room), impostazioni, backup, categorie predefinite, client di Saldito |
| `ui/` | Schermate in Jetpack Compose con Material 3 (consenso dell'introduzione, Saldito e il suo foglio di conferma) |
| `notify/` | Promemoria (WorkManager) |

I documenti del progetto originale (PRD, guida visiva, importazione degli estratti) sono in [docs/](../), scritti in portoghese.

Il motore IA di Saldito non è in questo repository: l'app parla solo con il server di Bambua, che custodisce la chiave del fornitore del modello. I prompt e il server sono il componente proprietario dell'operatore.

## Licenza

Copyright © 2026 Hanry Franco (codice originale). Modifiche © 2026 l'operatore di Bambua.

Questo programma è software libero: puoi redistribuirlo e/o modificarlo secondo i termini della [GNU Affero General Public License](../../LICENSE) pubblicata dalla Free Software Foundation, sia la versione 3 della Licenza sia (a tua scelta) qualsiasi versione successiva. Viene distribuito nella speranza che sia utile, ma **senza alcuna garanzia**.

### Componenti di terze parti

Il codice sorgente in questo repository è AGPL-3.0. L'APK pubblicato su Google Play collega anche la **Google Play Billing Library** (© Google LLC, sotto la licenza proprietaria Android Software Development Kit License), usata solo per l'abbonamento facoltativo Saldito Pro. Non fa parte del codice di Bambua e non è in questo repository: Gradle la scarica in fase di compilazione. Il suo registro di utilizzo, che riporta a Google l'uso dell'API, è escluso dalla compilazione. Dettagli in [NOTICE](../../NOTICE).
