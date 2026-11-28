# Privacy — eduwisp-app-famiglia

Documento vivo. Riferimenti: [ADR-0022](https://eduwisp.org/docs/decisioni/0022-app-mobili/), [ADR-0018](https://eduwisp.org/docs/decisioni/0018-interfaccia-per-ruoli/), [quadro normativo](https://eduwisp.org/docs/sicurezza-privacy/quadro-normativo/).

- **Solo i propri figli**: il server applica gli stessi permessi del portale; un figlio di un'altra famiglia dà «non trovato» e il tentativo è registrato.
- **Figli maggiorenni**: senza il loro consenso dal tablet l'app mostra solo che sono maggiorenni, nessun dato.
- **Sul telefono**: indirizzo del server, token di accesso (cifrato con il Keystore), ruolo scelto, numero dell'ultimo controllo. **Nessun dato dei figli** salvato: l'app lo chiede al server ogni volta.
- **Inviati al server della scuola**: utente e password all'accesso (la password non si salva), modello del telefono (per l'elenco degli accessi), i pareri sulle richieste di app con la motivazione, che restano registrati e sono visibili a docenti, coordinatore e dirigente.
- **Niente backup** nel cloud né trasferimento ad altri dispositivi; solo HTTPS.
- **Notifiche**: solo il numero di richieste che aspettano un parere, senza nomi.
- **Nessun servizio di terzi**: niente statistiche, pubblicità, Firebase o Play Services.
- Disconnettendosi, il token viene revocato sul server.

---

🇬🇧 *Only one's own children (server-side permissions, denied attempts are logged); adult students' data only with their consent; on the phone only server address, encrypted token and chosen role; opinions on app requests are sent to the school and recorded; no cloud backup, HTTPS only, notifications without names, no third-party services.*
