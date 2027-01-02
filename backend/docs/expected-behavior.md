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

## 3. MASTER_FREE (5c) — `testato` (casi limite in `MasterFreeEdgeFlowTest`; 4 domande in `test-questions.md`) (`MasterFreeFlowTest`, 18 test; implementazione in `service/MasterFreeService`)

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
- `NIGHT`: quando ogni seduto vivo fuori dal branco ha confermato (la sua azione, o `SLEEP` se non ha
  poteri notturni) **e** il branco è d'accordo (oppure non può attaccare). L'ultima conferma risolve la
  notte con le stesse regole del master. Vedi sezione 6.
- `VOTE` / `BALLOT_1` / `BALLOT_2`: quando hanno votato tutti i votanti (al `VOTE` anche i morti). Il
  rogo e la vittoria sono istantanei, come con il master (regola 51).
- `EXTRA`: se il votato è Sam ed è morto, Sam manda la vendetta (`REVENGE` con bersaglio) oppure una
  richiesta vuota, e il giorno si chiude. Finché Sam aspetta, anche i vivi possono segnalare l'unto
  (sotto): la sottofase resta `EXTRA`. Segnalazione e vendetta nella stessa richiesta: 400. Altrimenti
  `EXTRA` non c'è: dopo il rogo si passa subito alla notte.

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
- In EXTRA (se il votato è Sam morto) vale lo stesso, e la sottofase resta EXTRA.
- L'unto non può segnalare se stesso: 400.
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
- Una notte senza poteri (solo contadini) si chiude quando tutti i contadini vivi hanno mandato `SLEEP`
  (sezione 6). Un `TIMEOUT` la chiude anche con conferme mancanti.
- Un votante vivo al ballottaggio che muore per peste prima di votare non conta più (i voti si filtrano
  sui votanti attuali).
- `GET /game/actions` in MASTER_FREE continua a offrire il VOTE anche a chi ha già votato: il 409 avvisa.
- Le segnalazioni di peste sono di chiunque sia vivo, unto escluso (sezione 5).
- Il `TIMEOUT` è accettato anche in EXTRA nel codice, ma in EXTRA non c'è timer, quindi dà 400.

## 4. Risposte private e ILLUSIONIST_BLOCK (5d) — `testato` (casi limite in `InsightsEdgeFlowTest`)

Riferimento: regole 23, 53, MASTER_FREE A.

**`GET /game/insights/{id}`** (login richiesto). Le risposte si salvano con l'azione
(`game_action.seen_wolf`), per `INVESTIGATE`, `LOOK` e `POINT` non bloccate.
- **giocatore seduto:** solo le sue risposte, `[{round, type, target, wolf}]`, e `blocked` = i round
  in cui è stato bloccato, anche a partita finita;
- **master di una partita con master** (non MASTER_FREE): quelle di tutti, con `player`;
- **altri** (spettatori, anonimi, altri giocatori, anche a partita finita): lista vuota.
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
- Partita finita: nessuna differenza, le risposte restano private (sezione 5). Solo i ruoli in
  `GET /game/players` diventano visibili a tutti a partita finita.
- `toldBlocked` nella POST del master era già corretto in `NightResolver` (regola 53 e 23): coperto solo da test.

## 5. Correzioni MASTER_FREE dopo i test — `testato` (`MasterFreeFixesFlowTest`; bug T5; 1 domanda sull'anonimo)

Riferimento: decisioni prese dopo i test delle sezioni 3 e 4 (`MasterFreeFlowTest`, `MasterFreeEdgeFlowTest`,
`InsightsFlowTest`, `InsightsEdgeFlowTest`). Le sezioni 3 e 4 sopra sono già aggiornate.

1. **Peste in EXTRA (MASTER_FREE).** Se il votato è Sam morto, i vivi possono segnalare l'unto come in VOTE:
   con più della metà dei vivi l'unto muore subito, la vittoria si controlla, la sottofase resta `EXTRA`.
   La vendetta di Sam (o la richiesta vuota) chiude ancora il giorno. Segnalazione e `REVENGE` nella stessa
   richiesta: 400. Atteso: con 5 vivi, 3 segnalazioni fanno morire l'unto (`subphase` = `EXTRA`); poi la
   `REVENGE` di Sam chiude il giorno (`round` 2, `NIGHT`).
2. **Unto che non segnala se stesso.** `PLAGUE` con `actor` = `target` = l'unto: 400. La maggioranza resta
   "più della metà dei vivi": l'unto conta tra i vivi, ma non può segnalare.
3. **Risposte private anche a fine partita.** `GET /game/insights/{id}` richiede il login: anonimo, 401. Un
   giocatore seduto vede solo le sue risposte e i suoi blocchi, anche dopo la fine; il master di una partita con
   master le vede tutte; spettatori e gli altri utenti loggati non proprietari ricevono lista vuota. Atteso (`InsightsFlowTest`, dopo la fine): il veggente
   vede la sua risposta, il contadino e il lupo `[]`, l'outsider `[]`, il master ne vede una.

---

## 6. Tutti confermano ogni notte (MASTER_FREE) — `testato` (casi limite in `SleepEdgeFlowTest`)

Riferimento: `rules.md` §12, MASTER_FREE H, sezione 3 (NIGHT), regola 45. Decisione dell'utente: contro
il meta gaming, ogni seduto vivo conferma ogni notte, anche senza poteri; così la notte non rivela chi
ha poteri, e una notte senza azioni si chiude.

**Conferma senza poteri (`SLEEP`).** Un vivo senza azioni notturne, fuori dal branco, manda
`{actor: me, type: SLEEP, target: null}`:
- `GET /game/actions` di notte gli offre una sola voce: `SLEEP`, `actors` = [me], `targets` = [],
  `required` = true;
- la conferma è definitiva: una seconda `SLEEP` nella stessa notte dà 409;
- `SLEEP` da un seduto con un'azione notturna (il veggente, per esempio) dà 400;
- `SLEEP` da un morto dà 400; `SLEEP` da un membro vivo del branco dà 400 quando il branco può attaccare (il
  branco conferma il suo attacco come sempre);
- **membro del branco che non può attaccare** (regola H): se nessun membro vivo del branco può attaccare
  stanotte (`NightResolver.packMayAttack` falso: oggi solo il cucciolo da solo la prima notte), quel membro
  vivo senza poteri manda `SLEEP` ed è offerto `SLEEP` come agli altri; il cucciolo che può attaccare
  (seconda notte) riceve `MAUL` e `SLEEP` dà 400;
- `SLEEP` con un bersaglio, o insieme ad altre azioni, dà 400;
- `SLEEP` non compare mai nel log (`game_action`) né nel motore: la notte si risolve senza di lui.

**Chiusura della notte.** La notte si chiude quando:
- ogni seduto vivo fuori dal branco ha una conferma (la sua azione o `SLEEP`), e anche ogni membro vivo del
  branco quando il branco non può attaccare (regola H), e
