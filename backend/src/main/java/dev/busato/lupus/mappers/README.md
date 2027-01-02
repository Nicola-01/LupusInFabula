# `mappers/` — conversione entity → DTO

Un mapper per entity: trasforma l'entity (`model/`) nel DTO di risposta (`dto/`) e, quando serve,
il DTO di richiesta in entity. Tiene questa conversione in un posto solo invece di ripeterla in
ogni service.

## Bean

Ogni mapper è un bean `@Component` (bean generico: non è né logica di business né accesso ai
dati). Viene iniettato nei service con `@RequiredArgsConstructor`. Non ha dipendenze proprie e
non ha stato, quindi è sicuro condividerlo (singleton) tra tutte le richieste.

## Regole

- Solo copia e trasformazione dei campi, **nessuna query e nessuna regola di business**.
- Va chiamato **dentro** la transazione del service: se legge una relazione lazy
  (`player.getGame().getPublicId()`) Hibernate deve poterla caricare.
- Nei test dei service si usa il mapper vero (`@Spy`) invece di un mock: è codice puro, non c'è
  niente da fingere.

Esiste anche MapStruct, una libreria che genera i mapper da un'interfaccia; qui li scriviamo a
mano come in FinanceWebApp, finché sono pochi e semplici.

## Classi

- `PlayerMapper` — `Player` → `PlayerResponse` (`username`, `email`). Non espone `passwordHash`,
  `id` e `deletedAt`: il JSON è solo quello che il frontend mostra.
- `PlayerMapper.mapToOwnProfile` / `mapToPublicProfile` — `Player` → `ProfileResponse`. Il primo
  (per `/user/me`) ha l'email, il secondo (per il profilo di un altro) la lascia `null`: l'email è
  privata. Due metodi con il nome che dice chi li vede, invece di un `boolean` da ricordare.
- `RoleMapper` — `Role` (enum) → `RoleResponse`. Non richiede una transazione: l'enum è già in memoria.
  `shortDescription` e `description` sono mappe per lingua, costruite da `Descriptions` (vedi sotto).
- `GameMapper` — `Game` → `GameSummaryResponse` (`mapToSummary`) e `VillageResponse` (`mapToVillage`),
  e `GameSetting` → `SettingResponse` (`mapToResponse`). I metodi per la partita ricevono anche
  l'id di chi chiama, per calcolare `master` / `isMaster` (il master è `game.getMaster()`).
  `mapToVillage` copia le impostazioni in un nuovo `EnumSet`, perché il set della entity è lazy.
  Per le letture di `GameViewService` si aggiungono: `Game` → `GameStatusResponse` (`mapToStatus`),
  `Game` → `ConfigurationResponse` (`mapToConfiguration`), `Game` → `LiveGameResponse` (`mapToLive`),
  e il posto `GamePlayer` → `GamePlayerResponse` (`mapToPlayer(seat, showRole, anointed)`).
- **Il mapper copia, non decide.** `mapToPlayer` riceve il posto e due `boolean`, `showRole` e `anointed`: non sa chi
  chiede né perché un ruolo è nascosto. La decisione è del service (`GameViewService`, che chiede a
  `RoleVisibility`, vedi `service/README.md`). Così il mapper resta uguale qualunque regola cambi.
- `DeckMapper` — `Deck` → `DeckResponse`. Copia `roles` in un `EnumMap`: nel JSON i ruoli escono
  nell'ordine dell'enum, indipendentemente dall'ordine in cui la mappa è stata letta dal database.

## Descrizioni in più lingue: `Descriptions`

La `description` di ruoli e impostazioni è scritta in inglese nelle enum (`model/Role`, `model/GameSetting`).
I ruoli hanno due testi: `shortDescription` (la carta, circa 120 caratteri) e `description` (le regole complete).
Le traduzioni stanno in `src/main/resources/messages_it.properties`, una chiave per costante:
`role.WOLF.shortDescription=...`, `role.WOLF.description=...`, `setting.MASTER_FREE.description=...`.

- **Tutte le lingue in ogni risposta.** `RoleResponse.shortDescription`, `RoleResponse.description` e
  `SettingResponse.description` sono una
  mappa `{"en": "...", "it": "..."}`. Il frontend sceglie la chiave della lingua dell'utente e cambia lingua
  senza nuove richieste. Nessun `Accept-Language`: la lingua non dipende dalla richiesta.
- **`Descriptions`** (`@Component`) è l'unico posto che conosce le lingue: `LANGUAGES = [en, it]`. Il metodo
  `of(chiave, testoInglese)` mette `en` = testo dell'enum, e per le altre lingue chiede a `MessageSource`.
  `RoleMapper` e `GameMapper` lo iniettano e non toccano i bundle.
- **`MessageSource`** serve qui solo da caricatore dei file `messages*.properties`. Boot lo crea da solo,
  purché esista `messages.properties` (qui c'è solo un commento: il testo di default è l'enum).
- **Fallback.** `getMessage(chiave, null, default, locale)`: se la chiave manca in un bundle, restituisce il
  testo inglese dell'enum. Una costante senza traduzione esce in inglese invece di sparire.
- **Perché `spring.messages.fallback-to-system-locale=false`.** Con `true`, per una lingua senza bundle
  Spring prova la lingua della JVM del server: su un server in italiano il fallback sarebbe italiano invece
  che inglese. Con `false` si va direttamente al file base (inglese).
- **Aggiungere una lingua:** creare `messages_xx.properties` con le stesse chiavi e aggiungere il `Locale`
  a `Descriptions.LANGUAGES`. Nessun altro cambiamento.
- **Nei test** il mapper si costruisce con `new RoleMapper(new Descriptions(new StaticMessageSource()))`:
  senza messaggi ogni lingua ricade sull'inglese dell'enum.

## `mapToLogEntry` e i campi dei ruoli nuovi

`GameMapper.mapToLogEntry` non decide più da solo chi vede cosa: il service calcola `target` (il bersaglio reale per
una peste caduta altrove), `actors`, `landedOn`, `outcome` e `seen`, e il mapper li copia nel record. Così le regole di
visibilità restano in un posto solo (`GameViewService`), e il mapper resta una copia senza logica.
