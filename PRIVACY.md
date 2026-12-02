# Privacy — eduwisp-app-famiglia

Documento vivo. Riferimenti: [ADR-0022](https://eduwisp.org/docs/decisioni/0022-app-mobili/), [ADR-0018](https://eduwisp.org/docs/decisioni/0018-interfaccia-per-ruoli/), [quadro normativo](https://eduwisp.org/docs/sicurezza-privacy/quadro-normativo/).

- **Solo i propri figli**: il server applica gli stessi permessi del portale; un figlio di un'altra famiglia dà «non trovato» e il tentativo è registrato.
- **Figli maggiorenni**: senza il loro consenso dal tablet l'app mostra solo che sono maggiorenni, nessun dato.
- **Sul telefono**: indirizzo del server, token di accesso (cifrato con il Keystore), ruolo scelto, numero dell'ultimo controllo, abbinamento tra studente e figlio del controllo familiare (solo numeri, mai inviato, cancellato uscendo; ADR-0026). **Nessun altro dato dei figli** salvato: l'app lo chiede al server ogni volta.
- **Inviati al server della scuola**: utente e password all'accesso (la password non si salva), modello del telefono (per l'elenco degli accessi), i pareri sulle richieste di app con la motivazione, che restano registrati e sono visibili a docenti, coordinatore e dirigente.
- **Niente backup** nel cloud né trasferimento ad altri dispositivi; solo HTTPS e solo autorità di certificazione di sistema (per eduwisp.org le chiavi delle radici sono fissate).
- **Verifica in due passaggi** (ADR-0025): il segreto TOTP sta nell'app di autenticazione scelta dal genitore, non in questa app; obbligatoria per il controllo familiare.
- **Controllo familiare protetto**: si apre solo dopo impronta, volto o PIN del telefono; le schermate con posizione, codici e segreti non finiscono in screenshot, registrazioni o anteprime delle app recenti.
- **Notifiche**: solo il numero di richieste che aspettano un parere e di novità del controllo familiare, senza nomi.
- **Controllo familiare completo** ([ADR-0024](https://eduwisp.org/docs/decisioni/0024-controllo-familiare-completo/)): l'app mostra, senza salvarli, l'ultima posizione del telefono del figlio, il suo uso degli ultimi giorni, le regole, gli avvisi e le richieste. Invia al server le decisioni del genitore: regole, pausa, sì/no al tempo extra, tempo extra per singola app, posizione e limite di ogni dispositivo, permesso di togliere l'app, telefoni tolti dall'elenco, nome e data di nascita facoltativa del figlio. Le tessere della mappa arrivano dal server della famiglia, non da OpenStreetMap. Il pulsante «Apri in un'app di mappe» passa la posizione all'app di mappe scelta dal genitore, sul suo telefono.
- **Nessun servizio di terzi**: niente statistiche, pubblicità, Firebase o Play Services.
- Disconnettendosi, il token viene revocato sul server.

---

🇬🇧 *Only one's own children (server-side permissions, denied attempts are logged); adult students' data only with their consent; on the phone only server address, encrypted token and chosen role; opinions on app requests are sent to the school and recorded; no cloud backup, HTTPS only, notifications without names, no third-party services. Full family control (ADR-0024): the app shows without storing the child's phone latest location, usage, rules, alerts and requests; map tiles come through the family server, never directly from OpenStreetMap.*
