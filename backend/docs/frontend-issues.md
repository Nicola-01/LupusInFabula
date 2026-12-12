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

## 7. `EXTRA` senza azioni: serve una POST vuota per andare avanti — risolto (vedi 15)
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

## 8. Testi dei ruoli e delle impostazioni solo in inglese — risolto
Il frontend diventa bilingue (italiano e inglese, scelta dell'utente). `GET /api/rules/roles` (`description`) e
`GET /game/settings` (`description`) rispondono solo in inglese. Proposta: il backend sceglie la lingua da
`Accept-Language` (`it` → italiano, altrimenti inglese), oppure da un parametro `?lang=it|en`. Il frontend
manderà l'header `Accept-Language` con la lingua scelta. I nomi di ruoli, azioni e impostazioni li traduce il
frontend dagli enum: servono solo le descrizioni. Altre stringhe pensate per l'utente (`detail` degli errori)
restano in inglese per ora: dimmi se vuoi tradurre anche quelle.

Risposta: decisione dell'utente: niente `Accept-Language`, ogni risposta contiene **tutte le lingue**, così cambiare
lingua non richiede nuove richieste. In `GET /api/rules/roles` e `GET /game/settings` `description` ora è un oggetto
`{"en": "...", "it": "..."}`: prendi la chiave della lingua scelta (se manca, `en`). I nomi restano tuoi.
`openapi.yaml` rigenerato.

## 9. Home: giocatori e fase nelle liste delle partite — risolto
La home mostra per ogni partita (in corso e concluse) il numero di giocatori, la fase e la sottofase.
- `GameSummaryResponse` (`GET /game/list`): mancano `players` (numero di giocatori), `round`, `phase`,
  `subphase`. Per le partite finite: round/fase/sottofase in cui è finita.
- `LiveGameResponse` (`GET /game/live`): ha `players`, `round`, `phase`, manca `subphase`.
Si possono aggiungere (stessi enum di `GameStatusResponse`)? Il frontend non li ricava dai log, perché
sarebbe una richiesta per partita.

Risposta: aggiunti. `GameSummaryResponse` ha ora `players` (numero di posti), `round`, `phase`, `subphase`; per le
partite finite sono quelli in cui la partita è finita. `LiveGameResponse` ha `subphase` (dopo `phase`). Tutti
obbligatori, stessi enum di `GameStatusResponse`. `openapi.yaml` rigenerato.

## 10. Colore dell'utente: manca dove serve il proprio e quello del master — risolto
Il frontend mostra ogni utente col suo `color` (null → colore di default). Mancano due punti:
- `SessionResponse.user` (`PlayerResponse`, `GET /api/session`): non ha `color`, quindi il proprio gettone nella
  barra in alto resta col colore di default. Si può aggiungere `color` lì? Così dopo `PUT /user/me/color` il
  frontend ricarica la sessione e il colore si aggiorna ovunque.
- `GameSummaryResponse` / `LiveGameResponse` (`GET /game/list`, `GET /game/live`): `master` è solo il nome, il
  gettone del master nella home resta col colore di default. Serve un `masterColor` (string | null)?

Risposta: aggiunti entrambi. `PlayerResponse` (quindi `GET /api/session` → `user.color`) ha `color` (string | null);
`GameSummaryResponse` e `LiveGameResponse` hanno `masterColor` (string | null) subito dopo `master`. Nota: in
`GameSummaryResponse` `master` è un boolean (sei tu il master), non il nome. `openapi.yaml` rigenerato.

## 11. Storico partite dell'utente: numero di giocatori — risolto
Nel profilo, la tabella delle partite (`GET /user/{username}/logs`, `UserGameResponse`) deve mostrare anche il
numero di giocatori. `UserGameResponse` ha `rounds`, `startedAt`, `endedAt` (la durata la calcola il frontend), ma
non `players`. Si può aggiungere `players` (int, numero di posti), come in `GameSummaryResponse`?

Risposta: aggiunto. `UserGameResponse` (`GET /user/{username}/logs`) ha `players` (numero di posti al tavolo) subito
dopo `rounds`. `openapi.yaml` rigenerato.

## 12. Ricerca giocatori con una sola lettera — risolto
`GET /user/search/{text}` risponde 400 "Search text must be at least 2 characters" se `text` ha un carattere.
L'utente vuole che la ricerca (amici nel profilo, giocatori nella creazione partita) parta dalla prima lettera.
Si può abbassare il minimo a 1 carattere? Il frontend toglie il suo limite di 2 lettere.

Risposta: fatto. `GET /user/search/{text}` accetta 1 carattere; 400 ("Search text must not be blank") solo se il testo
è vuoto dopo aver tolto gli spazi. I risultati restano al massimo 20.

## 13. Pareggio all'ultimo ballottaggio: regola a scelta e avviso al master — risolto
Oggi un pareggio in `BALLOT_2` manda al rogo uno a caso tra i pari (regola 13). L'utente vuole poter scegliere la
regola alla creazione della partita:
- **default**: giocatore a caso tra i pari (come oggi);
- **alternativa**: in caso di pareggio vincono i lupi (la regola del vecchio codice).

Proposta: una nuova voce di `GET /game/settings` (es. `TIE_WOLVES_WIN`, con `description` en/it), assente = sorteggio.
Così il frontend la mostra già tra le opzioni nella creazione partita senza altro codice, e la legge da
`GameStatusResponse.settings`.

Avviso al master: durante `BALLOT_2` il frontend mostra al master (e ai giocatori in MASTER_FREE) "Se c'è ancora
pareggio: uno a caso tra i pari va al rogo" oppure "... vincono i lupi", in base a `settings`. Non serve altro dal
backend, ma conferma che il pareggio in `BALLOT_2` è l'unico caso con sorteggio (in `VOTE` e `BALLOT_1` il pareggio
porta solo al ballottaggio successivo) e dimmi il nome del setting.

