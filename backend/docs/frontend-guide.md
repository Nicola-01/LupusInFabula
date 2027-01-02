# Guida all'API per il frontend

Il contratto preciso (URL, corpi, risposte, codici, errori `ProblemDetail`, campi nullable) è in `openapi.yaml`,
generato dal codice. Con il backend
avviato c'è anche la UI interattiva: http://localhost:9090/swagger-ui.html. Questa guida spiega **come si
usa** l'API: i flussi, le regole che il frontend deve conoscere, cosa mostrare a chi.

Il backend decide tutto: regole, bersagli validi, chi vede cosa. Il frontend **non ricalcola nessuna
regola di gioco**: mostra quello che riceve e manda le scelte dell'utente. Se una richiesta è sbagliata il
backend risponde 400 con la spiegazione.

## 1. Convenzioni

- JSON in camelCase. Gli enum sono stringhe con il nome della costante (`"WOLF"`, `"NIGHT"`, `"MAUL"`).
- Date ISO-8601 in UTC (`"2026-11-29T20:15:00Z"`).
- Le persone si identificano con lo **username** (anche nelle azioni di gioco), le partite con il
  **`publicId`** (es. `"abc-def-ghi"`), che è anche l'URL della pagina.
- Valori `null` = "assente" (es. `target: null` = nessun bersaglio, `winner: null` = partita in corso).

## 2. Login, sessione, CSRF

- **Sessione con cookie.** `POST /login` `{"user": "<username o email>", "password": "...", "keepLogged": true}`
  → 204 e cookie `JSESSIONID` (più `remember-me` se `keepLogged`). `POST /signup`
  `{"username","password"}` → 201, già loggato. L'email non si invia: il server la imposta a `<username>@lupus.com` (anche in `PUT /user/me`, quando cambi lo username). `POST /logout` → 204.
- **Chi sono:** `GET /api/session` → 200 `{user: {username, email}, gamemaster, currentGame}` (`gamemaster` = `publicId`
  della partita in corso di cui sei master, o null; `currentGame` = `publicId` della partita in corso in cui sei master
  **o** giocatore, o null; usa `currentGame` per il pulsante "torna alla partita"), oppure 401 se non sei loggato. È il modo per sapere
  all'avvio se l'utente è loggato.
- **CSRF (obbligatorio per POST/PUT/DELETE).** Il backend mette un cookie `XSRF-TOKEN` leggibile da JS; ogni
  richiesta che modifica qualcosa deve rimandarne il valore nell'header `X-XSRF-TOKEN`. Senza: 403
  `"Invalid or missing CSRF token"`. Ogni GET (verificato su `GET /api/rules/roles` e `GET /game/live`, anche da anonimo) imposta il cookie: fanne una all'avvio per riceverlo
  il cookie, poi leggilo da `document.cookie` a ogni richiesta (cambia dopo login e logout). Il cookie
  viaggia da solo con `fetch` sullo stesso dominio (`credentials: "same-origin"`, il default).
- In sviluppo il frontend gira su Vite e un **proxy** inoltra al backend su `localhost:9090` i percorsi
  `/game`, `/user`, `/api`, `/login`, `/signup`, `/logout`, `/v3`, e `/gameWS` con `ws: true`. Non usare
  `changeOrigin`: il WebSocket accetta solo connessioni dallo stesso sito (stesso host nell'header
  `Origin`). Se una pagina del frontend ha lo stesso percorso di un'API (es. una pagina `/login`), il proxy
  deve inoltrare solo i non-GET (opzione `bypass`).

## 3. Errori

Ogni errore è un **ProblemDetail** (RFC 9457): `{"status": 400, "title": "Bad Request", "detail": "..."}`.
- 400 di validazione: in più `errors: {campo: messaggio}` (es. password troppo corta) → mostrali sui campi.
- 401 = non loggato (o credenziali sbagliate al login), 403 = non puoi (non sei il master, CSRF), 404 =
  partita/utente inesistente, 409 = conflitto (es. conferma già data, username già usato, account con una
  partita in corso).
- Mostra `detail` all'utente: è pensato per essere letto.

## 4. Mappa delle pagine e delle API