- il branco è d'accordo (oppure non può attaccare, come prima).

Casi:
- con un veggente e cinque contadini: il veggente conferma, i contadini no → la notte resta `NIGHT`;
  l'ultimo contadino che manda `SLEEP` la chiude (`subphase` = `VOTE`);
- il cucciolo da solo la prima notte: `SLEEP` gli è offerto e accettato; la notte resta `NIGHT` finché lui
  non dorme (anche se tutti i contadini hanno già confermato); la seconda notte non può dormire e riceve `MAUL`;
- un contadino morto non conferma: non è tra i vivi, non gli si chiede nulla, e il suo `SLEEP` dà 400;
- `TIMEOUT` con `SLEEP` mancanti: la notte si chiude lo stesso con le conferme arrivate, come prima
  (chi non ha confermato non fa nulla).

**Test.** `MasterFreeFlowTest`: `nightWaitsForTheLastFarmerToSleep`, `seerCannotSleep_andASecondSleepIsConflict`,
`sleepIsOfferedToAFarmerNotToTheSeer`, `timeoutResolvesTheNightEvenWithMissingSleeps`;
`MasterFreeFixesFlowTest`: `deadFarmerCannotSleepAtNight`; `SleepEdgeFlowTest`: `nightWithoutPowersCloses` (il
cucciolo solo: il `SLEEP` è accettato, la notte chiude dopo di lui), `lonePuppyOnNightOneGetsTheSleepOption`,
`puppyOnNightTwoMaulsAndCannotSleep`. `puppyAndPackCannotSleep` non cambia (c'è un lupo vivo: il branco attacca). Gli altri test di notte chiamano `sleepers(game)` all'inizio
della notte (i contadini confermano `SLEEP`, poi il resto della notte come prima).

## 7. Sottofase nello stato — `testato` (`StatusSubphaseFlowTest`)

- `GET /game/status/{publicId}` e la risposta di `POST /game/status/{publicId}` contengono `subphase`:
  `NIGHT`, `VOTE`, `BALLOT_1`, `BALLOT_2` o `EXTRA`.
- Una partita nuova ha `subphase` = `NIGHT`; dopo la notte (POST `/game/actions/{publicId}` che la chiude)
  è `VOTE`.
- Il campo è pubblico: lo vede anche un visitatore anonimo.

**Test.** `GameCommandFlowTest`: `timer_startsAtCreation_restartsInEachSubphase_andStopsInExtra` (creazione: `NIGHT`;
dopo la notte: `VOTE`).

## 8. Log della partita e statistiche — `testato` (`GameLogFlowTest`, `UserStatisticFlowTest`; 4 dubbi risolti nelle regole 57 e 58)

Tre `GET` **pubbliche** (anche senza login, 200). Partita o utente inesistente: 404.

**`GET /game/logs/{publicId}`**: lista di `{round, phase, subphase, type, actor, target, blocked, seenWolf}`,
`actor` e `target` sono username (`target` null = azione senza bersaglio). Ordine del replay: per round, poi
nell'ordine in cui le azioni sono state salvate. `SLEEP` non c'è mai (non è salvato).
- **Tutto visibile** (tutte le righe, `blocked` e `seenWolf` valorizzati come nel DB) per: il master di una
  partita col master; **chiunque a partita finita** (anche l'anonimo).
- **Partita in corso, tutti gli altri** (anonimo, utente loggato che non gioca = visitatore, giocatore, master
  in MASTER_FREE): `blocked` e `seenWolf` sempre `null`, e:
  - righe di giorno (`VOTE`, ballottaggi, `EXTRA`: `REVENGE`, `LAST_CHANCE`): tutte, con l'attore;
  - `PLAGUE` di giorno: visibile ma con `actor` = `null` (non si rivela l'untore), `target` visibile;
  - righe di notte: un giocatore vede **solo le sue** azioni; se è **nel branco** vede anche quelle degli
    altri membri del branco attuale (lupi, berserker, esploratore, cucciolo, dorky entrato). Il giuda, i
    mason, il dorky non entrato, il veggente non vedono le azioni notturne altrui;
  - il visitatore (anonimo o non giocatore) non vede nessuna riga di notte, tranne l'unzione a notte chiusa
    (`PLAGUE` di notte non bloccata: `actor` null, `actors` vuoto, sezione 33). Lo spargitore la vede con sé come attore.

**`GET /game/players/{publicId}`**: ogni posto ha anche `deathSubphase` (`NIGHT`, `VOTE`, `BALLOT_1`,
`BALLOT_2`, `EXTRA`; null se vivo), per collocare le morti nel replay.

**`GET /user/{username}/logs`** (username senza distinzione maiuscole/minuscole; utente cancellato = 404):
lista di `{publicId, startedAt, endedAt, rounds, role, faction, winner, won}`, dalla più recente.
- Solo partite **finite** in cui l'utente aveva un posto: quelle in corso **non compaiono mai** (rivelerebbero
  il ruolo).
- Le partite fatte da master (col master) non compaiono; in MASTER_FREE il master ha un posto, quindi compare.
- `faction` = fazione del ruolo; `won` = `faction == winner`; un `DRAW` non è mai vittoria.

**`GET /user/{username}/statistic`**: `{mastered, roles: [{role, faction, played, wins}]}`.
- `roles`: solo partite finite, una riga per ruolo giocato almeno una volta, in ordine dell'enum `Role`;
  `wins` conta le partite con `won` = true.
- `mastered`: partite **finite** fatte da master **senza** MASTER_FREE (quelle in MASTER_FREE stanno in
  `roles`). Le partite in corso non contano.

## 9. WebSocket `/gameWS/{publicId}` — `testato` (`GameSocketFlowTest`, `GameSocketHandlerTest`; 1 dubbio, risolto)

Implementazione: `websocket/GameSocketHandler`. Messaggi JSON di testo.

**Connessione.** Pubblica: anche senza login (handshake GET, nessun CSRF). Solo stessa origin (un header
`Origin` di un altro sito: handshake rifiutato, 403). Partita inesistente: il server chiude subito con
close status `NOT_ACCEPTABLE` (1003).

**`{"type":"update"}`** (server → tutta la stanza della partita): dopo **ogni** POST riuscito che cambia la
partita, quando la transazione è committata:
- `POST /game/actions/{id}` del master (ogni sottofase) e di ogni giocatore in MASTER_FREE (anche una sola
  conferma, anche `SLEEP`);
- `POST /game/status/{id}` (tutti i comandi: `END_GAME`, `PREVIOUS_*`, `SKIP_DAY`, `TIMER_EXTEND`,
  `TIMER_EXPIRE`, `TIMEOUT`).
Un POST rifiutato (400/403/409) **non** manda nulla. Le altre partite (altre stanze) non ricevono nulla.

**`{"type":"votes","votes":{"alice":"bob","carl":null}}`** (bozza dei voti del master, in diretta):
- accettato solo se: chi manda è il master (loggato) di una partita **senza** MASTER_FREE, partita non
  finita, fase DAY, sottofase `VOTE`, `BALLOT_1` o `BALLOT_2`. Allora il server lo rimanda a **tutta la
  stanza** (master compreso), ricostruito da lui (stessa forma, campi estranei scartati).
- ignorato in silenzio (nessuna risposta, la connessione resta aperta): JSON non valido, `type` diverso,
  `votes` non oggetto, valori non stringa/null, più di 50 voci, mittente anonimo o non master, partita
  MASTER_FREE, notte o `EXTRA`, partita finita.
- **chi si connette dopo** riceve subito l'ultima bozza, ma solo se la partita è ancora nello stesso round e
  sottofase in cui è stata mandata (dopo un cambio di sottofase non riceve niente). Quando la stanza si
  svuota la bozza è persa.

**Voti in MASTER_FREE (regola I).** I giocatori non mandano `votes` dal socket (ignorato, come sopra): votano
con `POST /game/actions`. Dopo ogni conferma di voto accettata in `VOTE`, `BALLOT_1` o `BALLOT_2` la stanza
riceve `{"type":"update"}` e subito dopo `{"type":"votes","votes":{...}}` con **tutti** i voti confermati
finora nella sottofase (votante → bersaglio, username). Chi si connette durante il voto li riceve subito (letti
dal DB: sopravvivono anche alla stanza vuota). Di notte, in `EXTRA` o a partita finita: solo `update`.
Quando il voto si apre (fine della notte, passaggio a un ballottaggio) la stanza riceve `update` e `votes` con
`{}`: serve al frontend per azzerare i voti mostrati del passo precedente.

**Test**: pochi test con un client WebSocket vero (`@SpringBootTest(webEnvironment = RANDOM_PORT)` +
`StandardWebSocketClient`, con il cookie di sessione nell'handshake per il master), solo per verificare
`update` dopo un POST, `votes` del master rimandato e la bozza a chi si connette dopo. Il resto, se
possibile, chiamando direttamente i metodi di `GameSocketHandler` con sessioni finte.

## 10. Riavvolgere oltre un giorno saltato (regola 38) — `testato` (`RewindSkipDayFlowTest`)

Bug segnalato dall'utente: notte 1 → `SKIP_DAY` → notte 2, poi `PREVIOUS_PHASE` tornava alla notte 1 invece
che al giorno 1. Ora i bersagli di `PREVIOUS_PHASE` e `PREVIOUS_SUBPHASE` sono i punti con qualcosa
registrato **più l'inizio di ogni fase già passata** (notte e voto di ogni round precedente, e la notte del
round attuale se siamo di giorno). `EXTRA` resta escluso.

- Notte 1 giocata, `SKIP_DAY`, notte 2 senza azioni: `PREVIOUS_PHASE` → round 1, `VOTE` (phase `DAY`), le
  azioni della notte 1 restano; `PREVIOUS_SUBPHASE` → round 1, `VOTE`.
- Stesso caso ma la notte 2 ha già azioni salvate (master: la notte 2 non è ancora chiusa, quindi in pratica
  con il master non succede; in MASTER_FREE le conferme sono in `pending_action`, non nel log): il bersaglio
  resta round 1 `VOTE`; con righe nel log della notte 2 sarebbe l'inizio della notte 2.
- Notte 2 senza azioni dopo un giorno 1 **giocato** (voto, eventuale ballottaggio, rogo): `PREVIOUS_PHASE` →
  round 1 `VOTE` (cancella voti e rogo del giorno 1, il condannato torna vivo); `PREVIOUS_SUBPHASE` → l'ultima
  sottofase del giorno 1 con righe (es. `BALLOT_1`), mai `EXTRA`.
- Round 1 `NIGHT` all'inizio (niente registrato): entrambi 400 "Nothing to undo" (invariato).
- Round 1 `VOTE` senza voti: entrambi → round 1 `NIGHT` (la notte 1 viene cancellata e rigiocata).
- Il timer riparte come in ogni rewind; una partita finita si riapre come prima.

## 11. `/game/list` come lista, `keepLogged` facoltativo, OpenAPI — `testato` (`ListLoginOpenApiFlowTest`)

**`GET /game/list`** (login richiesto, anonimo 401): array delle partite dell'utente, **da master o da
giocatore** (seduto), in corso e finite, dalla più recente (`startedAt` decrescente), **al massimo 50**.
Ogni elemento `{publicId, startedAt, endedAt, winner, master}` con `master` = l'utente ne è il master (in
MASTER_FREE il creatore ha `master: true` anche se è seduto). Nessuna partita: **200 con `[]`** (prima era 404).
Le partite di altri utenti non compaiono.

**`POST /login`**: `keepLogged` si può omettere (= false, nessun cookie `remember-me`). Con credenziali giuste
→ 204 e solo la sessione; credenziali sbagliate → 401 (non 400). `keepLogged: null` vale come omesso.

**OpenAPI** (`GET /v3/api-docs`, pubblico, 200, JSON): basta un test che lo legga e controlli
- `paths./game/list.get.responses.200` è un array di `GameSummaryResponse`;
- `/signup` e `/game/create` dichiarano 201, `/login` 204, `/logout` è presente;
- ogni operazione ha una risposta `default` con `$ref` a `ProblemDetail`;
- `components.schemas.GamePlayerResponse.required` contiene tutti i campi e `role` ammette `null`.

## 12. Fase e giocatori nelle liste delle partite — `da testare`
- `GET /game/list`: ogni elemento ha anche `players` (numero di posti al tavolo; in MASTER_FREE il master è
  contato, con il master no), `round`, `phase`, `subphase` della partita. Partita appena creata: `round` 1,
  `phase` `NIGHT`, `subphase` `NIGHT`. Partita finita: i valori in cui è finita (non cambiano dopo la fine).
- `GET /game/live`: ogni elemento ha anche `subphase`, coerente con `GET /game/status/{id}`.
- OpenAPI: `GameSummaryResponse.required` contiene `players`, `round`, `phase`, `subphase`;
  `LiveGameResponse.required` contiene `subphase`.


## 13. Descrizioni in tutte le lingue — `da testare` (base in `RoleDescriptionLocaleTest`)
- `GET /api/rules/roles` e `GET /game/settings`: `description` è un oggetto con le chiavi `en` e `it`, per ogni ruolo
  e impostazione; `en` è il testo dell'enum, `it` quello di `messages_it.properties`. Nessuna dipendenza da
  `Accept-Language` (stessa risposta con qualsiasi header).

## 14. Minimo di carte per ruolo (massone) — `da testare` (base in `GameServiceTest`)
- `GET /api/rules/roles`: ogni ruolo ha `minNumber`; `MASON` 2, tutti gli altri 1.
- `POST /game/create` (e il salvataggio di un mazzo): `"MASON": 1` → 400 `"At least 2 MASON when present, got 1"`;
  `"MASON": 2` va bene; 0 massoni va bene.
- Con `LARGER_ROLE_NUMBER` e 2 massoni nel mazzo, la mano distribuita ha 0 o 2 massoni, mai 1 (ripetere la creazione
  più volte e contare i `MASON` tra i giocatori).

## 15. Colore del giocatore — `da testare` (base in `PlayerColorFlowTest`)
- `PUT /user/me/color` `{"color":"#E11D48"}` → 204; salvato minuscolo (`#e11d48`). `{"color":null}` → 204, torna `null`.
  Formato diverso da `#rrggbb` (`"red"`, `"#fff"`, `"#12345g"`) → 400. Senza login → 401. Non chiede la password.
- `color` (nullable) compare in: `GET /user/me`, `GET /user/{username}`, `GET /game/players/{id}` (per ogni posto),
  `GET /user/me/friend`, `GET /user/search/{text}`.
- Anche `GET /api/session` (`user.color`), e `masterColor` (colore del master) in `GET /game/list` e `GET /game/live`.
- `GET /user/{username}/logs`: ogni partita ha `players` = numero di posti al tavolo (dopo `rounds`).

## 16. Ricerca da 1 carattere — `da testare` (base in `UserFlowTest`)
- `GET /user/search/a` → 200; `GET /user/search/%20` → 400 `"Search text must not be blank"`; al massimo 20 risultati.

## 17. Pareggio all'ultimo ballottaggio: `TIE_WOLVES_WIN` — `da testare` (base in `TieWolvesWinFlowTest`)
- `GET /game/settings` contiene `TIE_WOLVES_WIN` (description en/it).
- Con il setting: pareggio in `BALLOT_2` → partita finita, `winner` `WOLVES`, `endedAt` valorizzato, nessun morto in quel passo,
  i voti salvati nel log. Senza: uno dei pari va al rogo (come prima). Pareggi in `VOTE`/`BALLOT_1`: invariati. Anche MASTER_FREE.

## 18. `currentGame` nella sessione — `da testare` (base in `GameFlowTest`)
- `GET /api/session`: `currentGame` = publicId della partita non finita in cui l'utente è master o seduto, altrimenti `null`.
  Master: `gamemaster` e `currentGame` uguali; giocatore: `gamemaster` null, `currentGame` valorizzato; a partita finita: null.

## 19. `EXTRA` saltata se vuota (con il master) — `da testare` (base in `SkipExtraFlowTest`)
- Rogo di un giocatore che non è Sam, nessun unto vivo: la risposta del voto e `GET /game/status` sono già al round
  successivo, `NIGHT`/`NIGHT`; `eliminated` e `deaths` del rogo nella risposta.
- Votato Sam (morto): `DAY`/`EXTRA`, `REVENGE` offerta; `{"actions":[]}` → notte. Unto vivo: `EXTRA` con `PLAGUE`.
- Vittoria al rogo: partita finita come prima. MASTER_FREE invariato.

## 20. Veggente sul criceto, cavaliere su se stesso — `da testare` (base in `NightResolverTest`, `NightBlockKnightTest`)
- Veggente `INVESTIGATE` sul criceto: il criceto muore quella notte e il veggente riceve l'insight `wolf: false`
  (`GET /game/insights`), nel log `seenWolf: false`.
- Cavaliere: tra i `targets` di `PROTECT` c'è anche lui. Se la notte prima ha protetto se stesso, la notte dopo non
  può (non è tra i `targets`, inviarlo = 400). Protetto se stesso, il morso dei lupi su di lui non lo uccide.
- Descrizioni di SEER e KNIGHT aggiornate (en, it).

## 21. Testo breve e testo completo dei ruoli — `da testare` (base in `RoleDescriptionLocaleTest`)
- `GET /api/rules/roles`: ogni ruolo ha `shortDescription` `{en, it}` (testo della carta, ≤ 130 caratteri) e
  `description` `{en, it}` (regole complete del ruolo), entrambi sempre con tutte le lingue.
- Per ogni ruolo `description` è diverso da `shortDescription` in entrambe le lingue.

## 22. Pagine del frontend servite dal jar (`PageController`) — `da testare`
- `GET /login`, `/signup`, `/rules`, `/village/abc`, `/village/new`, `/habitant/me`, `/habitant/nick` → 200, forward a `/index.html`
  (MockMvc: `forwardedUrl("/index.html")`), anche senza login.
- `POST /login` e `POST /signup` invariati (non intercettati dal forward). `GET /api/village/{id}` e le altre API invariate.
- Rotta sconosciuta (`GET /nope`) → 404 `ProblemDetail`.
- Ogni risposta ha `X-Frame-Options: SAMEORIGIN` (non `DENY`): `GET /backgrounds/x.html` (o qualunque URL) → header `SAMEORIGIN`.

## 23. Email generata dallo username — `testato` (`UserFlowTest`, `AuthFlowTest`, `AuthServiceTest`, `UserServiceTest`, `PlayerRepositoryTest`)
- `POST /signup` `{"username","password"}` (senza email) → 201; l'account ha email `<username>@lupus.com` in minuscolo
  (`Wolf-User` → `wolf-user@lupus.com`); `GET /user/me` la restituisce.
- Un campo `email` nel body di `/signup` viene ignorato: 201, l'email è comunque `<username>@lupus.com`.
- `PUT /user/me` con un nuovo `username` (e `currentPassword`) → 200; l'email diventa `<nuovo>@lupus.com`.
- Dopo il cambio, il vecchio username è libero: `POST /signup` con il vecchio nome → 201.
- Login per email: `wolf-user@lupus.com` funziona (anche in maiuscolo); la vecchia email di un account rinominato non funziona più.
- Account esistenti: tengono la loro email finché non cambiano username (nessuna migrazione).
- Cambiare solo la password non cambia l'email.
- `GET /user/{username}` (profilo altrui) resta senza `email`; `PUT /user/me` con `email` nel body: il campo viene ignorato.

## 24. Bozza dell'attacco del branco in diretta (MASTER_FREE) — `da testare` (base in `GameSocketHandlerTest`, `GameSocketFlowTest`)
- Solo in MASTER_FREE, di notte (`NIGHT`), partita non finita: il branco vivo (`packTonight`) condivide la bozza. Fuori da questo, il messaggio è ignorato.
- Client → server: `{"type":"pack","draft":{"attack":"MAUL","actor":"Japo","targets":["Nick"]}}`. `attack` è `null` o assente, oppure `MAUL`, `EXPLORE`, `RAGE`; `actor` è `null` o assente, oppure una stringa; `targets` è un array di al più 2 stringhe (`[]` = nessun bersaglio per ora).
- Server → altri membri vivi del branco: `{"type":"pack","round":1,"sender":"aiorT","draft":{"attack":"MAUL","actor":"Japo","targets":["Nick"]}}`.
  Il `sender` e il `round` li mette il server (il mittente non può falsificarli). Il `draft` è ricomposto dal server con i tre campi sempre presenti: i `null` restano `null` (es. `{"attack":"EXPLORE","actor":null,"targets":[]}`).
- Una bozza parziale (solo l'attacco, o nessun actor e nessun bersaglio) è accettata e inoltrata così com'è.
- Mai al mittente, mai agli anonimi, mai ai non membri, mai ai morti (non sono nel branco).
- Ignorati senza risposta né chiusura (la connessione resta aperta, nessuno riceve nulla): mittente anonimo o non membro;
  `draft` non oggetto (anche un array o una stringa); `attack` diverso da `MAUL`/`EXPLORE`/`RAGE`/`null`; `actor` non stringa e non `null`;
  `targets` assente, non array, con più di 2 elementi o con elementi non stringa (anche `null`); JSON rotto; `type` diverso da `pack`.
- Un membro vivo che si connette durante la notte riceve la bozza degli altri membri (stesso round, ancora nel branco); non riceve la propria.
  Un non membro o un anonimo non riceve nulla.
- La bozza non è una conferma: la POST resta l'unica conferma (nessun cambiamento in `pending` o nella notte).
- Nuova bozza dello stesso membro: sostituisce la precedente (per il client che entra dopo).
- Attacco di default: se il lupo che attacca ha più attacchi e non ne ha scelto uno, vale quello normale (`MAUL`): tocca la vittima e conferma. Il default non è un suggerimento: il gettone di un compagno compare su un attacco solo se lo ha scelto lui. Cambiare attacco e tornare a quello in vigore conserva le vittime; scegliere un altro attacco le azzera.
- Un compagno può cambiare l'attacco suggerito quante volte vuole finché il capobranco non conferma, anche tornando all'attacco del capobranco (il suo gettone si sposta sul bordo di quel pulsante; il pulsante evidenziato resta quello del capobranco).
- Stanza vuota (tutti disconnessi): le bozze del branco spariscono; chi entra dopo non riceve nulla.
- Test di integrazione (`GameSocketFlowTest`): partita MASTER_FREE con 2 WOLF, 1 SEER, 5 FARMER; `wolf1` manda la bozza
  `{"attack":"MAUL","actor":"wolf2","targets":[...]}` → `wolf2` riceve il messaggio esatto (round 1, sender `wolf1`), `wolf1`, il veggente e l'anonimo non
  ricevono nulla; poi il veggente manda la bozza → `wolf2` non riceve nulla.
- Test unitari (`GameSocketHandlerTest`): bozza parziale con `null` accettata e inoltrata con i `null`; attacco non valido, tre `targets`, `draft` come array: ignorati.

## 25. Attacco collettivo del branco — `da testare` (base in `MasterFreeFlowTest`, `MasterFreeEdgeFlowTest`, `TableTest`, `GameLogFlowTest`, `GameSocketHandlerTest`)
Regole in `rules.md` (regola 43, MASTER_FREE B). Il mazzo pubblico decide: senza `ILLUSIONIST` e senza `KAMIKAZE` con conteggio > 0 l'attacco è **collettivo**. Ma è di tutto il branco solo se, oltre al mazzo, più di un seat vivo può attaccare e nessuno ha `EXPLORE` o `RAGE` (sezione 27 per il resto).
- `ActionOptionResponse.collective` (`GET /game/actions`, partita con master e MASTER_FREE): `true` sull'opzione `MAUL` quando il mazzo è collettivo **e** l'attacco è del branco intero; `false` su tutto il resto. Vale anche se il kamikaze è morto o non distribuito, perché conta il mazzo.
- MASTER_FREE, attacco del branco intero (mazzo collettivo, due lupi normali vivi): due lupi con `actor` diverso e la stessa vittima → la notte si risolve (VOTE). Il server sostituisce l'`actor` con il primo lupo vivo per posto che può attaccare; la riga salvata è quella. Un lupo solo con la stessa vittima non basta: l'altro deve confermare.
- `ActionsResponse.pack`: per un membro vivo del branco, di notte in MASTER_FREE e finché il branco può attaccare, i lupi vivi per posto (anche il cucciolo e il dorky entrato). Per tutti gli altri (veggente, passante, morto, anonimo), giorno, notte senza attacco possibile e partite con master: `[]`.
- `LogEntryResponse.actors`: una riga `MAUL` in attacco collettivo → il branco vivo all'inizio di quella notte (`Table.packAt`), per posto. Ogni altra riga → l'attore singolo. Se l'attore è nascosto (per esempio la peste di giorno) → `[]`.
  Visibilità delle righe invariata: un passante non vede nessuna riga di notte (`visibleLog`).
  Limite noto: con l'attaccante che decide (sezione 27) la riga `MAUL` del mazzo collettivo mostra ancora tutto il branco, perché il log non ricalcola la regola per la notte passata.
- `Table.packAt(round)`: alla notte di `round` sono nel branco i lupi, il berserker, l'esploratore e il cucciolo vivi; il dorky se ha indicato un seat del branco (lupo, berserker, esploratore, cucciolo) in un round **precedente**, o se nessuno di questi era vivo a inizio di quella notte. Un lupo morto di notte o di giorno nel suo round di morte è nel branco per la notte di quel round, e fuori dopo.
- WebSocket: la bozza parziale di un lupo (`{"attack":"MAUL","actor":null,"targets":[]}`) è inoltrata; `attack` fuori dai tre valori, tre `targets`, o `draft` come array: ignorati (sezione 24).
- Le partite già salvate: le loro righe si leggono con la stessa regola (`packAt` usa solo le morti e lo storico già scritti).

## 26. Peste di notte: solo lo spargitore, anche su se stesso — `da testare` (base in `MasterFreeFlowTest`)
- Di notte la `PLAGUE` è l'unzione dello spargitore (il suo solo potere notturno). Nessun altro la vede: il veggente ha solo `INVESTIGATE`, il lupo solo `MAUL`.
- `GET /game/actions` dello spargitore: `PLAGUE` con `actors` = solo lui, e `targets` che include lui stesso (può ungere se stesso).
- Lo spargitore che si unge da solo (`PLAGUE` con actor e target = sé) è accettato; la notte attende gli altri.
- Di giorno e in EXTRA la segnalazione resta a tutti i vivi (`actors` = tutti i vivi, non se stessi come bersaglio): invariato.

## 27. Il lupo che attacca decide da solo — `da testare` (base in `MasterFreeFlowTest`, `MasterFreeEdgeFlowTest`)
Regole in `rules.md` (MASTER_FREE B, regola 43). Il branco sceglie insieme in diretta **chi** attacca (bozze, sezione 24); poi solo quel lupo conferma attaccante e bersaglio. Gli altri lupi non confermano mai (un loro POST con `actor` diverso da sé è 400). `attackerDecides` è falso solo per l'attacco del branco intero (sezione 25).
- Mazzo con kamikaze (o illusionista), due lupi vivi: il lupo che attacca manda `MAUL` con `actor` = sé. La notte si risolve quando anche gli altri non di branco hanno confermato (veggente, farmers con `SLEEP`). Il secondo lupo non deve confermare.
- Un lupo che indica un altro lupo come `actor`: 400 ("Only the wolf that attacks can confirm the attack").
- Un secondo lupo mentre il primo ha un attacco in corso (anche con `actor` = sé): 409 ("Another wolf already confirmed the attack"). Il primo lupo sostituisce il proprio attacco finché la notte è aperta (come prima).
- Esploratore vivo, mazzo collettivo, con un altro lupo: l'esploratore da solo fa `EXPLORE` (la notte si risolve), e da solo fa `MAUL` con la riga salvata che ha `actor` = esploratore; il lupo, se conferma con `actor` = esploratore, è 400.
- Mazzo collettivo, due lupi normali: il branco intero, quindi vale la sezione 25 (entrambi servono).
- Lupo più cucciolo che non può attaccare: il lupo da solo basta, la notte si risolve; il POST del cucciolo (con `actor` = lupo o = sé) è 400.
- Timer: con l'attaccante confermato la notte si chiude con la sua vittima; senza, il timer chiude la notte senza attacco (nessuna morte per il branco).
- `pending` mostra le conferme a tutto il branco vivo (come prima): la riga dell'attaccante è visibile agli altri lupi.
- Limite noto (comment nel codice): il server non verifica che il branco sia d'accordo su chi attacca; la scelta resta una bozza. Vedi `shortcut:` in `MasterFreeService.confirmPack`.

## 28. Scritture concorrenti sulla stessa partita (lock) — `da testare` (base in `MasterFreeConcurrencyFlowTest`)
Le scritture su una partita in corso (`POST /game/actions/{id}`, `POST /game/status/{id}`) prendono il lock pessimistico sulla riga della partita (`GameRepository.findByPublicIdForUpdate`): due richieste sulla stessa partita si eseguono una dopo l'altra. Le letture (GET) non prendono il lock. Test senza `@Transactional`: ogni richiesta committa da sola.
- Partita MASTER_FREE con sei posti (lupo, veggente, quattro contadini; il master è uno dei sei). Le sei conferme della notte (veggente `INVESTIGATE`, lupo `MAUL` su un contadino, contadini `SLEEP`) inviate nello stesso istante: tutte `200`, e poi `GET /game/actions` dà `subphase` = `VOTE`.
- Subito dopo, i sei voti del giorno inviati nello stesso istante (il morto vota): tutti `200`, tre voti al lupo e tre al veggente, quindi pareggio: `subphase` = `BALLOT_1`.
- Senza il lock la prima prova fallisce: la partita resta in `NIGHT` (`expected "VOTE" but was "NIGHT"`).
- `GameCommandService.command` (timer, TIMEOUT, rewind, skip, fine) e `GamePlayService.play` usano il lock; `GET /game/actions`, `GET /game/log` e gli insight no.

## 29. Vittoria dei lupi: conta chiunque sia fuori dal branco — `da testare` (base in `VictoryCheckerTest`, `VictoryRulesTest`)

- Regola 14 (nuova): per la vittoria dei lupi, ogni vivo fuori dal branco conta tra gli "altri", anche giuda, illusionista e dorky non ancora entrato nel branco. Nessuna eccezione. Le fazioni e i vincitori non cambiano.
- Casi (vivi → esito):
  - WOLF + ILLUSIONIST + FARMER → continua (1 contro 2).
  - WOLF + GIUDA + FARMER → continua (1 contro 2).
  - WOLF + DORKY fuori dal branco + FARMER → continua (1 contro 2).
  - WOLF + DORKY entrato nel branco + FARMER → WOLVES (2 contro 1).
  - WOLF + un solo tra ILLUSIONIST / GIUDA / DORKY fuori dal branco → WOLVES (1 contro 1, nessuno degli altri può uccidere un lupo).
  - WOLF, WOLF + GIUDA + FARMER → WOLVES (2 contro 2, nessun uccisore).
  - WOLF + ILLUSIONIST + SHERIFF → continua (lo sceriffo può uccidere un lupo).
  - Nessun lupo vivo, con GIUDA o ILLUSIONIST vivi → FARMERS (invariato; il criceto vivo → HAMSTER).
- Le fazioni (`WinFaction` di giuda, illusionista, dorky) non cambiano: restano dalla parte dei lupi, e se il branco vince vincono anche loro.

## 30. Rogo nel pannello Azioni (solo frontend) — `da testare` (base in `actionRows.test.ts`)

Il pannello Azioni mostra anche chi muore al rogo e chi si salva dal rogo. Il rogo non è una riga del log: le righe "muore al rogo" vengono dai giocatori morti nella sottofase `EXTRA`.
- Un giocatore morto in `EXTRA` (con `deathRound` valorizzato) → riga `STAKE` ("muore al rogo"), nel giorno della sua morte, senza bersaglio.
- Eccezione: chi è bersaglio di un `PLAGUE` o `REVENGE` in `EXTRA` dello stesso turno non ha la riga `STAKE` (è morto di quello).
- Sam: la riga `STAKE` di sam viene prima della sua riga `REVENGE`; la vittima della vendetta (morta in `EXTRA`) non ha la riga `STAKE`.
- Ordine dentro al giorno: prima i log normali (sottofase diversa da `EXTRA`), poi le righe `STAKE`, poi i log `EXTRA`. Una riga `PLAGUE` di votazione resta prima della riga `STAKE` dello stesso giorno.
- `LAST_CHANCE` (il carpentiere salvato): riga "si salva dal rogo", senza bersaglio (il log ripete il carpentiere come bersaglio, non viene mostrato); non ha la riga `STAKE`.
- Nel pannello la riga `STAKE` ha un'icona di fuoco nel badge a destra; non mostra "nessuno".

## 31. Azioni del master in diretta — `da testare` (base in `GameSocketFlowTest`)

Con un master (non MASTER_FREE), mentre compila il form di notte o degli extra, il master manda le sue righe sul socket (`{"type":"actions","actions":[{"actor","type","target"}]}`). Ogni sessione riceve `{"type":"actions","round","subphase","logs"}` con le righe che può leggere nel log, filtrate con la stessa logica di `GET /game/logs` (`GameViewService.draftLog`).
- Chi vede cosa: l'attore della riga vede la propria azione; il branco vede le azioni del branco (un `MAUL` collettivo elenca tutto il branco vivo in `actors`); un morto del branco vede come nel log; il master vede tutto; un contadino o uno spettatore vede `logs` vuoto; EXTRA `REVENGE` è pubblica a tutti.
- Ignorato (nessun messaggio a nessuno): mittente non master, anonimo, partita in MASTER_FREE, sottofasi di voto (VOTE, BALLOT_1, BALLOT_2), partita finita, messaggio malformato (un'azione senza `actor` o `type`, `type` sconosciuto, `actions` non array), più di 50 righe.
- Un username sconosciuto (attore o bersaglio) fa cadere solo quella riga; le altre restano.
- Una bozza con `actions: []` manda a tutti `logs` vuoto: le frecce spariscono.
- Un client che si connette dopo riceve la bozza solo se è dello stesso round e della stessa sottofase e la partita non è finita; altrimenti non riceve nulla.
- Il round e la sottofase vengono dalla partita, non dal messaggio: le righe restano notturne se la notte si è chiusa nel frattempo.
- Il messaggio del master non salva nulla: `GET /game/logs` non cambia.

## 32. L'unzione di notte non è una segnalazione — `da testare` (base in `MasterFreeFlowTest`)

In MASTER_FREE, `GET /game/actions/{id}` di notte ha sempre `plagueReports: []`, per ogni giocatore, anche dopo che l'untore ha confermato la sua `PLAGUE`.
- L'untore vede la propria conferma in `pending`; gli altri no.
- Di giorno e in `EXTRA` nulla cambia: `plagueReports` conta le segnalazioni dei vivi, e parte da zero anche per chi è stato unto nella notte.

## 33. L'unto è pubblico — `da testare` (base in `GameLogFlowTest`)

A partita in corso, l'unzione di notte (la `PLAGUE` di notte, non bloccata) è pubblica a notte chiusa, ma non rivela chi unge.
- Notte chiusa: anonimo e giocatori vedono una sola riga NIGHT `PLAGUE` con `actor` null, `actors` vuoto, `target` = l'unto, `blocked` null. Lo spargitore la vede con `actor` = se stesso. Nessun'altra riga di notte appare (la `MAUL` resta nascosta).
- Unzione bloccata (illusionista sullo spargitore): non è pubblica. Anonimo e giocatori non vedono nessuna riga di notte; il master la vede con `blocked` true. Nessun unto in `GET /game/players`.
- La bozza del master (notte ancora aperta, `actions` in WebSocket o bozza): non rivela l'unzione. Un contadino riceve `logs` vuoto; lo spargitore vede la sua con `actor` = se stesso; il master vede tutto.
- `GET /game/players`: `anointed` è `true` solo per i posti vivi unti oggi; anonimo e giocatori lo vedono allo stesso modo.
- Catena: se la peste di giorno uccide l'unto, sono unti i vivi più vicini ai due lati del posto morto (i morti si saltano); il morto ha `anointed` false.
- Tramonto: l'unzione finisce a fine giorno. Il giorno dopo `anointed` è di nuovo calcolato da zero (solo le unzioni della notte nuova).
- Segnalazioni (MASTER_FREE): la segnalazione di un giocatore morto non conta né per la soglia né in `plagueReports`; se muore, sparisce dalla lista l'unto che aveva segnalato (`MasterFreeFlowTest`, `plague_reportsOfADeadReporterDoNotCount`).
- Partita finita: `anointed` è `false` per tutti, e le righe di notte restano visibili a tutti come sempre (sezione 8).

## 34. Undici ruoli nuovi (sorvegliante ... scommettitore) — `da testare` (base in `NewRolesNightTest`, `NewRolesFlowTest`)

Regole in `rules.md` §12, 60-73; contratto in `new-roles-api.md`. Il Ladro non è incluso. Le partite di test hanno
mazzi bilanciati (almeno 2 buoni ogni 7 posti, 3 ogni 8-9; un solo cattivo fino a 8 posti).

**Notte e azioni**
- Ogni ruolo manda la sua azione dalla prima notte: `WATCH`, `TRACK`, `VISIT` (facoltativa: `target: null` = resta a casa),
  `MAUL` (lupo artificiere, come il lupo), `SWAP` (2 bersagli diversi, anche se stesso), `INVITE`, `DISGUISE`, `SCAVENGE`,
  `CHARM` (1 bersaglio; 2 da 8 giocatori), `BET` (finché non ha una scommessa valida). Il boia non manda nulla.
- Ogni azione con bersaglio è una visita alla casa reale, anche bloccata o vuota; `INVITE` non lo è (va l'invitato).
- Un ruolo che manda il numero sbagliato di bersagli (MASTER_FREE): `400`, nessuna conferma salvata. Il secondo invio
  della stessa notte: `409`.
- `count` in `GET /game/actions`: `SWAP` 2, `RAGE` 2, `CHARM` 1 o 2 (2 da 8 giocatori), gli altri 1. Lo `SLEEP` 1.

**Traghettatore** (`SWAP` ai bersagli A e B)
- Input: traghettatore su A e B, lupo su A. Output: il lupo arriva su B; B muore se è lui il bersaglio dell'attacco.
- Il log del master: `target` = A, `landedOn` = B. Il lupo vede `target` = A e `landedOn` null (non è avvisato).
- Lo scambio non vale per `BLOCK`, `SWAP`, `POINT`, `LOOK`, `WATCH`, `TRACK`.
- Scambio su se stesso (oste o cortigiana finiti su se stessi): nessun effetto.
- Branco che finisce su un proprio membro: quel membro muore.

**Casa vuota e oste**
- Invitato dall'oste: la sua azione non ha effetto, esito `INVITED` (la vede solo lui); non è una visita. `BLOCK` e
  `SWAP` avvengono prima dell'invito e valgono. `WATCH`, `TRACK`, `BET`, `POINT`, `LOOK`, `SCAVENGE`: `INVITED` per
  l'invitato, nessuna risposta.
- Cortigiana fuori casa (non bloccata): l'azione su di lei fallisce con `NOBODY_HOME`; se un attacco del branco uccide
  il padrone di casa, muore anche lei, a meno che il padrone sia protetto o immune (si salvano entrambi).
- Se attaccano la cortigiana fuori casa, lei non muore. Se la cortigiana va da un membro del branco, muore.
- Se la cortigiana è bloccata resta a casa e lì può morire.
- Un attacco del branco che uccide l'oste uccide anche l'invitato.

**Sorvegliante e pedinatore**
- Sorvegliante su X: il giorno dopo riceve i nomi di chi è andato a casa di X quella notte (lui escluso), anche bloccati.
  Mai i ruoli. Se è invitato o bloccato: nessun nome.
- Pedinatore su X: riceve dove è andato X (0, 1 o 2 case, distinte). Un lupo che non attacca non risulta da nessuna parte.
- Nel log `seen` vale solo sulle righe `WATCH` e `TRACK`: `[]` = nessuno, `null` = riga bloccata, invitata, o non visibile.
  `seen` non è mai valorizzato sulla bozza di una notte non chiusa.

**Falsario**
- Veggente su un truccato: risposta invertita. Il medium di un truccato: risposta vera. Il criceto sondato muore lo stesso.

**Avvoltoio**
- Un punto (`SCORED`) se il bersaglio muore quella notte per qualunque causa e l'avvoltoio è vivo e non bloccato o invitato.
- `pointsNeeded` = 2 fino a 8 posti, 3 da 9; visibile all'avvoltoio, al master e a fine partita, `null` per gli altri.

**Boia**
- Il bersaglio è un buono scelto dall'hash dell'id partita (uno dei buoni); `HUNTED` (round 1) c'è dall'inizio
  della partita, anche durante la prima notte aperta, e solo al boia (o al master, o a fine partita). Un rewind non lo
  toglie. Vince se il bersaglio muore al rogo mentre il boia è vivo.

**Pifferaio**
- `CHARMED` su ogni incantato, `owner` il pifferaio. L'incantato vede il suo segno con `owner` null, mai chi l'ha incantato.
- Vince quando è vivo e tutti gli altri vivi sono incantati; controllato dopo ogni morte e ogni notte.

**Scommettitore**
- Vale la prima scommessa non bloccata e non invitata; `BET` visibile solo a lui (e al master, o a fine partita).
- Il puntato non vede il `BET` (solo lo scommettitore); vede il `CHARMED` solo se è incantato.

**Segni: `GET /game/marks/{publicId}`** (pubblico; 404 per partita inesistente)
- Tutto per il master (partita con master) e a fine partita. Altrimenti: i propri segni (`owner` = te), i `CHARMED` su di
  te (`owner` null) e gli `INVITED` su di te (`owner` = oste). Anonimo o spettatore: `marks: []`.
- Ordine: per `round`, poi ordine del log; `HUNTED` per primo.
- Rewind (`PREVIOUS_PHASE`) di una notte: i suoi segni spariscono (sono calcolati dal log), tranne `HUNTED` che resta (c'è dall'inizio).

**Log: `landedOn`, `outcome`, `seen`** (`GET /game/logs/{publicId}`)
- `landedOn`: solo master e fine partita.
- `outcome`: a chi vede l'azione (l'attore; il master e fine partita vedono tutto).
- Una peste di notte caduta altrove: per tutti gli altri `target` è il bersaglio reale, anche per lo spargitore.
- Giorno: `landedOn`, `outcome`, `seen` sempre `null`.
- Un'unzione non bloccata e senza `outcome` è pubblica, anche se caduta altrove.

**Alcuni casi limite**
- Oste con un solo altro vivo, invitato ieri: nessuna azione per l'oste (la notte si può chiudere con `SLEEP` in MASTER_FREE).
- Cortigiana che sceglie `null`: resta a casa, nessuna visita. Non è un errore.
- Due `SWAP` con lo stesso bersaglio: 400.

## 35. Voti verso un unto che muore (MASTER_FREE) — `da testare` (base in `MasterFreeEdgeFlowTest`)

Quando le segnalazioni uccidono l'unto durante `VOTE`, `BALLOT_1` o `BALLOT_2` e la sottofase non cambia:
- i voti già dati **verso** il morto in quella sottofase si cancellano: chi li aveva dati può votare di nuovo (200, non
  409), e la sottofase aspetta il suo nuovo voto. Un nuovo voto verso il morto: 400;
- gli altri voti restano: chi li ha dati e vota di nuovo riceve 409;
- in `VOTE` vale anche per i fantasmi (anche loro rivotano), e il voto **dato** dal morto resta valido. Il morto che non
  aveva ancora votato deve votare. Se il morto aveva votato un altro, il suo voto conta;
- nei ballottaggi il voto dato dal morto non conta;
- se al ballottaggio il morto era l'ultimo votante mancante, i voti si contano nella stessa richiesta: `deaths` ha prima
  il morto di peste, poi l'eventuale morto al rogo; con un pareggio si passa a `BALLOT_2` (o vale la regola del secondo);
- `TIMEOUT` dopo la morte: 200, chi aveva votato il morto riceve un voto a caso valido come chi non ha votato;
- il messaggio WebSocket `votes` dopo la morte non contiene più i voti verso il morto;
- se la morte fa vincere qualcuno, o lascia un solo candidato, vale quanto già scritto (fine partita, rogo).

## 36. Conteggio delle conferme (MASTER_FREE) — `da testare`

`GET /game/actions` in MASTER_FREE dà `confirmed` su `confirmTotal`:
- di notte il totale sono i giocatori vivi; ogni SLEEP o azione propria conta +1;
- un solo lupo decide l'attacco: dal branco il conteggio non sale finché lui non conferma; poi tutti i membri vivi del branco contano insieme;
- attacco di tutto il branco: ogni membro conta quando manda la sua riga, quindi il conteggio può arrivare al totale mentre le vittime sono diverse e la notte resta aperta;
- in `VOTE`/ballottaggi il totale sono i votanti di quel passo (fantasmi compresi in VOTE), +1 per ogni voto; un rapporto di peste non conta;
- dopo una morte per peste i voti cancellati escono dal conteggio;
- in `EXTRA`, con un master e a fine partita: `0`/`0`;
- gli stessi numeri per ogni giocatore seduto; dopo la risoluzione del passo il conteggio riparte da 0.

## 37. L'esplorazione ignora l'illusionista — `da testare` (base in `NightResolverTest`, `InsightsFlowTest`)

- BLOCK su un esploratore + suo `EXPLORE` su un contadino: il contadino muore; la riga `EXPLORE` ha `blocked = false`; l'esploratore non è in `toldBlocked`.
- Lo stesso esploratore non compare in `GET /game/insights` nel campo `blocked` (né per lui né per il master); l'esplorazione è consumata (non si può ripetere).
- BLOCK su un esploratore + suo `MAUL`: nessuna morte, la riga `MAUL` ha `blocked = true`, l'esploratore è in `toldBlocked` e in `blocked` degli insights.
- Criceto mannaro ed hobbit restano immuni all'esplorazione come prima; `NOBODY_HOME` e `INVITED` hanno lo stesso effetto di prima anche sull'`EXPLORE`.
- La visita dell'illusionista all'esploratore conta ancora (la sua azione di blocco non cambia).
- Righe vecchie con un `EXPLORE` `blocked = true` restano bloccate e consumate: il blocco compare in `blocked` degli insights.
- La furia bloccata (`RAGE`) non cambia: il berserker bloccato sopravvive e la furia è sprecata.
