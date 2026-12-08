# TODO — porting del backend in `backend/`

Ordine pensato perché ogni passo usi solo cose già fatte. Gli URL restano quelli del vecchio
backend (`src/`), il JSON può cambiare (il frontend verrà adattato alla fine).
Ogni passo: codice via subagent Haiku, test, README del package aggiornato, spiegazione.

## Fatto

- [x] Progetto Spring Boot 4.2 / Java 21, `compose.yaml` con postgres (porta 5434)
- [x] `GlobalExceptionHandler` con `ProblemDetail`
- [x] Ruoli come enum, `GET /api/rules/roles`
- [x] Entity e repository: `Player`, `Friendship`, `Game`, `GamePlayer`, `GameAction`
      (analisi del vecchio schema in `dbReport.md`)

## 1. Utenti e autenticazione (Spring Security)

Sessione HTTP (`JSESSIONID`, in memoria) + remember-me (cookie `remember-me`) + CSRF per SPA
(`csrf.spa()`). Niente JWT: un solo frontend sullo stesso dominio e il WebSocket, dove il cookie
di sessione viaggia da solo. Dettagli in `security/README.md`.

- [x] Dipendenze `spring-boot-starter-security` e `spring-boot-starter-security-test`
- [x] `PasswordEncoder` (BCrypt) come `@Bean` in `security/SecurityConfig`
- [x] `POST /signup` (201, avvia la sessione), `POST /login` (204, opzione `keepLogged` = remember-me)
- [x] `POST /logout` (204, `LogoutFilter` di Spring: invalida la sessione, cancella i cookie)
- [x] `SecurityFilterChain`: URL protetti come `UserFilter`, pagine e statici pubblici
- [x] `GET /api/session` (utente loggato, con publicId della partita di cui è master)
- [x] Package `exceptions/` con `AlreadyUsedException` (409, `ErrorResponseException`)
- [x] 401/403 come `ProblemDetail` (`GlobalExceptionHandler`, anche per gli errori dei filtri)
- [x] Test: service con Mockito, `PlayerDetailsService` con Mockito, flusso completo con MockMvc
- [ ] Logout da tutti i dispositivi (oggi solo il browser corrente; servirebbe Spring Session JDBC o `tokenVersion`)

## 2. Profilo e amici (`/user/**`)

- [x] `GET /user/me`, `PUT /user/me` (username, email, password), `DELETE /user/me` (soft delete, D4: username bloccato, email liberata)
- [x] `GET /user/{username}` (sostituisce `GET /api/habitant/{username}`, rimosso)
- [x] `GET /user/search/{text}` (min 1 carattere non vuoto, max 20, esclude cancellati e se stessi)
- [x] `GET/POST/DELETE /user/me/friend` (amicizia a senso unico, D6; DELETE con body)

## 3. Creazione partita (`/game/create`, `/game/settings`, `/game/list`)

