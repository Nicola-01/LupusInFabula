# `controller/` — strato HTTP

Riceve le richieste HTTP, le traduce in chiamate Java al service e restituisce la risposta.
**Nessuna logica qui**: ogni metodo è (quasi) una riga che chiama il service.

## Bean

Ogni classe è un bean `@RestController` (= `@Controller` + `@ResponseBody`: il valore restituito
viene scritto come JSON da Jackson invece di essere il nome di una pagina).
Dipende **solo** dai service, iniettati dal costruttore con `@RequiredArgsConstructor`.

## Annotazioni

| Annotazione | Dove | Significato |
|---|---|---|
| `@RestController` | classe | è un controller REST, risposte in JSON |
| `@RequestMapping("/api/rules")` | classe | prefisso comune a tutti i metodi |
| `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping` | metodo | verbo HTTP + resto del percorso |
| `@PathVariable` | parametro | pezzo dell'URL: `/game/{id}` → `UUID id` (conversione automatica) |
| `@RequestParam` | parametro | query string: `?page=2` |
| `@RequestBody` | parametro | il JSON del body convertito nel DTO di richiesta |
| `@Valid` | parametro | applica le regole del DTO (`@NotBlank`, `@Size`...); se fallisce → 400 |
| `@AuthenticationPrincipal` | parametro | l'utente loggato: Spring lo prende dalla sessione (vedi `security/README.md`) |

## Risposta

Si restituisce `ResponseEntity<XxxResponse>` per scegliere lo status in modo esplicito:
`ResponseEntity.ok(body)` (200), `ResponseEntity.status(HttpStatus.CREATED).body(...)` (201),
`ResponseEntity.noContent().build()` (204).

Gli errori **non** si gestiscono qui con try/catch: il service lancia un'eccezione e la traduce
in risposta un unico `@RestControllerAdvice`, `GlobalExceptionHandler`.

## Errori: `GlobalExceptionHandler` e `ProblemDetail`

Ogni errore esce nello stesso formato JSON, lo standard **RFC 9457 "Problem Details"**
(`Content-Type: application/problem+json`), rappresentato in Spring dalla classe `ProblemDetail`:

```json
{ "title": "Not Found", "status": 404, "detail": "Game 'wolf-seer-sam' not found" }
```

Lo standard prevede anche `type` (URL che descrive il tipo di errore; omesso quando vale il
default `about:blank`) e `instance` (l'URL della richiesta; Spring non lo imposta da solo).

Il frontend legge sempre `status` e `detail`, qualunque sia l'errore.

### `@RestControllerAdvice`: cos'è

Senza un gestore, ogni metodo del controller dovrebbe avere il suo try/catch e costruirsi la
risposta d'errore a mano (com'era il vecchio backend). `@ControllerAdvice` è un bean "consigliere"
che vale **per tutti i controller insieme**: quando un qualsiasi controller lancia un'eccezione,
Spring la passa a lui invece di rispondere con la sua pagina d'errore di default.
`@RestControllerAdvice` = `@ControllerAdvice` + `@ResponseBody`: quello che i suoi metodi
restituiscono viene scritto come JSON, come in un `@RestController`.

Dentro, ogni metodo `@ExceptionHandler(X.class)` dice: "se esce un'eccezione di tipo X, rispondi
con quello che restituisco io". Se più metodi vanno bene, Spring sceglie quello con il tipo **più
specifico** (`GameNotFoundException` batte `ErrorResponseException`, che batte `Exception`).

### Cosa succede quando arriva un errore

```
1. il service lancia  new GameNotFoundException("abc")
2. l'eccezione risale: service → controller → Spring MVC (nessun try/catch nel nostro codice)
3. Spring cerca nel @RestControllerAdvice un @ExceptionHandler adatto
4. il metodo trovato costruisce un ProblemDetail
5. Spring lo scrive come JSON con lo status giusto
```

### `extends ResponseEntityExceptionHandler`: cosa ereditiamo