| Pagina | API |
|---|---|
| Login / registrazione | `POST /login`, `POST /signup`, `POST /logout`, `GET /api/session` |
| Home | `GET /game/live` (partite in corso, pubblico), `GET /game/list` (le mie, da master o giocatore, dalla più recente, max 50; `[]` se nessuna; ogni riga ha `players`, `round`, `phase`, `subphase`, oltre a `publicId`, `startedAt`, `endedAt`, `winner`, `master`, `masterColor`) |
| Regole | `GET /api/rules/roles` (ruoli per fazione, con descrizione) |
| Profilo mio | `GET/PUT/DELETE /user/me`, colore `PUT /user/me/color`, amici `GET/POST/DELETE /user/me/friend`, mazzi `GET/POST /user/me/deck`, `PUT/DELETE /user/me/deck/{id}` |
| Profilo di un altro | `GET /user/{username}`, `GET /user/{username}/logs`, `GET /user/{username}/statistic`, `GET /user/{username}/deck` |
| Ricerca utenti | `GET /user/search/{text}` |
| Nuova partita | `GET /api/rules/roles`, `GET /game/settings`, amici e mazzi, `POST /game/create` |
| Partita | `GET /api/village/{id}`, `GET /game/status/{id}`, `/game/players/{id}`, `/game/configuration/{id}`, `/game/logs/{id}`, `/game/marks/{id}`, `/game/insights/{id}`, `GET/POST /game/actions/{id}`, `POST /game/status/{id}`, WebSocket `/gameWS/{id}` |

**Lingua delle descrizioni:** `GET /api/rules/roles` dà a ogni ruolo due testi, entrambi oggetti con tutte le
lingue `{en, it}`: `shortDescription` (il testo breve della carta, circa 120 caratteri al massimo) e `description`
(le regole complete del ruolo, per il dialogo di dettaglio e la pagina delle regole). `GET /game/settings` ha una
sola `description` con le lingue, es. `{"en": "He is a farmer...", "it": "È un contadino..."}`. Il frontend sceglie la
chiave della lingua dell'utente (fallback `en`) e cambia lingua senza nuove richieste. I nomi dei ruoli (`name`)
restano codici (`WOLF`): li traduce il frontend.

**Pubbliche (anche senza login):** `status`, `players`, `configuration`, `logs`, `marks`, `live`, `/user/{username}/logs`
e `/statistic`. Un visitatore può guardare una partita, ma vede solo ciò che è pubblico. Il resto chiede il
login (401).

**Colore del giocatore:** `PUT /user/me/color` con `{"color": "#e11d48"}` (formato `#` + 6 esadecimali, anche
maiuscole: il server salva in minuscolo) imposta il colore che gli altri vedono; `{"color": null}` torna al default.
Risposta `204` senza corpo; `400` se il formato non è valido; `401` senza login. Il campo `color` (stringa o `null`)
compare in `GET /user/me`, `GET /user/{username}`, `GET /game/players/{publicId}`, `GET /user/me/friend`
(e nella risposta di `POST /user/me/friend`) e `GET /user/search/{text}`: mostra ogni utente con il suo colore, e
usa un colore di default quando è `null`. Dentro `GET /api/session` il colore è `user.color`; in `GET /game/list`
(`masterColor`) e `GET /game/live` (`masterColor`) è il colore del master della partita.

## 5. Creare una partita

`POST /game/create` → 201 `{publicId}`:
```json
{ "players": ["anna", "bob", "carl", "dan", "eve", "fred"],
  "roles": {"WOLF": 1, "SEER": 1, "FARMER": 4},
  "settings": ["MASTER_FREE"],
  "timerMinutes": 3 }
```
- `players` in ordine di posto al tavolo (conta per i vicini della peste), almeno 5. Chi crea è il **master**: senza
  `MASTER_FREE` non deve essere tra i giocatori; con `MASTER_FREE` gioca anche lui e deve esserci.
- `roles`: quante carte per ruolo; devono essere tante quanti i giocatori (con `LARGER_ROLE_NUMBER` di più:
  le carte in eccesso vengono scartate a caso). Il backend controlla equilibrio e massimi per ruolo
  (400 con spiegazione). Ogni ruolo dell'API ha `maxNumber` e `minNumber`: un ruolo nel mazzo ha 0 carte oppure
  tra `minNumber` e `maxNumber` (400 altrimenti). Per ora solo il massone ha `minNumber` 2 (0 o 2 carte).
