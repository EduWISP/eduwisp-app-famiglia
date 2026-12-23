# Pubblicazione su Google Play

Scheda (testi, icona, immagine in evidenza, schermate): [`fastlane/metadata/android/`](../../fastlane/metadata/android/), in italiano (`it-IT`) e inglese (`en-US`). Le schermate vengono dalla demo, con soli dati fittizi.

## Pacchetto

Il pacchetto (AAB) si firma con la **chiave di caricamento** del progetto (Play App Signing: l'app finale la firma Google). Compilazione: `./gradlew bundleRelease`, poi `jarsigner`.

## Dati per la revisione

- Accesso: server `https://demo-school.eduwisp.org`, utente `demo`, password `demo` (sola lettura, dati inventati); poi «Vedi come» una famiglia, per esempio «Sofia Benedetti» (richiesta di app in attesa) o «Vittoria Bernardi» (figlio maggiorenne senza consenso).
- Controllo familiare: con lo stesso accesso, scheda **«Controllo familiare»** in basso → «Giulia (esempio)»: posizione sulla mappa (luogo pubblico, dati inventati), richiesta di tempo extra, uso di oggi, regole. In sola lettura i pulsanti per modificare non compaiono.
- Informativa privacy: <https://eduwisp.org/docs/sicurezza-privacy/app-famiglia/> (inglese: <https://eduwisp.org/docs/en/security-privacy/app-family/>).
- Categoria: Istruzione. Destinatari: adulti (genitori e tutori), **non** bambini.
- Pubblicità: no. Acquisti: no.

## Sicurezza dei dati (risposte proposte)

| Domanda | Risposta |
|---|---|
| L'app raccoglie o condivide dati? | Raccoglie: sì (verso il server dell'istituto). Condivide con terzi: **no** |
| Dati raccolti | **Informazioni personali → Nome**: il nome del figlio inserito dal genitore nel controllo familiare, per **funzionalità dell'app**; facoltativo (solo chi usa il controllo familiare) |
| | **Informazioni personali → Altre informazioni**: la data di nascita del figlio, facoltativa, per **funzionalità dell'app** (maggiore età) |
| | **Attività nell'app → Altre azioni**: regole, pause, risposte alle richieste di tempo extra, permesso di togliere l'app, inviti; per **funzionalità dell'app**; facoltativo |
| | **Informazioni personali → ID utente** (nome utente dell'istituto), per **funzionalità dell'app** e **gestione dell'account**; obbligatorio |
| | **Attività nell'app → Altri contenuti generati dagli utenti**: la motivazione del parere sulle richieste di app, per **funzionalità dell'app**; non temporanea, obbligatoria per dare il parere |
| | **Informazioni sul dispositivo o altri ID** → no (il modello del telefono serve solo a riconoscere l'accesso: indicarlo come «ID utente/account» se richiesto) |
| Dati elaborati solo sul dispositivo | ruolo scelto, numero di richieste in attesa |
| Crittografia in transito | **sì** (solo HTTPS) |
| Eliminazione dei dati | sì: URL <https://eduwisp.org/docs/sicurezza-privacy/app-famiglia/#cancellazione-dei-dati>; uscendo dall'app il token viene revocato; l'account lo gestisce l'istituto |
| Posizione, contatti, foto, file, audio, cronologia, identificativi pubblicitari | **no** |

L'app mostra dati dei figli letti dal server (della scuola o del controllo familiare) senza salvarli sul telefono. Per Play «raccogliere» significa trasmettere dati fuori dal dispositivo: la **posizione del figlio non è raccolta da questa app** (la raccoglie l'app del figlio, fuori da Play, e qui arriva dal server). L'app non chiede il permesso di posizione.

## Norme sulle app di monitoraggio

Il controllo familiare rientra nelle norme di Google Play sullo stalkerware ([Malware → Stalkerware](https://support.google.com/googleplay/android-developer/answer/9888380), [flag `isMonitoringTool`](https://support.google.com/googleplay/android-developer/answer/12955211)):

- **App del figlio** (eduwisp-family-android, fuori da Play): flag `isMonitoringTool` = `child_monitoring`, notifica sempre visibile, icona riconoscibile, nessun tracciamento nascosto.
- **Questa app** non controlla il telefono su cui gira, quindi **non** ha il flag (Play Protect avviserebbe il genitore di un monitoraggio del suo telefono). La scheda dello store **dichiara** la funzione di controllo dei figli, dice che non va usata per altre persone e non contiene link ad APK esterni.
- Se la revisione chiede di più, la risposta va cercata nel supporto della Play Console, non aggirata.

## Test chiuso

Tester: gruppo [eduwisp-tester@googlegroups.com](https://groups.google.com/g/eduwisp-tester). Per un account sviluppatore personale nuovo Google chiede almeno 12 tester per 14 giorni prima della produzione.