`ResponseEntityExceptionHandler` è una classe **scritta da Spring** che contiene già un
`@ExceptionHandler` per ognuna delle eccezioni che Spring MVC stesso lancia, ciascuno che
costruisce il `ProblemDetail` giusto. Estendendola, `GlobalExceptionHandler` **eredita tutti quei
metodi**, come se li avessimo scritti noi:

| Situazione | Eccezione lanciata da Spring | Risposta che otteniamo gratis |
|---|---|---|
| URL che non esiste | `NoResourceFoundException` | 404 |
| `POST` su un endpoint solo `GET` | `HttpRequestMethodNotSupportedException` | 405 |
| body non JSON / JSON rotto | `HttpMessageNotReadableException` | 400 |
| `/game/abc` dove serve un UUID | `MethodArgumentTypeMismatchException` | 400 |
| `@Valid` fallito | `MethodArgumentNotValidException` | 400 |
| la **nostra** eccezione di dominio | `ErrorResponseException` (sua sottoclasse) | lo status che porta dentro |

Senza `extends` dovremmo scrivere un `@ExceptionHandler` per ognuna di queste righe.

Ogni metodo ereditato è `protected` e si può **sovrascrivere** (`@Override`) per cambiarne il
comportamento. Noi ne cambiamo uno solo e ne aggiungiamo uno:

- `@Override handleMethodArgumentNotValid` (validazione fallita): il metodo originale risponde
  solo `"detail": "Invalid request content."`; il nostro aggiunge
  `"errors": {"username": "must not be blank", ...}`, così il frontend sa quale campo evidenziare.
- `@ExceptionHandler(Exception.class) handleUnexpected`: per le eccezioni che **nessun** altro
  metodo gestisce (un `NullPointerException`, un errore SQL). È per forza un bug: viene scritto
  nel log con lo stack trace (`log.error`) e al client arriva un 500 generico, **senza** il
  messaggio dell'eccezione, che potrebbe contenere dettagli interni (SQL, nomi di classi). Essendo
  il tipo più generico, Spring lo usa solo se nessun altro handler corrisponde.

`@Slf4j` (Lombok) crea il campo `log`.

### Perché non c'è un `buildErrorResponse` come in FinanceWebApp

La differenza sta in **chi decide status e messaggio dell'errore**.

**FinanceWebApp**: l'eccezione contiene solo un testo. Status e titolo li decide l'handler.

```java
// l'eccezione: solo il messaggio
public class TagNotFoundException extends RuntimeException {
  public TagNotFoundException(String message) { super(message); }
}

// l'handler: un metodo per eccezione, che sceglie 404 e "Tag Not Found"
@ExceptionHandler(TagNotFoundException.class)
public ResponseEntity<ProblemDetail> handleTagNotFound(TagNotFoundException ex, HttpServletRequest req) {
  return buildErrorResponse(ex, HttpStatus.NOT_FOUND, "Tag Not Found", req);
}

// il "costruttore" del JSON, condiviso dai 13 metodi
private ResponseEntity<ProblemDetail> buildErrorResponse(Exception ex, HttpStatus status, String title, ...) {
  ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
  pd.setTitle(title);
  ...
  return ResponseEntity.status(status).body(pd);
}
```

Ogni handler ha le stesse 5 righe per costruire il `ProblemDetail` cambiando solo status e
titolo: `buildErrorResponse` serve a non ripeterle.

**Qui**: l'eccezione nasce **già con il `ProblemDetail` completo**.

```java
public class GameNotFoundException extends ErrorResponseException {
  public GameNotFoundException(String publicId) {
    super(HttpStatus.NOT_FOUND,                                   // status
        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,     // il JSON, già pronto
            "Game '" + publicId + "' not found"),
        null);
  }
}
```