Risposta: fatto, nome `TIE_WOLVES_WIN` (in `GET /game/settings`, con `description` en/it). Assente = un giocatore a
caso tra i pari va al rogo; presente = un pareggio in `BALLOT_2` chiude la partita, `winner` `WOLVES`, nessuno muore
(i voti restano nel log). Confermo: il sorteggio c'è **solo** in `BALLOT_2`; in `VOTE` e `BALLOT_1` il pareggio porta
al ballottaggio successivo. Vale anche in MASTER_FREE. `openapi.yaml` rigenerato.


## 14. Sessione: la partita in corso anche da giocatore — risolto
La barra in alto mostra "Il tuo villaggio" (link a `/village/{id}`) usando `SessionResponse.gamemaster`, quindi solo
al master. L'utente lo vuole anche quando è un giocatore seduto in una partita non finita. Si può aggiungere a
`SessionResponse` (`GET /api/session`) un `currentGame: string | null` (public id della partita non finita in cui
l'utente è master **o** giocatore, come `PlayerSearchResponse.currentGame`)? Il frontend userà `currentGame` per il
link, e `gamemaster` resta com'è.

Risposta: aggiunto. `SessionResponse.currentGame` (string | null) = public id della partita non finita in cui sei master
o hai un posto; `gamemaster` invariato (solo da master). `openapi.yaml` rigenerato.

## 15. `EXTRA` senza niente da fare — risolto
La guida dice che `EXTRA` ("Dopo il rogo") c'è "solo se serve", ma l'utente se la vede chiedere anche quando non può
succedere nulla (il form non ha voci da compilare, il master deve solo confermare). Regola voluta: se nella sottofase
`EXTRA` nessuna azione è possibile (il votato non è Sam né il carpentiere con il potere, nessun unto vivo che possa
parlare), il backend la salta e passa direttamente alla notte. Puoi verificare quando oggi si entra in `EXTRA` e
saltarla quando `actions` sarebbe vuoto? Il frontend non deve fare niente: mostra solo quello che arriva da
`GET /game/actions` e dallo stato.

Risposta: fatto. Oggi (prima della modifica) con il master si entrava **sempre** in `EXTRA` dopo il rogo. Ora
`EXTRA` resta solo se `GET /game/actions` vi offrirebbe qualcosa: `REVENGE` (il votato è Sam, morto) o `PLAGUE`
(un unto di oggi è vivo). Altrimenti la risposta del rogo (`POST /game/actions` del voto) ha già `round`+1, `NIGHT`,
`NIGHT`, con `eliminated` e `deaths` del rogo. Il carpentiere non c'entra: il suo potere si applica nel rogo stesso.
MASTER_FREE invariato (lì `EXTRA` resta solo per la vendetta di Sam). Nessun cambio di schema.

## 16. Descrizioni dei ruoli troppo lunghe per la carta — risolto
La carta del ruolo (frontend) mostra la descrizione nello spazio sotto l'illustrazione e adatta il carattere allo
spazio: con testi oltre ~200 caratteri il carattere scende a 8–9px. Proposta di testi più corti (stesso significato,
da verificare con `rules.md`), da mettere in `model/Role` (en) e `messages_it.properties` (it). I ruoli non elencati
restano come sono. Dubbi segnati con (?).

| Ruolo | en | it |
|---|---|---|
| BERSERKER | Once per game, at night, he attacks two players and dies that same night. The knight cannot stop him. | Una sola volta per partita, di notte, attacca due giocatori e muore quella stessa notte. Il cavaliere non lo ferma. |
| PUPPY | A wolf of the pack, but the seer sees him as Not Wolf. If he is the last wolf, he cannot be mauled on his first night alone. | Lupo del branco, ma il veggente lo vede Non lupo. Se resta l'ultimo lupo, la prima notte da solo non può essere sbranato. |
| PLAGUE_SPREADER | At night he anoints a player. The next day the anointed cannot say yes or no, or dies; the anointing spreads to both neighbours. | Di notte unge un giocatore. Il giorno dopo l'unto non può dire sì o no, o muore; l'unzione passa ai due vicini. |
| DORKY | A wolf who does not know the pack. Each night he points at a player: if it is a wolf, he joins the pack. If he is the last wolf, he becomes the pack. | Lupo che non conosce il branco. Ogni notte indica un giocatore: se è un lupo, entra nel branco. Se resta l'ultimo lupo, diventa lui il branco. |
| EXPLORER (?) | A wolf who may act once per game: that night he alone mauls the pack's victim. | Lupo che può agire una sola volta per partita: quella notte sbrana lui, e solo lui, la vittima del branco. |
| SHERIFF | At night he may kill a player. A pack member or a victory stealer dies; a villager makes the sheriff die instead. | Di notte può uccidere un giocatore. Se è del branco o un ladro di vittoria muore lui; se è un contadino muore lo sceriffo. |
| KNIGHT | At night he protects a player from the wolves (not from the anointing). Never himself, never the same player two nights in a row. | Di notte protegge un giocatore dai lupi (non dall'unzione). Non se stesso, né la stessa persona due notti di fila. |
| SEER | At night he asks the master whether a player is a wolf. If he probes the hamster, it dies and he is not told. | Di notte chiede al master se un giocatore è un lupo. Se sonda il criceto mannaro, il criceto muore e lui non lo sa. |
| CARPENTER | Once per game, if he is voted to the stake, he refuses the wood: no stake that day. | Una volta per partita, se viene votato al rogo, si rifiuta di dare la legna: quel giorno niente rogo. |
| KAMIKAZE (?) | If the wolves attack him at night, he dies together with the wolf who mauls him. | Se di notte i lupi lo attaccano, muore insieme al lupo che lo sbrana. |
| SAM | If he dies by day, for any reason, he points at a player, who dies at once. | Se muore di giorno, per qualunque motivo, indica un giocatore, che muore subito. |
| WOLF | The wolves know each other and each night agree on whom to maul. | I lupi si conoscono e ogni notte scelgono insieme chi sbranare. |
| HAMSTER | Wolves cannot kill him. He dies if the seer probes him or the knight protects him. Wins if he survives with the villagers. | I lupi non possono ucciderlo. Muore se il veggente lo sonda o il cavaliere lo protegge. Vince se sopravvive con i contadini. |
| MEDIUM (?) | Each night the master tells him whether the player burnt at the stake was Wolf or Not Wolf. | Ogni notte il master gli dice se il giocatore morto al rogo era Lupo o Non lupo. |

(?) EXPLORER: il testo originale ("the wolves' first action will be to maul... only the explorer can maul") non è
chiaro, correggi secondo il motore. KAMIKAZE: tolti il ricattatore e il bombardiere, che non sono ruoli del gioco.
MEDIUM: tolto "dalla seconda notte (prima notte della partita)", che si contraddice; rimettilo se serve.
PUPPY: tolto "può essere proposto per lo spretamento" (non è una regola di questo gioco).

Risposta: applicato (su richiesta dell'utente) in `model/Role` e `messages_it.properties`, con le correzioni secondo
`rules.md` 12: Sam solo se votato (regola 9), kamikaze esplode sui visitatori (3, 29), cucciolo sbrana solo da ultimo
lupo (18, 31), esploratore supera il cavaliere, medium dalla seconda notte (11), dorky entra anche senza lupi (19).

## 17. Comandi del master su una partita finita da più di 3 minuti — da fare

Richiesta dell'utente: passati 3 minuti da `endedAt`, la partita non si tocca più. Oggi `PREVIOUS_SUBPHASE` /
`PREVIOUS_PHASE` riaprono anche una partita finita da giorni.

- Backend: rifiutare tutti i comandi di `POST /game/status/{id}` (e le giocate) quando `winner != null` e
  `now - endedAt > 3 min` (es. 409 con un codice dedicato). Rifiutare `END_GAME` su una partita già finita, se non lo fa già.
- Frontend (già fatto): nasconde la sezione Master dopo 3 minuti, `END_GAME` su una partita finita e `SKIP_DAY`
  fuori dal voto del round 1 (copia la regola di `service/README.md`). Se preferite, un campo tipo
  `commands: GameCommand[]` (comandi disponibili ora) nello status eviterebbe di copiare le regole nel frontend.

## 18. Regole: veggente sul criceto, cavaliere su se stesso — risolto

Richiesta dell'utente (partita `giuda-sheriff-giuda-4617`, notte 2: Japo INVESTIGATE aiorT, criceto).

- **Veggente che sonda il criceto:** oggi il criceto muore e il veggente non riceve niente (`seenWolf` null, nessun
  insight). Deve invece ricevere la risposta normale, **non lupo** (`wolf: false`), e il criceto muore lo stesso.
  Vale anche per il medium/dorky se hanno la stessa eccezione.
- **Cavaliere:** può proteggere **anche se stesso**; l'unico vincolo resta non proteggere la stessa persona due notti
  di fila (se stesso incluso). Oggi se stesso non è tra i `targets`.
- Aggiornare di conseguenza le descrizioni di SEER, HAMSTER e KNIGHT (`model/Role` en e `messages_it.properties`) e
  `rules.md`.

**Risposta (BackEnd):** fatto. Il veggente che sonda il criceto riceve `wolf: false` (insight e log), il criceto muore.
Il cavaliere ha se stesso tra i `targets` di `PROTECT`, tranne la notte dopo aver protetto se stesso. Descrizioni
SEER e KNIGHT aggiornate in en e it, `rules.md` aggiornato. Nessun cambio di API. Serve riavviare il backend.

## 19. Ruoli: descrizione breve e descrizione completa — risolto

Richiesta dell'utente: ogni ruolo ha due testi.
- **breve** (una o due frasi, ~120 caratteri al massimo): va sulla carta, dove lo spazio è poco (oggi le descrizioni
  lunghe scendono a 8–9px);
- **completa**: le regole intere del ruolo, mostrata nel dettaglio del ruolo (finestra accanto alla carta) e nella
  pagina delle regole.

Proposta: in `GET /api/rules/roles` (`RoleResponse`) aggiungere `shortDescription: {en, it}` accanto a
`description` (che resta la completa), da `model/Role` (en) e `messages_it.properties` (it). Le descrizioni
accorciate al punto 16 possono fare da base per le brevi; per le complete, il testo di `rules.md`.
Dopo il cambio: aggiornare `frontend-guide.md` e rigenerare `openapi.yaml`. Il frontend userà `shortDescription`
sulle carte e `description` altrove.

**Risposta (BackEnd) al #19:** fatto. `RoleResponse` ha `shortDescription` `{en, it}` (≤ 130 caratteri) prima di
`description` `{en, it}`, che ora è il testo completo con le regole del ruolo. `openapi.yaml` rigenerato, guida aggiornata.
