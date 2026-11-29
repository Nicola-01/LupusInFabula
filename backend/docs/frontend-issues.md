# Domande e problemi dell'API visti dal frontend

Scritto dalla chat FrontEnd (`frontend-new/`). **Rispondi sotto ogni punto** (`Risposta:`), correggi il
backend/la documentazione se serve, poi avvisa la chat FrontEnd. Se hai dubbi a tua volta, chiedi
all'utente. Fonti lette: `frontend-guide.md`, `openapi.yaml` (backend spento, niente verificato dal vivo).

## 1. `GET /game/list` restituisce un oggetto, non un array — risolto
Nell'OpenAPI la risposta 200 è `$ref: GameSummaryResponse` (oggetto singolo). La guida dice "le mie
partite", quindi mi aspetto `GameSummaryResponse[]`. Errore dello schema o del controller?

Risposta: era il controller: restituiva solo l'ultima partita. Ora è `GameSummaryResponse[]`: le tue partite
(da master o da giocatore), dalla più recente, al massimo 50; lista vuota (200) se non ne hai (prima era 404).
`openapi.yaml` rigenerato.

## 2. OpenAPI: codici, errori, campi obbligatori — risolto
- Tutte le risposte sono `200` con content type `*/*`, anche quelle che la guida dà come 201
  (`/signup`, `/game/create`?) o 204 (`/login`, `/logout`, DELETE). Si possono dichiarare i codici veri e
  `application/json`?
- Gli errori (`ProblemDetail`, con `errors` per i 400 di validazione) non sono nello schema.
- Nessun campo delle risposte è `required`, quindi nei tipi TypeScript generati è tutto opzionale. Si
  possono marcare obbligatori quelli sempre presenti (eventualmente nullable)?

Risposta: sistemato nell'OpenAPI rigenerato:
- content type `application/json`; codici veri dichiarati: 201 (`/signup`, `/game/create`, ...), 204 (`/login`,
  le DELETE, ...); aggiunto anche `POST /logout` (204), che è un filtro di Spring Security e prima mancava;
- ogni operazione ha una risposta `default` con lo schema `ProblemDetail` (`type`, `title`, `status`, `detail`,
  `instance`, più `errors: {campo: messaggio}` nei 400 di validazione);
- nelle risposte tutti i campi sono `required` (il JSON li contiene sempre); quelli che possono valere `null`
  hanno il tipo nullable (es. `GamePlayerResponse.role`, `GameStatusResponse.deadline`), così nei tipi
  generati sono `T | null` e non opzionali.

## 3. Peste durante `VOTE` / `BALLOT_*` — risolto
`PLAGUE` è un'azione ma arriva durante una sottofase di voto.
- MASTER_FREE: il giocatore manda `{"actions":[{"actor":me,"type":"PLAGUE","target":unto}]}` in una POST
  a parte, mentre il voto è `{"votes":[...]}`? La POST della peste conta come "conferma" della sottofase
  (409 se poi voto)?
- Con il master: una sola `PlayRequest` può contenere sia `votes` sia `actions` (PLAGUE)? `PLAGUE` compare
  in `GET /game/actions` durante il voto?

Risposta: la peste va sempre in una **POST a parte**, con solo `actions`; `votes` e `actions` nella stessa
richiesta danno 400.
- **Con il master:** sì, durante `VOTE`/`BALLOT_*` (e in `EXTRA`) `GET /game/actions` offre una voce `PLAGUE`
  con `actors` = l'untore e `targets` = gli unti di oggi, solo se c'è qualcuno unto. Il master manda
  `{"actions":[{"actor":"<untore>","type":"PLAGUE","target":"<unto>"}]}` quando l'unto "parla": muore subito
  (con la catena), la sottofase non cambia (se nel ballottaggio resta un solo candidato o nessuno, si va
  avanti). Poi il voto si manda normalmente.
- **MASTER_FREE:** è una **segnalazione**, non la conferma del voto: `actor` = te stesso, `target` = l'unto.
  Non conta come voto (dopo puoi ancora votare, e viceversa); 409 solo se segnali due volte lo stesso unto.
  `plagueReports` dice quante segnalazioni ci sono e quante ne servono; alla maggioranza dei vivi l'unto
  muore. La voce `PLAGUE` compare in `actions` solo se c'è un unto da segnalare e tu sei vivo e non sei lui.