Il metodo ereditato da `ResponseEntityExceptionHandler` per `ErrorResponseException` fa in pratica
`return ResponseEntity.status(ex.getStatusCode()).body(ex.getBody())`: prende il `ProblemDetail`
che l'eccezione ha già e lo restituisce. Non c'è un metodo per eccezione, quindi non c'è codice
ripetuto da raccogliere in un helper: il lavoro che in FinanceWebApp fa `buildErrorResponse`, qui
lo fa il costruttore dell'eccezione.

| | FinanceWebApp | Qui |
|---|---|---|
| Status e messaggio decisi da | l'handler | l'eccezione |
| Nuova eccezione = | classe + metodo nell'handler | solo la classe |
| `ProblemDetail` costruito da | `buildErrorResponse` | il costruttore dell'eccezione |

FinanceWebApp aggiunge anche `instance` (URL) e `timestamp` a ogni errore: se servissero, il posto
giusto sarebbe sovrascrivere **un solo** metodo della classe base, `handleExceptionInternal`, da
cui passano tutte le risposte d'errore ereditate.

### Eccezioni di dominio

Il service lancia eccezioni che **portano con sé lo status HTTP**, estendendo
`ErrorResponseException` di Spring:

```java
public class GameNotFoundException extends ErrorResponseException {
  public GameNotFoundException(String publicId) {
    super(HttpStatus.NOT_FOUND,
        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Game '" + publicId + "' not found"),
        null);
  }
}
```

Nessun `@ExceptionHandler` da aggiungere: `ResponseEntityExceptionHandler` le gestisce già tutte.
**Differenza con FinanceWebApp**: lì ogni eccezione estende `RuntimeException` e ha il suo metodo
nel `GlobalExceptionHandler` (13 eccezioni → 13 metodi quasi uguali). Qui lo status sta
nell'eccezione e il gestore è uno solo. Il prezzo: le eccezioni conoscono un concetto HTTP (lo
status); in un'app che espone solo REST è un compromesso comune.

Le eccezioni di dominio stanno nel package `exceptions/` (vedi il suo README).

### Test

`src/test/java/dev/busato/lupus/controller/GlobalExceptionHandlerTest.java` usa **MockMvc
standalone** (`MockMvcBuilders.standaloneSetup`): niente contesto Spring e niente database, solo un
controller finto definito nel test e il gestore (`setControllerAdvice`). MockMvc simula le
richieste HTTP senza avviare Tomcat; `jsonPath("$.detail")` legge un campo del JSON di risposta.

## `GameController`

| Metodo e URL | Body | Risposta | Errori |
|---|---|---|---|
| `GET /game/settings` | — | 200 `[{name, description}]` | |
| `POST /game/create` | `{players: [...], roles: {"WOLF": 2, ...}, settings: ["MASTER_FREE", ...]}` | 201 `{publicId}` + header `Location: /village/{publicId}` | 400 regole (con `players` per i giocatori), 409 già in partita |
| `GET /game/list` | — | 200 `[{publicId, startedAt, endedAt, winner, master}]`, le partite del chiamante, dalla più recente (max 50) | — (lista vuota se non ha giocato) |
| `GET /api/village/{publicId}` | — | 200 `{publicId, isMaster, winner, settings}` | 404 |
| `GET /game/insights/{publicId}` | — | 200 `{insights: [{player, round, type, target, wolf}], blocked: [{player, round}]}` (login richiesto) | 401 anonimo, 404 partita |

- **`players` è in ordine di posto**: il primo della lista siede al posto 1. Le chiavi di `roles` e
  i valori di `settings` sono i nomi delle costanti dell'enum (`"WOLF"`, `"MASTER_FREE"`).
- **`GET /game/create` non esiste più**: i ruoli disponibili sono in `GET /api/rules/roles`, con
  gli stessi dati di prima.
- **`@io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201" o "204", ...)`** sui
  metodi che rispondono 201 o 204: springdoc non può dedurre il codice da un `ResponseEntity` (il
  tipo di ritorno è solo il corpo), quindi senza l'annotazione la spec mostrerebbe 200.