- `settings`: da `GET /game/settings` (nome + `description` con le lingue, vedi sezione 4), `timerMinutes` 1–30 o null (niente timer).
- Un utente può avere **una sola partita aperta**, da master o da giocatore: altrimenti 409 "You are already in a game".

## 6. Come gira una partita

Stato in `GET /game/status/{id}`: `round`, `phase` (`NIGHT`/`DAY`), `subphase`, `startedAt`, `endedAt`,
`winner`, `settings`, `timerMinutes`, `deadline`, `master`.

Ciclo di un round, `subphase`:
1. `NIGHT`: i ruoli con un potere agiscono (lupi, veggente, cavaliere, ...).
2. `VOTE`: votano tutti (anche i morti). Se c'è un pareggio → `BALLOT_1` (votano i vivi, tra i candidati) →
   eventuale `BALLOT_2` (in caso di nuovo pareggio, sorteggio).
3. `EXTRA` (solo se serve): dopo il rogo, la vendetta di Sam (votato morto) e la peste di un unto vivo. `EXTRA`
   compare solo se `GET /game/actions` offre qualcosa (`REVENGE` o `PLAGUE`). Altrimenti la risposta del rogo è
   già la notte successiva (`round + 1`, `NIGHT`): non c'è nulla da chiudere. Se `EXTRA` è aperta, il master la
   chiude con `{"actions": []}` (nessuna vendetta).
4. Poi round successivo, di nuovo `NIGHT`. La partita finisce quando c'è un vincitore (`winner`,
  `endedAt`).

**`GET /game/actions/{id}` è il cuore della UI di gioco.** Dice cosa si può mandare adesso:
`{round, phase, subphase, actions: [{type, actors, targets, required, collective, count}], pending, plagueReports, pack, confirmed, confirmTotal}`.
- Ogni voce di `actions` è una cosa da decidere: `type` (es. `MAUL`), `actors` (chi può farla), `targets`
  (bersagli validi), `required` (false = si può omettere, es. lo sceriffo che non spara).
- `count` = quanti bersagli diversi mandare, una riga per bersaglio: 2 per `SWAP` (il traghettatore) e `RAGE`,
  1 o 2 per `CHARM` (il pifferaio, 2 da 8 giocatori), 1 per gli altri. In MASTER_FREE il traghettatore manda
  **due** `SWAP` nella stessa richiesta: una sola conferma (con uno solo: 400, niente salvato). `VISIT` è facoltativa:
  per restare a casa si manda `VISIT` con `target: null`.
- `VOTE`: ogni `actor` è un votante, ognuno sceglie un bersaglio tra `targets` (non se stesso). Con il master
  servono **tutti** i voti: nessuna astensione, altrimenti 400.
- `MAUL`: **uno** degli `actors` (il lupo che attacca) su uno dei `targets`. Le altre voci: l'unico actor.
- Lista vuota = niente da fare (partita finita, o in MASTER_FREE niente per te adesso).
Il frontend costruisce il form da qui, senza conoscere i ruoli.

**`POST /game/actions/{id}`** manda la sottofase:
- `NIGHT` / `EXTRA`: `{"actions": [{"actor": "anna", "type": "MAUL", "target": "bob"}, ...]}`. In `EXTRA` la
  richiesta vuota `{"actions": []}` chiude il giorno (come sopra, solo se `EXTRA` è aperta).
- `VOTE` / `BALLOT_*`: `{"votes": [{"voter": "anna", "target": "bob"}, ...]}`
- **peste di giorno** (`VOTE`, `BALLOT_*`, `EXTRA`): una voce `PLAGUE` compare quando c'è un unto; si manda in
  una POST **a parte** con solo `actions` (votes e actions insieme = 400). Con il master: actor = l'untore,
  l'unto muore subito e la sottofase resta; poi si manda il voto.
- risposta `PlayResponse`: nuovo `round/phase/subphase`, `deaths`, `eliminated` (il votato), `candidates` (del
  ballottaggio), `insights` e `toldBlocked` (risposte private, solo al master), `winner`.

**Comandi** `POST /game/status/{id}` `{"command": "...", "minutes": n}` (solo il master, tranne `TIMEOUT`):
`END_GAME` (chiude con `winner` = `DRAW`), `PREVIOUS_SUBPHASE` / `PREVIOUS_PHASE` (torna indietro: annulla le
azioni da quel punto, riapre anche una partita finita), `SKIP_DAY` (salta il giorno), `TIMER_EXTEND`
(+`minutes`, 1–10), `TIMER_EXPIRE` (fa scadere il timer ora), `TIMEOUT` (vedi MASTER_FREE).
Risposta: il nuovo status.

