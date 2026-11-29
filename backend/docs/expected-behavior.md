# Comportamento atteso (da testare)

Lo scrive la chat che implementa, una sezione per ogni implementazione. La chat dei test scrive i
test di ogni sezione `da testare` con subagent Haiku, poi la segna `testato`.

Regole per la chat dei test:
- il valore atteso viene da qui e da `rules.md` §12, non da quello che fa il codice;
- un test che fallisce non si "aggiusta": resta `@Disabled("BUG: ...")` e il bug va in `test-bugs.md`;
- `src/main` non si tocca.

---

## 1. Lettura della partita senza account — `testato` (`AnonymousViewFlowTest`; CSRF anonimo: 403, deciso)

Decisione dell'utente: chiunque, anche senza account, può guardare una partita.

**Pubblici (nessun login, 200):**
- `GET /game/status/{publicId}`, anche con `timerMinutes` e `deadline`;
- `GET /game/players/{publicId}`;
- `GET /game/configuration/{publicId}`;
- `GET /game/live`.

**Restano protetti (401 senza login):**
- `POST /game/status/{publicId}` (comandi del master), anche se l'URL è lo stesso della GET pubblica;
- `GET /game/actions/{publicId}` e `POST /game/actions/{publicId}`;
- `POST /game/create`, `GET /game/settings`, `GET /game/list`;
- tutto `/user/**`, `/api/session`, `/api/village/**`.

**Visibilità dei ruoli per l'anonimo (`/game/players`):**
- partita in corso: nessun ruolo visibile, come uno spettatore loggato;
- partita finita: tutti i ruoli visibili.

**Casi limite:**
- partita inesistente da anonimo: 404 (non 401) sulle quattro GET pubbliche;
- un utente loggato che non gioca nella partita vede le stesse cose dell'anonimo;
- un POST anonimo su un URL pubblico in GET: 401, non 403 per il CSRF. Se esce 403, segnalarlo
  come domanda, non come bug.

---

## 2. Rogo e peste istantanei, regola 45 — `testato` (dalla chat che implementa, commit `854423e`; casi limite in `StakeEdgeFlowTest`)

Riferimento: `rules.md` §12, regole 10, 45 e 51. Coperto da `GamePlayFlowTest`, `FullGameFlowTest`,
`DayResolverTest`, `DayPlagueExtraTest` e `ActionOptionsTest`. La chat dei test può aggiungere casi
limite:
- vittoria al rogo in ogni sottofase di voto;
- peste in `EXTRA` che provoca una vittoria;
- la catena dell'unzione con più roghi e pesti mescolati;
- "torna indietro" da una partita vinta al rogo.

---

## 3. MASTER_FREE (5c) — `testato` (casi limite in `MasterFreeEdgeFlowTest`; 4 domande in `test-questions.md`) (`MasterFreeFlowTest`, 17 test; implementazione in `service/MasterFreeService`)

Riferimento: `rules.md` §12, MASTER_FREE A–D, regole 1, 4, 52. Nelle partite MASTER_FREE il master è
uno dei giocatori, non vede tutto e gioca come gli altri.

**Chi può giocare.** `POST /game/actions/{id}` e `GET /game/actions/{id}`:
- partita con master: solo il master, come prima;
- MASTER_FREE: ogni giocatore seduto, morti compresi (votano al `VOTE`). Gli altri ricevono 403,
  gli anonimi 401, una partita inesistente 404.
- In MASTER_FREE ogni giocatore manda **solo azioni sue**: `actor` = se stesso, e `voter` = se
  stesso. Un'azione a nome di un altro dà 400. Per il branco vale l'eccezione qui sotto.

**Conferme.** Prima della conferma la scelta è solo una bozza: passerà via WebSocket nello step 6 e
non viene salvata. Una POST è una conferma.
- Fuori dal branco la conferma è **definitiva**: una seconda conferma nella stessa sottofase dà 409.
- **Branco (regola B):**
  - ogni membro vivo del branco (`inPack`, cucciolo compreso) conferma la coppia (bersaglio,
    attaccante): `MAUL` con `actor` = il lupo che attacca e `target` = la vittima, oppure `EXPLORE`
    dell'esploratore, oppure due `RAGE` del berserker;
  - finché non sono tutti d'accordo, un membro può confermare di nuovo, e la nuova scelta sostituisce
    la sua precedente;
  - l'attacco vale quando **tutti** i membri vivi hanno confermato la stessa scelta;
  - l'attaccante deve essere un membro che può attaccare (per esempio non il cucciolo con altri lupi
    vivi).
- Lo sceriffo deve confermare anche se non spara (`SHOT` con `target` nullo). In MASTER_FREE ogni
  ruolo con un'azione notturna conferma, altrimenti la notte non si chiude.

**Quando si chiude una sottofase:**
- `NIGHT`: quando ogni seduto vivo con un'azione notturna fuori dal branco ha confermato **e** il
  branco è d'accordo (oppure non può attaccare). L'ultima conferma risolve la notte con le stesse
  regole del master.