- **`ResponseEntity.created(uri)`** mette lo status 201 e l'header `Location`, cioè dove trovare
  la risorsa appena creata. Il corpo resta `{publicId}`, così il frontend può anche leggerlo
  senza seguire l'header.
- **`GET /game/list`** restituisce un **array** di partite (come master o giocatore), dalla più
  recente, al massimo 50. Se il chiamante non ha mai giocato l'array è vuoto (200), non un 404.
- **`/api/village` restituisce le `settings`** perché in `MASTER_FREE` il frontend deve mostrare al
  master la vista da giocatore.
- **Chi può leggere `/api/village`**: per ora qualunque utente loggato può leggere `/api/village` di
  qualsiasi partita, come nel vecchio backend. Chi vede cosa è lo step 4 di `TODO.md`.
- **`GET /game/insights/{publicId}`** dice a chi lo chiede le risposte private (veggente, medium, dorky) e
  i round in cui è stato bloccato. Sta sotto `/game/**`, quindi serve il login (401 se anonimo). Chi vede
  cosa è in `RoleVisibility.seesAnswersOf`: tutto per il master di una partita con master e a partita
  finita, solo le proprie per un giocatore seduto, niente per gli altri. Perché una GET e non un evento
  nella POST: vedi `service/README.md`, "Risposte private".


## `DeckController` (mazzi salvati)

| Metodo e URL | Body | Risposta | Errori |
|---|---|---|---|
| `GET /user/me/deck` | — | 200 `[DeckResponse]` | |
| `POST /user/me/deck` | `{name, players, roles}` | 201 `DeckResponse` | 400 regole, 409 nome già usato |
| `PUT /user/me/deck/{deckId}` | `{name, players, roles}` | 200 `DeckResponse` | 400 regole, 404 mazzo non trovato o di un altro, 409 nome già usato |
| `DELETE /user/me/deck/{deckId}` | — | 204 | 404 mazzo non trovato o di un altro |
| `GET /user/{username}/deck` | — | 200 `[DeckResponse]` | 404 utente inesistente o cancellato |

- **404 e non 403 per il mazzo di un altro**: il controller non distingue "non esiste" da "è di un
  altro". Il motivo è in `repository/README.md` (`findByIdAndOwnerId`).
- **I mazzi sono pubblici**: `GET /user/{username}/deck` lo vede qualunque utente loggato, e
  restituisce solo i mazzi di quell'utente. Modificare o cancellare resta riservato al proprietario.
- **`/user/me/deck` e `/user/{username}/deck` non si scontrano**: come `/user/me` e
  `/user/{username}`, il segmento fisso `me` batte la variabile. Uno username `me` non può esistere.
- **`{deckId}` è un `UUID`**: un valore non valido nell'URL (`/user/me/deck/abc`) dà 400 da Spring,
  prima di arrivare al service (`MethodArgumentTypeMismatchException`, vedi la tabella sopra).

## Stato della partita (sola lettura)

Quattro `GET` sulla partita. Sono **pubbliche**: anche senza login si può guardare una partita (vedi
`security/README.md`, "Letture pubbliche"). A cambiare è la risposta, in base a chi chiede: senza
login si è spettatori (vedi `service/README.md`).

| Metodo e URL | Risposta | Errori |
|---|---|---|
| `GET /game/status/{publicId}` | 200 `{publicId, master, round, phase, startedAt, endedAt, winner, settings}` | 404 partita inesistente |
| `GET /game/players/{publicId}` | 200 `[{username, seat, role, dead, deathRound, deathPhase}]` | 404 |
| `GET /game/configuration/{publicId}` | 200 `{deck: {"WOLF": 2, ...}}` | 404 |
| `GET /game/live` | 200 `[{publicId, master, startedAt, round, phase, players, settings}]` | |

- **`role` è `null`** se il ruolo non è visibile a chi chiede (regole in `RoleVisibility`).
- **`configuration` mostra il mazzo, non la mano**: con `LARGER_ROLE_NUMBER` è il mazzo intero,
  perché nessuno deve sapere quali carte sono state scartate.