- [x] ~~`GET /game/create`~~ tolto: i ruoli sono in `GET /api/rules/roles`; `GET /game/settings`
- [x] `POST /game/create`: validazione numero ruoli/giocatori, assegnazione casuale, `publicId`
- [x] `GET /game/list` (partite dell'utente)
- [x] `GET /api/village/{publicId}`
- [x] Impostazioni alla creazione: `LARGER_ROLE_NUMBER` (mazzo + mano equilibrata), `MASTER_FREE` (il master gioca)
- [x] `DELETE /user/me` → 409 durante una partita
- [x] Mazzi salvati (`deck`, ruoli in jsonb): `GET/POST /user/me/deck`, `PUT/DELETE /user/me/deck/{id}`, `GET /user/{username}/deck`
- [x] Cancellazione account → cancella i suoi mazzi

## 4. Stato della partita (sola lettura)

- [x] Un solo URL per risorsa, la risposta dipende da chi chiede (niente `/master`, niente `GameMasterFilter`)
- [x] `GET /game/status/{id}`, `/game/players/{id}`, `/game/configuration/{id}` (tolto `/game/settings/{id}`: è in status)
- [x] Visibilità dei ruoli (`RoleVisibility`): master tutto, giocatore il suo e i compagni (lupi, mason), spettatore niente, a fine partita tutto; morti nascosti
- [x] In MASTER_FREE il master vede solo le sue cose
- [x] `GET /game/live`: bacheca delle partite in corso (max 50)
- [x] Lettura della partita senza account (status, players, configuration, live)
- [x] DORKY diventato lupo (ora calcolato in `Table.inPack`, usato da `RoleVisibility`)

## 5. Logica di gioco

- [x] Decidere le domande aperte di `dbReport.md`: D5, D7, D8, D10, D11 (decisioni in `docs/rules.md` §12)
- [x] Motore puro in `engine/` (primo blocco di ruoli), `POST /game/actions/{id}` per il master, una sottofase per richiesta
- [x] `POST /game/actions/{id}` per il master: azioni notturne, voto diurno, sottofase EXTRA
- [x] `GET /game/actions/{id}`: azioni possibili e bersagli validi per il master
- [x] azioni inviate dai giocatori (`MASTER_FREE`, 5c)
- [x] Risoluzione delle azioni per ruolo (protezione, blocco, peste, …), morti, cambio sottofase (per il master)
- [x] Condizioni di vittoria (`VictoryChecker`), chiusura della partita
- [x] Secondo blocco di ruoli (berserker, esploratore, cucciolo, dorky, kamikaze con le visite, giuda)
- [x] Peste di giorno: unzione a catena, morte in qualunque sottofase
- [x] Impostazioni `DORKY_SEEN_AS_WOLF`, `WOLVES_KNOW_DORKY`
- [x] 5b: comandi del master (fine partita, round precedente, salta giorno) e timer
- [x] 5c: `MASTER_FREE` (conferme, accordo del branco, voti, peste della maggioranza, `TIMEOUT`)
- [x] 5d: `ILLUSIONIST_BLOCK` lato giocatore, eventi (risposte private e bloccati: `GET /game/insights`)
- [ ] Lupo che attacca obbligatorio solo se in partita c'e' un ruolo che dipende da chi attacca (illusionista, kamikaze, ...); altrimenti l'attacco e' del branco e nel log l'attore e' "wolfpack"
- [ ] Molti test unitari: è la parte con più regole
- [x] Pubblicare un evento a ogni cambio di stato (azione, fase, fine partita), così lo step 6 (WebSocket) lo ascolta senza toccare la logica


## 6. Tempo reale

- [x] WebSocket `/gameWS/{publicId}` come bean (GameSocketHandler), stanze in memoria; utente dalla sessione
- [x] `{"type":"update"}` dopo ogni cambio (dopo il commit), {"type":"votes"} del master in diretta (bozza rimandata a chi si connette)

## 7. Statistiche e log

- [x] `GET /game/logs/{id}` (un solo URL, filtrato per chi chiede)
- [x] `GET /user/{username}/logs`, `GET /user/{username}/statistic`

## 8. Integrazione

- [x] Schema da Hibernate (ddl-auto=update, test con create-drop su lupus_test); partite storiche in src/main/database/03_ourGames.sql, da lanciare a mano una volta
- [ ] Versione dell'app nel bundle alla build (build-arg `APP_VERSION` dal branch `release/vX.Y.Z` → Vite `define`), niente `GET /config.js`: la versione mostrata è sempre quella della UI caricata. (FinanceWebApp usa `config.js` a runtime perché una sola immagine serve demo e prod; qui c'è una sola installazione.)
- [ ] Aggiornamento automatico: la build scrive anche `version.json` (servito `no-cache`); il frontend lo rilegge quando la scheda torna visibile e a ogni cambio pagina; se la versione è diversa, il prossimo cambio pagina è un caricamento completo (UI nuova). Mai ricaricare in mezzo a un form o durante la partita senza un cambio pagina. Niente service worker.
- [ ] `index.html` con `Cache-Control: no-cache`, asset di Vite (nomi con hash) con cache lunga `immutable`: senza, un browser può tenere la UI vecchia dopo una release
- [ ] Servire il frontend buildato + fallback delle pagine React (oggi `PageController`, `ErrorPageConfig`)
- [ ] Adattare il frontend al nuovo JSON
- [ ] `Dockerfile` e `docker-compose.yml` della radice puntano a `backend/`
- [x] OpenAPI con springdoc: /swagger-ui.html, copia in docs/openapi.yaml (rigenerare quando cambia l'API)
- [ ] Rimuovere il vecchio backend `src/`, aggiornare `CLAUDE.md` e README