- `VOTE` / `BALLOT_1` / `BALLOT_2`: quando hanno votato tutti i votanti (al `VOTE` anche i morti). Il
  rogo e la vittoria sono istantanei, come con il master (regola 51).
- `EXTRA`: se il votato è Sam ed è morto, Sam manda la vendetta (`REVENGE` con bersaglio) oppure una
  richiesta vuota, e il giorno si chiude. Altrimenti `EXTRA` non c'è: dopo il rogo si passa subito
  alla notte.

**Timer scaduto (regola C).** Comando `TIMEOUT` su `POST /game/status/{id}`:
- lo può mandare qualunque giocatore seduto, o il master;
- vale solo se `deadline` è passata, altrimenti 400; senza timer, 400;
- di notte risolve con le conferme arrivate: chi non ha confermato non fa nulla, e il branco senza
  accordo non attacca;
- di giorno ogni votante che non ha votato vota a caso tra i bersagli validi (mai per se stesso), poi
  si conta.

**Unto che parla (regola D).** Durante `VOTE` / `BALLOT_1` / `BALLOT_2`:
- un giocatore vivo segnala `PLAGUE` con `actor` = se stesso e `target` = l'unto;
- gli altri vivi confermano mandando la stessa segnalazione;
- l'unto muore quando le segnalazioni distinte di giocatori vivi sono più della metà dei vivi;
- poi vale tutto come con il master: catena, vittoria istantanea, candidati.
- Una segnalazione su chi non è unto dà 400; una seconda segnalazione dello stesso giocatore sullo
  stesso unto, 409.

**`GET /game/actions/{id}` in MASTER_FREE:**
- solo le voci in cui chi chiede è tra gli `actors`;
- le voci del branco le vede ogni membro vivo del branco, con `actors` = i possibili attaccanti;
- `pending`: le conferme già date da me, più quelle degli altri membri del branco se sono nel branco;
- `plagueReports`: per ogni unto segnalato, quante conferme ha e quante ne servono.

**Comandi del master in MASTER_FREE.** Il creatore della partita può ancora usare `END_GAME`,
`PREVIOUS_*`, `SKIP_DAY` e `TIMER_*`. "Torna indietro" cancella anche le conferme in sospeso.

**Niente fughe di informazioni.** La risposta della POST in MASTER_FREE non contiene le risposte
private (`insights`, `toldBlocked`), nemmeno a chi chiude la notte: si leggono con
`GET /game/insights/{id}`.

**Note di implementazione (decisioni non scritte nella sezione):**
- Nessuna peste in EXTRA in MASTER_FREE: la sezione prevede le segnalazioni solo in VOTE/BALLOT_1/BALLOT_2.
- Una notte in cui non si richiede nessuna conferma (es. solo contadini, branco senza attacco possibile)
  non si chiude da sola: serve un `TIMEOUT` (o la prossima conferma, che però non arriva).
- Un votante vivo al ballottaggio che muore per peste prima di votare non conta più (i voti si filtrano
  sui votanti attuali).
- `GET /game/actions` in MASTER_FREE continua a offrire il VOTE anche a chi ha già votato: il 409 avvisa.
- Le segnalazioni di peste sono di chiunque sia vivo, unto compreso (la sezione non lo esclude).
- Il `TIMEOUT` è accettato anche in EXTRA nel codice, ma in EXTRA non c'è timer, quindi dà 400.

## 4. Risposte private e ILLUSIONIST_BLOCK (5d) — `testato` (casi limite in `InsightsEdgeFlowTest`)

Riferimento: regole 23, 53, MASTER_FREE A.

**`GET /game/insights/{id}`** (login richiesto). Le risposte si salvano con l'azione
(`game_action.seen_wolf`), per `INVESTIGATE`, `LOOK` e `POINT` non bloccate.
- **giocatore seduto:** solo le sue risposte, `[{round, type, target, wolf}]`, e `blocked` = i round
  in cui è stato bloccato;
- **master di una partita con master, oppure partita finita:** quelle di tutti, con `player`;
- **altri:** lista vuota.
- Le risposte esistono solo dopo che la notte è stata risolta ("al mattino"): durante la notte le
  conferme non sono azioni salvate.
- Il dorky riceve la sua risposta (`POINT`, `wolf` = ha indicato un lupo o il cucciolo).

**`ILLUSIONIST_BLOCK`:**
- **senza l'impostazione:** il bloccato vede il round in `blocked`, anche se non aveva azioni
  (regola 53); un veggente bloccato non ha risposta per quel round;
- **con l'impostazione:** `blocked` è sempre vuoto; il veggente bloccato non ha risposta, come se
  nulla fosse (regola 23);
- in tutti e due i casi, nella risposta della POST del master, `toldBlocked` segue le stesse regole.

**Note di implementazione:**
- Il blocco non ha colonne nuove: si ricava dalle righe `BLOCK` del log (non bloccate, con bersaglio).
- Partita finita: le risposte e i blocchi sono di tutti, anche per uno spettatore o un anonimo (come i ruoli
  a partita finita in `GET /game/players`).
- `toldBlocked` nella POST del master era già corretto in `NightResolver` (regola 53 e 23): coperto solo da test.