- **`/game/live` è la bacheca**: partite in corso, dalla più recente, al massimo 50.

**Un solo URL per risorsa.** Il vecchio backend aveva `/game/players/{id}` e
`/game/players/{id}/master`, più un filtro (`GameMasterFilter`) che controllava l'URL per capire
chi chiedeva. Ora il server sa chi chiede (`@AuthenticationPrincipal`) e la risposta dipende da
quello: niente varianti e niente filtro. Per le azioni dello step 5, che sono scritture riservate
al master, si userà `@PreAuthorize`. `GET /game/settings/{id}` è stato tolto: le impostazioni sono
in `status`.

## `POST /game/actions/{publicId}` (solo master)

Il master invia una sottofase della partita alla volta (vedi `service/README.md`, "`GamePlayService`").
Il body contiene **entrambe** le liste, e quale delle due conta dipende dalla sottofase della partita:

```json
{
  "actions": [{"actor": "nick", "type": "MAUL", "target": "luca"}],
  "votes":   [{"voter": "anna", "target": "luca"}]
}
```

- `actions` (`ActionRequest`: `actor`, `type`, `target`) per `NIGHT` e `EXTRA`. Il `target` può essere
  `null` quando il ruolo lo permette (lo sceriffo non spara).
- `votes` (`VoteRequest`: `voter`, `target`) per `VOTE`, `BALLOT_1` e `BALLOT_2`.
- La lista che non serve nella sottofase corrente è `[]`.

Gli username (non i numeri di posto) sono quelli che il frontend conosce; il service li converte in
posti prima di chiamare il motore.

**Risposta 200** (`PlayResponse`, esempio; i tipi dei campi da confermare con il service):

```json
{"round": 2, "phase": "DAY", "subphase": "VOTE", "deaths": ["luca"], "eliminated": null,
 "candidates": ["anna", "marco"], "insights": [], "toldBlocked": [], "winner": null}
```

| Campo | Significato |
|---|---|
| `round`, `phase`, `subphase` | lo stato **dopo** la richiesta: dove è la partita adesso |
| `deaths` | chi è morto con questa richiesta (di notte o dopo il rogo) |
| `eliminated` | chi è andato al rogo (`null` se nessuno, o se serve un ballottaggio) |
| `candidates` | i candidati del ballottaggio successivo (vuoto se non serve) |
| `insights` | risposte private di veggente e medium (`InsightResponse`) da mostrare al master |
| `toldBlocked` | chi, al mattino, deve sapere di essere stato bloccato (vuoto con `ILLUSIONIST_BLOCK`) |
| `winner` | la fazione che ha vinto, se la partita è finita (`null` altrimenti) |

**Errori:**
- **400** azione non valida (es. "The pack must send exactly one maul", "Seat 3 cannot vote for 3"):
  il `detail` è il messaggio del motore, `InvalidActionException`. Niente è salvato.
- **403** chi chiama non è il master: lo decide `@PreAuthorize` (vedi `security/README.md`).
- **404** partita inesistente (`GameNotFoundException`). `GameAccess` risponde `true` per le partite
  inesistenti, così il 404 arriva dal service e non un 403 (vedi `security/README.md`).
- **409** partita già finita (`GameEndedException`).
- `MASTER_FREE`: 400 per ora (vedi step 5c).

## `GET /game/actions/{publicId}` (solo master)

Stesso URL del `POST`, metodo diverso: la `GET` dice **cosa** il master può mandare adesso, la `POST`
lo manda. Hanno lo stesso `@PreAuthorize("@gameAccess.isMaster(#publicId, principal)")`, quindi
per un giocatore normale la risposta è 403 in entrambi i casi.

```json
{"round": 1, "phase": "DAY", "subphase": "VOTE",
 "actions": [
   {"type": "VOTE", "actors": ["anna", "luca", "marco"], "targets": ["anna", "luca"], "required": true},
   {"type": "PLAGUE", "actors": ["marco"], "targets": ["anna"], "required": false}]}
```

