<p align="center"><img src="https://raw.githubusercontent.com/EduWISP/.github/main/branding/eduwisp-mark.svg" alt="EduWISP" height="72"></p>

# eduwisp-app-famiglia

**App per le famiglie** · *Family app*

App Android per genitori e tutori degli studenti ([ADR-0022](https://eduwisp.org/docs/decisioni/0022-app-mobili/)), con gli stessi permessi del portale: **solo i propri figli**.

| Voce | Cosa vede e fa |
|---|---|
| I miei figli | per ogni figlio: classe, stato del **tablet della scuola** e ultimo contatto, **app consentite** (anche quelle approvate solo per lui), app sbloccate ora dal docente, richieste di app |
| Richieste di app | le richieste fatte dai figli dal tablet: motivazione, pareri, decisione; finché sono in attesa si può dare un **parere favorevole motivato** (si può aggiornare). Decide il docente ([ADR-0021](https://eduwisp.org/docs/decisioni/0021-richieste-di-app/)) |
| Figli maggiorenni | senza il loro consenso dal tablet si vede solo che sono maggiorenni, nessun dato ([ADR-0018](https://eduwisp.org/docs/decisioni/0018-interfaccia-per-ruoli/)) |
| Controllo familiare | per il **telefono personale del figlio**, se la famiglia lo sceglie ([ADR-0024](https://eduwisp.org/docs/decisioni/0024-controllo-familiare-completo/)): dove si trova **adesso** sulla mappa OpenStreetMap (nessuno storico), tempo d'uso di oggi, **pausa** immediata, regole (tempo al giorno, pausa notturna, app bloccate), richieste di tempo extra (sì/no), avvisi, collegamento del telefono con un codice, permesso di togliere l'app. **I due genitori** seguono il figlio insieme: uno invita l'altro con un codice valido 24 ore; ognuno può smettere di seguire, ma nessuno può escludere l'altro. Il telefono usa l'app [eduwisp-family-android](https://github.com/EduWISP/eduwisp-family-android) |
| Amministratore | il **«vedi come»** una famiglia, in sola lettura e registrato |

Chi è anche docente nello stesso istituto usa qui solo il ruolo di familiare; per il lavoro c'è [EduWISP Scuola](https://github.com/EduWISP/eduwisp-app-scuola). Il **controllo familiare completo** usa dati separati da quelli della scuola: la scuola non li vede mai. La scheda compare solo se il server ha il modulo [eduwisp-family](https://github.com/EduWISP/eduwisp-family); chi non ha figli a scuola apre direttamente quella.

> 🧪 **Stato: prototipo v0.** Provata sull'emulatore Android 15 con la [demo](https://demo-school.eduwisp.org): utente `demo`, password `demo` (sola lettura), poi «Vedi come» una famiglia.

🇬🇧 *Android app for parents and guardians (ADR-0022): only their own children; school tablet status, allowed apps, app requests with a reasoned favourable opinion (the teacher decides); adult students' data only with their consent. **Status: prototype v0**; try it with the demo (user `demo`, password `demo`, read-only, then "View as" a family).*

## Scelte / Design choices

- Kotlin e Jetpack Compose; **nessun servizio Google** (niente Firebase né Play Services, [ADR-0009](https://eduwisp.org/docs/decisioni/0009-solo-software-libero/)).
- Accesso con utente e password dati dalla scuola; il token del telefono è cifrato con il **Keystore** di Android; solo HTTPS; niente backup nel cloud.
- Nessuna copia dei dati dei figli sul telefono: l'app chiede al server ciò che mostra.
- Le richieste che aspettano un parere e le novità del controllo familiare (avvisi, richieste del figlio) si controllano **ogni 15 minuti** (WorkManager); la notifica dice solo quante sono, senza nomi, perché compare sulla schermata di blocco.
- La mappa disegna le tessere di OpenStreetMap chieste **al server della famiglia** (`/tiles/…`, proxy con cache): i server esterni non ricevono richieste dal telefono e quindi non vedono la zona del figlio.

## Compilare / Build

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Serve l'API [`eduwisp-api`](https://github.com/EduWISP/eduwisp-api) sul server dell'istituto (rilascio 0.9.1 o successivo di `ansible-eduwisp`).

## Privacy

Dati trattati e regole: [PRIVACY.md](PRIVACY.md) e l'[informativa dell'app](https://eduwisp.org/docs/sicurezza-privacy/app-famiglia/). Il rispetto della normativa su privacy e minori è un vincolo bloccante ([ADR-0008](https://eduwisp.org/docs/decisioni/0008-conformita-normativa/)).

## Licenza / License

**AGPL-3.0-or-later**, con termini aggiuntivi di attribuzione e tutela del nome (sezione 7): vedi [LICENSE](LICENSE) e [NOTICE.md](NOTICE.md). Chi usa o modifica EduWISP deve sempre indicare «Basato su EduWISP» e non può usare il nome e il logo per versioni modificate. Licenza scelta secondo le [linee guida AgID](https://eduwisp.org/docs/decisioni/0006-licenza/) per il software usato via rete.

*AGPL-3.0-or-later with additional attribution and trademark terms (section 7): see LICENSE and NOTICE.md.*

I contributi richiedono il [DCO](https://github.com/EduWISP/.github/blob/main/CONTRIBUTING.md#dco) (`git commit -s`).