**Timer.** `deadline` = quando scade la sottofase (null = niente timer, o in `EXTRA`). Il backend non fa
scadere niente da solo: il frontend mostra il conto alla rovescia da `deadline` (aggiornato a ogni `update`
del WebSocket, niente polling).

## 7. Partita con il master

Il master (chi ha creato la partita, senza `MASTER_FREE`) vede tutti i ruoli e manda lui ogni sottofase
con le scelte che i giocatori gli dicono al tavolo. I giocatori nell'app guardano soltanto: ruolo proprio
(e dei compagni) in `players`, morti, log, timer, le risposte private in `insights`.

**Voti in diretta:** mentre il master compila il form del voto, manda la bozza sul WebSocket (sezione 9);
tutti la vedono subito.

**Azioni in diretta:** mentre il master compila il form della notte o degli extra, manda la bozza sul WebSocket
(sezione 9). Il server la filtra per ogni spettatore con le regole del log (sezione 10): ognuno riceve solo le
frecce delle azioni che potrebbe leggere nel log. Una lista `logs` vuota vuol dire nessuna freccia.

## 8. MASTER_FREE

Nessuno conduce: ogni giocatore seduto gioca dal suo telefono. Il creatore gioca come gli altri (vede solo
le sue cose) ma può ancora usare i comandi.
- `GET /game/actions/{id}` mostra **solo le voci in cui ci sei tu**. Mandi solo azioni tue: `actor` (o
  `voter`) = il tuo username.
- **Ogni giocatore vivo conferma ogni notte**, anche senza poteri: con l'azione `SLEEP` (offerta in
  `actions`). Serve a non far capire chi ha un potere. La notte si chiude quando tutti hanno confermato.
- **Attacco del branco.** I lupi scelgono insieme, in diretta (bozza, sezione 9), quale lupo attacca. Poi **solo quel
  lupo** manda la sua `MAUL` (con `actor` = sé e la vittima): è l'unica conferma del branco. Gli altri lupi non mandano
  nulla: vedono solo le frecce della bozza. Un lupo che manda `actor` di un altro lupo riceve 400; un secondo lupo mentre
  un attacco è già confermato riceve 409. Chi attacca può cambiare la sua vittima finché la notte è aperta.
  Eccezione: se attacca tutto il branco (mazzo senza illusionista e kamikaze, più di un lupo che può attaccare, nessun
  esploratore o berserker), l'opzione `MAUL` ha `collective: true`: tutti i lupi vivi confermano la stessa vittima, e
  l'`actor` inviato è ignorato dal server (resta obbligatorio nel JSON).
  In `GET /game/actions` il campo `pack` (solo per un membro vivo del branco, di notte, quando il branco può attaccare)
  elenca i lupi vivi: serve a mostrare chi manca all'accordo. Fuori dal branco `pack` è `[]`.
  `confirmed` / `confirmTotal` (solo MASTER_FREE) sono quanti hanno confermato il passo in corso sul totale atteso (notte: i vivi; voto: i votanti; `0`/`0` in EXTRA, con master e a fine partita): il bottone di conferma può mostrare `8/11`. Sono solo numeri, mai nomi.
- **Log.** In una riga `MAUL` del branco collettivo, `actors` è il branco vivo di quella notte; per le altre righe è
  `[actor]`, e `[]` se l'attore è nascosto. `actor` resta il lupo tecnico di quella riga, non va mostrato come chi ha attaccato.
- La conferma è definitiva (seconda POST nella sottofase = 409). Eccezione: il **branco**. Ogni membro
  vivo conferma la stessa scelta (`MAUL` con actor = il lupo che attacca e target = la vittima); finché
  non sono d'accordo si può riconfermare. `pending` mostra le conferme del branco ai suoi membri.
  La bozza è in diretta: mentre un membro sceglie, i compagni vivi la vedono subito sul WebSocket (sezione 9);
  la conferma però va sempre con la POST.