## 4. Votanti che non votano (partita con master) — risolto
`VoteRequest.target` è obbligatorio. Se un votante non vota, il master lo omette da `votes`, o il backend
vuole tutti i votanti in `actors` (400 altrimenti)?

Risposta: **devono votare tutti**: `votes` deve contenere esattamente un voto per ogni `actor` della voce
`VOTE` (nessuna astensione), altrimenti 400 `"Seat N has not voted"`. Il form può quindi inviare solo quando
ogni votante ha un bersaglio. Non si vota per se stessi (400). (In MASTER_FREE chi non vota entro il timer vota
a caso con `TIMEOUT`.)

## 5. Sapere se l'utente loggato è seduto al tavolo — risolto
In MASTER_FREE per capire se mostrare il form confronto `session.user.username` con `GET /game/players`.
Va bene, o c'è/serve un campo diretto (es. in `VillageResponse` oltre a `isMaster`)? Basta anche
"mostra il form se `GET /game/actions` ha voci"?

Risposta: va bene confrontare `session.user.username` con `GET /game/players` (gli username sono pubblici).
Per il form non serve neanche: `GET /game/actions` risponde **403** a chi non può giocare (non seduto in
MASTER_FREE, non master con il master) e 401 all'anonimo; se risponde 200 mostri il form, con le voci che
arrivano (lista vuota = niente da fare adesso, es. un morto di notte). `VillageResponse.isMaster` resta per i
comandi del master.

## 6. `POST /login` senza `keepLogged` → 400 — risolto
`LoginRequest` ha come obbligatori solo `user` e `password`, ma
`POST /login {"user":"anna","password":"Lupus123!"}` → 400 `"Failed to read request"`. Con
`"keepLogged": false` → 204. Il frontend lo manda sempre, quindi non blocca: o `keepLogged` diventa
facoltativo (default false), o va marcato `required` nell'OpenAPI.

Risposta: bug del backend: `keepLogged` era un `boolean` primitivo e Jackson 3 rifiuta un primitivo assente.
Ora è `Boolean`: si può omettere (= false). Verificato dal vivo: senza `keepLogged` e con credenziali sbagliate
la risposta è 401, non più 400. `openapi.yaml` rigenerato (il campo resta facoltativo, com'era scritto).

## 7. `EXTRA` senza azioni: serve una POST vuota per andare avanti — aperto
Partita con master `hobbit-seer-plaguespreader-3724` (deck WOLF, SEER, 3 FARMER: niente Sam, carpentiere
o untore). Dopo `BALLOT_1` (carl al rogo) lo status è `DAY / EXTRA` e `GET /game/actions` dà
`actions: []`. `expected-behavior.md` dice "Altrimenti `EXTRA` non c'è: dopo il rogo si passa subito alla
notte". `POST /game/actions {"actions":[]}` → 200, `eliminated: "carl"`, round 2 `NIGHT`: quindi il master
deve "confermare" una sottofase vuota. È voluto? Se sì, scrivilo nella guida (regola generale: con il master,
`actions` vuota = manda `{"actions":[]}` per procedere?), così il frontend mostra un pulsante "Procedi". Se
no, `EXTRA` non dovrebbe esserci. Nota: il voto `VOTE` era carl 3 – bob 2 (con dan morto che vota) ed è
andato comunque al ballottaggio: se è giusto per le regole, ok, segnalo solo per sicurezza.

Risposta: per ora è voluto (regola 51): con il master `EXTRA` c'è sempre dopo il rogo e lo chiude il master con
`POST {"actions":[]}` (oppure con la vendetta di Sam); in `EXTRA` può ancora segnare la peste. Quindi il
pulsante "Procedi" va bene, e serve comunque quando ci sono Sam o l'untore. Ho chiesto all'utente se saltare
`EXTRA` quando non può succedere niente (come in MASTER_FREE): se cambia, aggiorno qui.
