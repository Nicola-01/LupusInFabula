# `websocket/` — avvisi in tempo reale della partita

Un WebSocket per partita, su `/gameWS/{publicId}`. Una "stanza" è l'elenco delle connessioni aperte
su quel `publicId`. Il socket non porta dati di gioco: dice solo "ricarica", e due bozze che sono cose in
divenire, non ancora uno stato del database: la bozza dei voti del master e la bozza dell'attacco del branco.

## Il flusso

1. Il browser apre `ws://host/gameWS/{publicId}`. È una richiesta HTTP normale, quindi passa dalla
   catena di Spring Security e il cookie di sessione dice chi è l'utente (`session.getPrincipal()`).
   Anche un anonimo può connettersi: riceve `update` e i voti.
2. Il server risponde `101 Switching Protocols`, e `GameSocketHandler` aggiunge la sessione alla stanza.
   Se la partita non esiste, chiude con `NOT_ACCEPTABLE`.
3. Messaggi, in JSON:
   - **server → client** `{"type":"update"}`: dopo ogni cambio della partita il client ricarica con le GET
     (`status`, `players`, `actions`, `logs`), che già filtrano per chi chiede.
   - **master → server → stanza** `{"type":"votes","votes":{...}}`: la bozza dei voti diurni. Il server
     ricontrolla tutto (master, fase, sottofase, niente MASTER_FREE), costruisce il JSON da sé e lo
     rimanda a tutta la stanza. Il testo ricevuto non viene mai inoltrato così com'è.
   - **membro vivo del branco → server → altri membri vivi** `{"type":"pack","draft":{"attack","actor","targets"}}`: la bozza
     dell'attacco del branco in MASTER_FREE, di notte. Non va a tutta la stanza: vedi "La bozza del branco".

Un messaggio che non rispetta il formato (JSON rotto, altro `type`, più di 50 voti o più di 5 attacchi) viene
ignorato in silenzio, senza chiudere la connessione.

## Perché WebSocket semplice e non STOMP

Vedi la sezione "WebSocket: come funziona" nel README della radice. In breve: pochi tipi di messaggio
e un solo canale per partita non giustificano un broker STOMP e una libreria JS dedicata.

## Perché `update` e le bozze, non i dati

La visibilità resta nelle GET: il socket non deve sapere cosa vede ogni giocatore. Un messaggio con i
dati sarebbe una seconda copia della logica di `RoleVisibility`, da tenere sincronizzata a mano. Le uniche
eccezioni sono le bozze (voti del master, attacco del branco), che non sono dati di gioco ma intenzioni
ancora da confermare.

## Voti pubblici in MASTER_FREE

In MASTER_FREE i voti confermati sono pubblici in diretta. A ogni `update` di una partita MASTER_FREE in
VOTE/BALLOT_1/BALLOT_2 il server manda anche `votes` con i voti confermati finora, letti da `pending_action`
e non dalla memoria. Lo stesso messaggio arriva subito a chi si connette. I giocatori non possono mandare
`votes` dal socket: votano con `POST /game/actions`, e il server ignora i loro messaggi `votes`.
Le bozze dei giocatori non sono voti: il branco le manda sul socket (vedi "La bozza del branco").

## La bozza del branco

In MASTER_FREE, di notte, un membro vivo del branco manda il suo attacco in diretta
(`{"type":"pack","draft":{"attack":"MAUL","actor":"Japo","targets":["Nick"]}}`; `attack` e `actor` possono essere
`null`, `targets` è un array di al più 2 nomi. Un `draft` che non rispetta questa forma è ignorato.)
Il server la inoltra agli **altri membri vivi del branco**, e a nessun altro: il mittente no, gli anonimi no,
i non membri no, i morti no.

- **Perché il server filtra i destinatari.** Un messaggio a tutta la stanza direbbe agli altri giocatori chi
  sta per attaccare chi, cioè un'informazione segreta del branco. Il filtro usa `MasterFreeService.packTonight`,
  la stessa regola della conferma, così il socket non duplica la logica dei ruoli.
- **Il server compone il messaggio.** `sender` e `round` li mette il server (dalla sessione e dalla partita), e il
  `draft` è quello letto e validato, mai il testo grezzo: un client non può spacciarsi per un altro compagno.
- **Perché in memoria (`packDrafts`).** Come le bozze dei voti: è intenzione, non dato da salvare. Chi entra dopo
  la riceve, se è ancora nel branco e il round è lo stesso. Si cancella quando la stanza si svuota.
- **Perché la POST decide ancora.** La bozza non è una conferma: non cambia la notte, non va in `pending_action`.
  Il branco conferma con la POST come prima (vedi il README dei service); la bozza serve solo a vedere le scelte
  degli altri prima di confermare.

## Perché `@TransactionalEventListener`

`onGameUpdated` non parte subito, ma dopo il **commit** (`AFTER_COMMIT`, il default). Così il client che
ricarica trova i dati già scritti: non può leggere una risposta vecchia. `fallbackExecution = true` serve
per un evento pubblicato fuori da una transazione: in quel caso parte subito, altrimenti andrebbe perso.

## La bozza dei voti

- Tenuta in memoria (`drafts`) con il round e la sottofase. Chi si connette la riceve **solo** se round e
  sottofase sono ancora quelli e la partita non è finita: una bozza vecchia non si mostra.
- Cancellata quando la stanza si svuota. Il master che ricarica la pagina la ritrova.
- Le bozze del branco (`packDrafts`) seguono la stessa regola, ma per membro: vedi "La bozza del branco".

## Perché `ConcurrentWebSocketSessionDecorator`

`sendMessage` di una sessione WebSocket non è thread-safe: due partite diverse o due richieste possono
scrivere insieme. Il decorator serializza le scritture, e ha un limite di tempo (5 s) e di buffer (64 KB):
un client lento viene chiuso invece di bloccare gli altri. Per questo il `broadcast` cattura anche le
`RuntimeException` (`SessionLimitExceededException` è una `RuntimeException`).

## Origine

Spring controlla l'`Origin` dell'handshake: di default accetta solo la stessa origine. È il comportamento
voluto in produzione. Il server Vite di sviluppo sta su un'altra porta: vedi lo `shortcut` in
`WebSocketConfig` (si risolve con `setAllowedOriginPatterns` al passo 8).

## Limite noto

Le stanze sono in memoria di un solo processo (`shortcut` in `GameSocketHandler`). Con più istanze
servirebbe un broker (STOMP relay, Redis pub/sub).