- **Peste:** durante il voto, se l'unto "parla", un vivo manda `PLAGUE` con actor = sé e target = l'unto;
  altri confermano con la stessa azione. Non conta come voto (si vota comunque). `plagueReports` = `{target, reports, needed}`: con la maggioranza
  l'unto muore subito.
  Se la sottofase continua, i voti già dati al morto spariscono (da `votes` sul WebSocket): chi li aveva dati deve
  votare di nuovo.
- **Timer scaduto:** qualunque giocatore manda il comando `TIMEOUT` quando `deadline` è passata: di notte chi
  non ha confermato non fa nulla, di giorno chi non ha votato vota a caso.
- Le risposte private non arrivano nella risposta della POST: si leggono da `GET /game/insights/{id}`.
- I voti confermati sono pubblici in diretta (WebSocket, sezione 9).

## 9. WebSocket `/gameWS/{publicId}`

`new WebSocket((https ? "wss://" : "ws://") + location.host + "/gameWS/" + publicId)`. Pubblico (anche senza
login); il login, se c'è, è letto dal cookie. Messaggi JSON di testo:

| Messaggio | Direzione | Significato |
|---|---|---|
| `{"type":"update"}` | server → tutti | La partita è cambiata: **ricarica** status, players, actions, logs, insights. Nessun dato dentro. |
| `{"type":"votes","votes":{"anna":"bob","carl":null}}` | server → tutti | Voti in diretta (votante → bersaglio, null = non ancora). Con il master: la sua bozza. In MASTER_FREE: i voti confermati, mandati dopo ogni `update` in VOTE/BALLOT_* (un `{}` all'apertura del voto = azzera). Chi si connette li riceve subito. |
| `{"type":"votes","votes":{...}}` | master → server | Solo il master di una partita con master, durante VOTE/BALLOT_*: la bozza del form. Altrimenti ignorato. |
| `{"type":"pack","draft":{"attack":"MAUL","actor":"Japo","targets":["Nick"]}}` | membro vivo del branco → server | Solo in MASTER_FREE, di notte: la bozza dell'attacco del branco. `attack` è `null` o `MAUL`/`EXPLORE`/`RAGE`; `actor` è `null` o un username; `targets` è un array di al più 2 username (`[]` = nessun bersaglio ancora). Una bozza parziale va bene. Non conferma nulla: la conferma resta la POST. Altrimenti ignorato. |
| `{"type":"pack","round":1,"sender":"aiorT","draft":{"attack":"MAUL","actor":"Japo","targets":["Nick"]}}` | server → altri membri vivi del branco | La bozza di un compagno, composta dal server: i tre campi del `draft` ci sono sempre, anche `null`. Mai al mittente, mai agli altri giocatori. Chi entra dopo la riceve, se è ancora nel branco nella stessa notte. |
| `{"type":"actions","actions":[{"actor":"anna","type":"MAUL","target":"bob"}]}` | master → server | Solo il master di una partita con master (non MASTER_FREE), di notte o negli extra: le righe del form, come il body della POST (`actor`, `type`, `target` null = nessun bersaglio). Al massimo 50 righe; `[]` = nessuna azione. Altrimenti ignorato. |
| `{"type":"actions","round":1,"subphase":"NIGHT","logs":[{"round":1,"phase":"NIGHT","subphase":"NIGHT","type":"MAUL","actor":"anna","target":"bob","blocked":null,"seenWolf":null,"actors":["anna","carl"]}]}` | server → ogni client | Le righe della bozza nel formato di `GET /game/logs`, filtrate per chi riceve (come la sezione 10). `logs` vuoto = nessuna freccia, anche quando il master ritira una scelta. Chi si connette nello stesso round e sottofase la riceve subito. |

Se la connessione cade, riaprila (e ricarica tutto: potresti aver perso degli `update`). Partita
inesistente: il server chiude con codice 1003.

## 10. Chi vede cosa

Le risposte sono già filtrate per chi chiede; il frontend mostra quello che riceve. Per sapere se mostrare
il form di gioco basta `GET /game/actions`: 200 = puoi giocare (anche con lista vuota), 403 = no.
- `players`: `role` null = non lo puoi vedere. Il master (con master) vede tutti i ruoli; un giocatore il
  suo e quelli dei compagni (branco, massoni, ...); un visitatore nessuno. **A partita finita tutti vedono
  tutto.** `dead`, `deathRound`, `deathPhase`, `deathSubphase` sono pubblici. `anointed` è pubblico: vero se il
  posto è vivo e unto oggi (la catena segue la peste e finisce al tramonto); a partita finita è sempre falso.
- `logs`: righe `{round, phase, subphase, type, actor, target, blocked, seenWolf, actors, landedOn, outcome, seen}`
  in ordine di gioco. `landedOn` (bersaglio reale dopo lo scambio del traghettatore, se diverso da `target`) lo vedono
  il master e, a fine partita, tutti; `target` di una peste di notte che è caduta altrove è già il bersaglio reale,
  anche per chi l'ha mandata. `outcome` (`NOBODY_HOME` casa vuota, `INVITED` invitato dall'oste, `SCORED` punto
  dell'avvoltoio) lo vede chi vede l'azione. `seen` solo per `WATCH` (chi è andato dal sorvegliato, lui escluso) e
  `TRACK` (dove è andato il pedinato): `[]` = nessuno, `null` = non leggibile (altra azione, bloccata, invitata, o
  non ti riguarda). Tutti e tre sono `null` se non esistono per quella riga.
  Durante la partita: il giorno è pubblico (la peste di giorno con `actor` null, per non rivelare l'untore),
  la notte solo le tue azioni e quelle del branco se ne fai parte. A notte chiusa la peste di notte (l'unzione)
  è pubblica con `actor` null, se non è bloccata: nessuno vede chi unge. Il master e, a fine partita, chiunque
  vedono tutto, anche `blocked` (bloccato dall'illusionista) e `seenWolf` (la risposta a veggente/medium).
- `insights`: le tue risposte private (veggente, medium, dorky: `wolf` true/false) e i round in cui sei stato
  bloccato. Login richiesto.
- `configuration`: il mazzo della partita.

### Segni sul tavolo: `GET /game/marks/{id}`

Pubblico (anche senza login, come `logs`). Lo stato lasciato dai ruoli, da disegnare sui posti; è calcolato dal log a
ogni richiesta, non è salvato: un comando per tornare indietro lo cancella da solo.

```json
{ "marks": [{ "type": "CHARMED", "owner": "nick", "target": "anna", "round": 2 }], "pointsNeeded": null }
```

- `type`: `CHARMED` (incantato dal pifferaio), `HUNTED` (il bersaglio del boia, round 1, c'è dall'inizio della partita: lo vede solo il boia),
  `BET` (puntato dallo scommettitore), `POINT` (il morto che ha dato il punto all'avvoltoio), `INVITED` (l'invitato di
  quella notte, vale per quel `round`).
- `owner`: chi ha lasciato il segno; `null` solo per un `CHARMED` che vedi come incantato (il pifferaio resta nascosto).
- `target`: il posto sul quale è il segno (il bersaglio reale). `round`: da quale notte vale il segno.
  Tutti i segni tranne `HUNTED` si ricalcolano dal log: un comando per tornare indietro li toglie; `HUNTED` resta.
- Chi vede cosa: tutto se sei il master (partita con master) o a partita finita. Altrimenti i tuoi segni (`owner` = te),
  i `CHARMED` su di te (senza `owner`) e gli `INVITED` su di te (con l'oste come `owner`). Anonimo o spettatore: `[]`.
- `pointsNeeded`: i punti con cui vince l'avvoltoio (2 fino a 8 giocatori, 3 da 9), se c'è un avvoltoio e tu sei
  l'avvoltoio, il master o a partita finita; altrimenti `null`. Anche con 0 punti fatti.
- Ordine: per `round`, poi ordine del log; `HUNTED` per primo.

## 11. Replay a fine partita

Con `GET /game/logs/{id}` (a fine partita completo) e `GET /game/players/{id}` (ruoli e morti) si rivede la
partita passo per passo: le righe sono in ordine (round, poi ordine di gioco), raggruppale per
`round` + `subphase`; le morti si collocano con `deathRound` + `deathSubphase` (chi va al rogo muore in
`EXTRA`).

## 12. Storico e statistiche

- `GET /user/{username}/logs`: le partite **finite** giocate, `{publicId, startedAt, endedAt, rounds, players,
  role, faction, winner, won}` (`players` = posti al tavolo).
- `GET /user/{username}/statistic`: `{mastered, roles: [{role, faction, played, wins}]}` (`mastered` = partite
  fatte da master).