- `actors`: chi deve agire. Per `VOTE` sono tutti i votanti (i morti votano alla prima votazione);
  per `MAUL` è il branco, e ne agisce uno solo.
- `targets`: i bersagli che il motore accetta (la stessa validazione della `POST`).
- `required`: `false` vuol dire che si può omettere (lo sceriffo non spara).

La risposta è un `ActionsResponse` (`round`, `phase`, `subphase`, `actions`). Una partita finita dà
`actions: []` invece del 409 della `POST`. È la lettura che il frontend fa prima di mostrare i bottoni
al master: non deve conoscere le regole, le legge dal motore.

## `POST /game/status/{publicId}` (solo master)

Stesso URL del `GET` dello stato, con il metodo `POST`: la lettura è di tutti, il comando solo del master
(`@PreAuthorize("@gameAccess.isMaster(...)")`). Body `{"command": "TIMER_EXTEND", "minutes": 3}` (`minutes`
solo per `TIMER_EXTEND`, 1-10). Risposta 200 con il nuovo `GameStatusResponse`. Errori: 400 comando non
valido nello stato attuale (il `detail` dice perché), 404 partita inesistente, 409 partita finita (salvo i
`PREVIOUS_*`), 403 se chi chiama non è il master. Il `GET` dello stato sta sotto `/game/**`, quindi richiede
il login come le altre letture di partita.

## Classi

- `DeckController` — mazzi salvati: lista, creazione, modifica e cancellazione dei propri, lista
  pubblica dei mazzi di un utente.
- `GameController` — partite: impostazioni, creazione, ultima partita, pagina del villaggio, e
  `POST /game/actions/{publicId}` (solo master, vedi sopra). Non ha
  `@RequestMapping` di classe: gli URL hanno prefissi diversi (`/game` e `/api`), quindi ogni metodo
  scrive il suo percorso per intero.
- `RoleController` — `GET /api/rules/roles`: ruoli giocabili raggruppati per tipo.
- `PageController` — pagine del frontend: `GET /login`, `/signup`, `/rules`, `/village/**`, `/habitant/**` →
  `forward:/index.html`. In produzione il build di `frontend` sta in `static/` dentro il jar (lo copia il
  `Dockerfile`); a un caricamento diretto o a un refresh di una rotta di react-router il server non ha un file
  con quel nome, quindi gli restituisce `index.html` e la pagina la disegna React. `forward:` (non `redirect:`):
  l'URL nel browser non cambia e non c'è un secondo giro. `/` non serve: è la *welcome page* di Spring Boot.
  Le rotte sconosciute danno il 404 `ProblemDetail` JSON, non la pagina NotFound di React. Alternativa scartata:
  nginx davanti che serve i file e fa da proxy alle API (un'immagine in più e un proxy da mantenere uguale a
  `vite.config.ts`). In dev non conta: le pagine le serve Vite (5173).
- `AuthController` — `POST /signup`, `POST /login` (201/204, sessione creata a mano), `GET /api/session`.
  Il logout non ha un metodo: `POST /logout` lo gestisce il `LogoutFilter` di Spring Security.
- `GlobalExceptionHandler` — ogni eccezione → `ProblemDetail` (vedi sopra).

### Errori di sicurezza: perché passano dal `GlobalExceptionHandler`

I filtri di Spring Security (CSRF, utente non loggato, permessi) lanciano le loro eccezioni
**fuori** dal controller, quindi `@ExceptionHandler` non le vedrebbe. `SecurityConfig` le
inoltra al `handlerExceptionResolver` di Spring MVC, lo stesso che usa il controller, e così
arrivano ai due metodi aggiunti in `GlobalExceptionHandler`:

- `handleAuthentication(AuthenticationException)`: 401. "Wrong credentials" per il login
  sbagliato (`BadCredentialsException`), "Authentication required" nel resto.
- `handleAccessDenied(AccessDeniedException)`: 403. "Invalid or missing CSRF token" per
  `CsrfException` (che è una sottoclasse di `AccessDeniedException`), "Access denied" nel resto.

Il risultato: anche un 401 o un 403 del filtro ha lo stesso JSON `ProblemDetail` di tutti gli altri
errori, costruito in un solo punto. Dettagli in `security/README.md`.

## Come funziona `POST /login`

```java
@PostMapping("/login")
public ResponseEntity<Void> login(
    @Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
  startSession(body.user(), body.password(), body.keepLogged(), request, response);
  return ResponseEntity.noContent().build();
}
```

**I parametri**:
- `@RequestBody LoginRequest body`: Jackson converte il JSON
  `{"user":"nick","password":"...","keepLogged":true}` nel record.
- `@Valid` controlla `@NotBlank` su `user` e `password` **prima** di eseguire il metodo.
- `HttpServletRequest` / `HttpServletResponse`: Spring passa la richiesta e la risposta "grezze".
  Servono a `startSession` per leggere e creare la sessione e per aggiungere i cookie.

**Il metodo** non restituisce dati: il risultato del login è nei **cookie**, messi da
`startSession` nella risposta.
1. Controlla le credenziali. Se sono sbagliate lancia un'eccezione e il metodo si ferma.
2. Crea una sessione nuova.
3. Ci salva dentro l'utente.
4. Con `keepLogged`, aggiunge il cookie `remember-me`.

**Le risposte possibili**:

| Caso | Status | Chi lo produce |
|---|---|---|
| login riuscito | **204 No Content**, cookie `JSESSIONID` (+ `remember-me` se `keepLogged`) | `ResponseEntity.noContent()` |
| `user` o `password` vuoti | 400, `errors` per campo | `@Valid` → `handleMethodArgumentNotValid` |
| credenziali sbagliate, utente inesistente o cancellato | 401 "Wrong credentials" | `BadCredentialsException` → `handleAuthentication` |
| header `X-XSRF-TOKEN` mancante o sbagliato | 403 | `CsrfFilter`, **prima** di arrivare al controller |
| JSON malformato | 400 | `HttpMessageNotReadableException`, gestita da `ResponseEntityExceptionHandler` |

**Perché 204 e non 200**: 204 vuol dire "riuscito, e non c'è un body". Il login non deve
restituire dati: il frontend, se gli servono, chiama `GET /api/session`. Il signup risponde invece
**201 Created**, perché crea una risorsa nuova (il giocatore).

## `UserController` (`/user/**`)

| Metodo e URL | Body | Risposta | Errori |
|---|---|---|---|
| `GET /user/me` | — | 200 `ProfileResponse` con email | 401 |
| `PUT /user/me` | `{currentPassword, username?, password?}` | 200 profilo aggiornato (email = `username@lupus.com`) | 400, 403 password sbagliata, 409 username usato |
| `PUT /user/me/color` | `{color}` (`#rrggbb` o `null`) | 204 | 400 formato sbagliato, 401 |
| `DELETE /user/me` | `{currentPassword}` | 204, sessione e remember-me chiusi | 403 |
| `GET /user/{username}` | — | 200 profilo **senza email** | 404 |
| `GET /user/search/{text}` | — | 200 `[PlayerSearchResponse]` | 400 se vuota |
| `GET /user/me/friend` | — | 200 `[FriendResponse]` | |
| `POST /user/me/friend` | `{username}` | 201 `FriendResponse` | 400 te stesso, 404, 409 già amico |
| `DELETE /user/me/friend` | `{username}` | 204 | 404 non è un amico |

- **`/user/me` e `/user/{username}` non si scontrano**: Spring sceglie il pattern più specifico,
  e un segmento fisso (`me`) batte una variabile. Uno username `me` non può esistere (minimo 3 caratteri).
- **`@AuthenticationPrincipal PlayerPrincipal me`**: Spring passa il principal della sessione;
  il controller usa solo `me.id()` e lascia tutto il resto al service.
- **DELETE con body**: Spring lo legge con `@RequestBody` come per POST. Lo standard HTTP non dà
  un significato al body di una DELETE e qualche proxy potrebbe scartarlo; lo teniamo perché è
  l'API vecchia e tra frontend e backend non ci sono proxy che lo tolgono.
- **Perché non c'è più `/api/habitant/{username}`**: la usava solo la pagina delle statistiche
  (`/habitant/:username`) per sapere se l'utente esiste (404 → pagina non trovata) e per avere lo
  username scritto come è salvato (`/habitant/nick` → `/habitant/Nick`). `GET /user/{username}`
  restituisce le stesse informazioni, quindi il frontend userà quello.

### Come funziona `PUT /user/me`

```java
ProfileResponse profile = userService.update(me.id(), body);
if (body.username() != null || body.password() != null)
  sessionAuthenticator.refresh(profile.username(), request, response);
return ResponseEntity.ok(profile);
```

1. `userService.update` cambia i dati nel **database** e restituisce il profilo nuovo. La
   transazione si chiude qui: quando il metodo torna, le modifiche sono salvate.
2. Il database è aggiornato, ma due copie dei dati vecchi restano **fuori**:
   - il `PlayerPrincipal` nella sessione (RAM del server) ha ancora lo username vecchio;
   - il cookie `remember-me` nel browser è firmato con lo username e l'hash della password vecchi.
3. `refresh` sistema entrambe: crea un principal nuovo e lo salva in sessione, e se il browser
   aveva il cookie `remember-me` ne scrive uno nuovo nella risposta. Per questo servono `request` e
   `response`.

Senza `refresh`:
- **il remember-me non funziona più**: alla prossima apertura del browser, Spring legge il cookie,
  ricalcola la firma con i dati attuali, non coincide e lo cancella. Chi aveva scelto "resta
  loggato" si ritrova sloggato. Con lo username cambiato non trova nemmeno l'utente;
- **i log mostrano lo username vecchio** (`LogContextFilter` lo prende dal principal);
- qualunque codice futuro che usasse `me.username()` leggerebbe quello vecchio.

`/api/session` invece sarebbe già corretto, perché rilegge dal database usando `me.id()`, che non cambia.

Solo username e password richiedono il `refresh`: sono gli unici dati che stanno nel principal e
nella firma del cookie. Il cambio della sola password non tocca lo username; lo username ha ora anche l'email derivata (vedi `model/README.md`), ma il cookie non la contiene.

## MASTER_FREE in `GameController`

- `GET` e `POST /game/actions/{id}`: `@PreAuthorize("@gameAccess.canPlay(...)")`, e ricevono il
  `@AuthenticationPrincipal` perché in MASTER_FREE la risposta dipende da chi chiede.
- `POST /game/status/{id}`: `@gameAccess.canCommand(#publicId, #body.command(), principal)`. La SpEL
  legge il corpo, già validato da `@Valid` (il parametro si chiama `body`).

## Log e statistiche pubblici

- `GET /game/logs/{publicId}`: il log filtrato per chi chiede (`@AuthenticationPrincipal` può essere null: passante).
  Pubblico, come le altre letture della partita.
- `GET /user/{username}/logs` e `GET /user/{username}/statistic`: solo partite finite; pubblici, come il profilo.

## `GET /game/marks/{publicId}` (ruoli nuovi)

Pubblico, come `/game/logs/*`: il principal può essere `null` (anonimo, spettatore = `marks: []`). Il 404 per partita
sconosciuta arriva dal service. Il controller passa l'id del viewer (o `null`) a `MarkService` e restituisce il
`MarksResponse`. I segni non sono salvati: si ricalcolano dal log a ogni richiesta, quindi un rewind li toglie senza
codice in più. Vedi `service/README.md` e `docs/new-roles-api.md` §3.3.
