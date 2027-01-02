# `service/` — logica di business

Il cuore dell'applicazione: le regole (del gioco, dei permessi, delle validazioni che coinvolgono
il database). Non sa nulla di HTTP: riceve e restituisce oggetti Java, e quando qualcosa va
storto **lancia un'eccezione** (es. `GameNotFoundException`), che sarà tradotta in risposta HTTP
altrove.

## Bean

Ogni classe è un bean `@Service`. Dipende da repository, mapper e altri service, iniettati con
`@RequiredArgsConstructor` (campi `private final`). È usato dai controller (e in futuro dal
WebSocket o da job pianificati: per questo la logica sta qui e non nel controller).

## Annotazioni

| Annotazione | Significato |
|---|---|
| `@Service` | registra la classe come bean dello strato di business |
| `@RequiredArgsConstructor` | (Lombok) costruttore con tutti i campi `final` → dependency injection |
| `@Transactional` | il metodo gira in **una** transazione: se lancia un'eccezione, tutte le scritture fatte vengono annullate (rollback) |
| `@Transactional(readOnly = true)` | transazione di sola lettura: Hibernate non controlla se gli oggetti sono stati modificati, più veloce |
| `@PreAuthorize("...")` | controlla i permessi prima di eseguire il metodo (non ancora usato: per ora i controlli sono nei filtri, vedi `security/`) |

`@Transactional` e `@PreAuthorize` funzionano tramite il **proxy** del bean (vedi README della
radice): valgono solo se il metodo è chiamato da un'altra classe, non da un metodo della stessa.

## Perché la transazione è qui

Un'operazione di gioco ("il lupo sbrana X") tocca più tabelle: azione, stato del giocatore,
fase della partita. O vanno a buon fine tutte o nessuna. Il service è l'unico punto che conosce
l'operazione intera, quindi è lui a decidere dove inizia e finisce la transazione.
Restituendo DTO (via mapper) invece di entity, tutti i dati sono letti **dentro** la transazione
(`open-in-view=false`: fuori non si può più caricare niente).

## Costruire la risposta: prima i dati, poi il record

Un `record` è un valore immutabile ("questi sono i dati, completi"). Si potrebbe creare
`new RolesByTypeResponse(new EnumMap<>(...))` e riempire dopo `response.roles()` (funziona: il
record tiene un riferimento alla mappa, che resta modificabile), ma contraddice l'idea del record.
Regola: **prepara i dati, poi crea il record in un colpo solo**, come fa `getRolesByType()`.

Alternativa con gli stream, in una sola espressione:

```java
return new RolesByTypeResponse(
    Arrays.stream(Role.values())
        .collect(Collectors.groupingBy(
            Role::getType,
            () -> new EnumMap<>(RoleType.class),
            Collectors.mapping(roleMapper::mapToResponse, Collectors.toList()))));
```

Più corta, ma `groupingBy` crea una chiave solo se c'è almeno un ruolo di quel tipo: i tipi vuoti
sparirebbero dal JSON invece di valere `[]`. Per questo il codice usa due cicli: il primo mette
tutte le chiavi, il secondo le riempie.

`getRolesByType()` non ha `@Transactional`: non legge il database (i ruoli sono un enum), quindi
non serve aprire una transazione. Le annotazioni di transazione servono quando il service
legge o scrive più righe e deve farlo in modo atomico, come sarà per le operazioni di gioco.

## Test

Unitari con Mockito, senza Spring e senza database: `@Spy` per il mapper (codice puro, niente da
fingere) e `@InjectMocks` per il service. Vedi `src/test/java/dev/busato/lupus/service/RoleServiceTest.java`.
Quando un service dipende da un repository, si usa `@Mock` per il repository.

## Esempio: `AuthService` (registrazione e sessione)

```java
@Transactional
public void signup(SignupRequest request) {
  if (playerRepository.existsByUsernameIgnoreCase(request.username()))
    throw new AlreadyUsedException("username");
  ...
  playerRepository.save(Player.builder().username(...).email(Player.emailFor(request.username()))...passwordHash(passwordEncoder.encode(request.password())).build());
}
```

Il controllo `existsBy...` prima del `save` dà il 409 con il campo giusto. L'email non arriva dal
client: è `username@lupus.com`, quindi l'unicità dello username la copre. Ma non basta da solo:
se due richieste identiche arrivano nello stesso istante, entrambe passano il controllo e la
seconda `save` viola il vincolo `UNIQUE` del database. Oggi quella violazione diventa un 500
generico (`GlobalExceptionHandler.handleUnexpected`); è un caso raro che si può trasformare in 409
catturando `DataIntegrityViolationException`, se serve.

`session(UUID playerId)` è `@Transactional(readOnly = true)`: legge il giocatore attivo (`findByIdAndDeletedAtIsNull`) e la sua partita
da master e restituisce un DTO (`SessionResponse`) già completo, così il controller non tocca
entity. Se il giocatore è cancellato lancia `InsufficientAuthenticationException`, che diventa 401.

## `Optional`, `map` e `::`

```java
String gamemaster = gameRepository
    .findFirstByMasterIdAndEndedAtIsNull(playerId)   // Optional<Game>
    .map(Game::getPublicId)                          // Optional<String>
    .orElse(null);                                   // String, oppure null
```

- **`Optional<Game>`** è una scatola che contiene una partita **oppure niente**. Il repository la
  usa al posto di `null` per dire che la partita potrebbe non esserci, e il compilatore ti
  costringe a gestire il caso vuoto.
- **`.map(f)`**: se la scatola è piena applica `f` al contenuto e restituisce una nuova scatola
  con il risultato (`Optional<Game>` → `Optional<String>`). Se è vuota non chiama `f` e resta
  vuota. Così non serve nessun `if (game != null)`.
- **`.orElse(null)`** apre la scatola: il valore se c'è, altrimenti quello di riserva. Le varianti
  sono `orElseThrow(...)`, che lancia un'eccezione (come in `session` per il giocatore), e
  `orElseGet(() -> ...)`, che calcola il valore di riserva solo se serve.
- **`Game::getPublicId`** è un **method reference**, la forma corta della lambda
  `game -> game.getPublicId()`: "chiama `getPublicId` sull'oggetto che ricevi". Si legge
  "classe `::` metodo". Altre forme: `playerMapper::mapToResponse`, cioè
  `p -> playerMapper.mapToResponse(p)` (metodo di un oggetto preciso), e `Player::new` (un
  costruttore).

Lo stesso codice senza `Optional`:

```java
Optional<Game> game = gameRepository.findFirstByMasterIdAndEndedAtIsNull(playerId);
String gamemaster = game.isPresent() ? game.get().getPublicId() : null;
```

## `UserService` e `FriendService`

- **Il giocatore "attivo"**: ogni metodo parte da `findByIdAndDeletedAtIsNull(id)`. Se l'account è
  stato cancellato da un altro dispositivo, la sessione rimasta aperta riceve 401 al primo uso.
- **Password attuale**: `PUT` e `DELETE /user/me` la richiedono (`passwordEncoder.matches`). Così
  una sessione lasciata aperta su un PC altrui non basta per cambiare password o cancellare l'account.
- **Nessun `save` in `update`**: dentro una transazione l'entity letta è *managed*; Hibernate
  confronta i campi alla fine (*dirty checking*) e scrive l'`UPDATE` da solo.
- **`saveAndFlush` in `FriendService.add`**: `since` è `@CreationTimestamp` e Hibernate lo valorizza
  quando scrive la riga. Con `save` l'`INSERT` è rimandato alla fine della transazione e il valore
  sarebbe ancora `null` nella risposta; `flush` lo forza subito.
- **Ricerca**: almeno 1 carattere (non vuota); i risultati sono comunque al massimo 20, esclude
  te stesso e i cancellati.
- **Amicizia a senso unico** (D6): aggiungere B mette solo la riga A → B.

## `GameService`: creazione della partita

`GameService.create` riceve l'id del master (dal principal della sessione) e il
`CreateGameRequest`, controlla le regole **in ordine** e, se sono tutte rispettate, distribuisce
i ruoli e salva la partita. Tutto avviene in una sola transazione: se una regola fallisce, non
viene scritto niente.

Ordine dei controlli:

1. il master esiste ed è attivo (altrimenti 401: account cancellato);
2. il master non è già in una partita aperta → 409 `InGameException`;
3. nessun username ripetuto → 400 `InvalidGameException`;
4. controllo di **ogni** giocatore: se qualcuno non va bene, il service raccoglie tutti i problemi
   e lancia **un solo** `InvalidPlayersException` (400), con la mappa `players`
   `{username: NOT_FOUND | IN_GAME | IS_MASTER}`. Così il frontend segna tutti i giocatori
   sbagliati insieme, non uno alla volta;
5. in `MASTER_FREE` il master deve essere nella lista, al suo posto → 400;
6. almeno 5 giocatori → 400;
7. ogni ruolo al massimo `maxNumber` → 400, e un ruolo nel mazzo ha 0 carte oppure almeno `minNumber` (es. un solo massone → 400);
8. numero di carte uguale al numero di giocatori (o maggiore con `LARGER_ROLE_NUMBER`) → 400;
9. equilibrio delle fazioni → 400;
10. distribuzione dei ruoli, `publicId`, salvataggio di `Game` e dei `GamePlayer`.

Lo username è cercato senza distinguere le maiuscole (`findByUsernameIgnoreCaseAndDeletedAtIsNull`),
e il duplicato nella lista è confrontato in minuscolo (`toLowerCase(Locale.ROOT)`): `Nick` e `nick`
sono la stessa persona.

### Perché la vecchia assegnazione dei ruoli era sbagliata

Il vecchio `randomRole` pescava tra i **nomi** dei ruoli rimasti (`roles.keySet()`), non tra le
carte. Lo schema, semplificato:

```java
// vecchio: pesca un NOME tra quelli rimasti, poi toglie una carta da quel ruolo
Role r = remaining.keySet().get(random.nextInt(remaining.size()));
remaining.merge(r, -1, Integer::sum);

// nuovo: un elemento per carta, mescolato; la carta i va al posto i
List<Role> deck = List.of(SEER, FARMER, FARMER, ...);   // una riga per carta
Collections.shuffle(deck);
```

Con `{SEER: 1, FARMER: 7}` le chiavi sono 2, quindi il primo giocatore era veggente con probabilità
1/2 invece di 1/8: il conteggio serviva solo a togliere la carta dopo, non a pesare la scelta.
L'effetto: i ruoli rari finivano quasi sempre ai primi posti della lista, cioè ai primi posti del
tavolo.

Ora il mazzo ha una carta per elemento (`SEER, FARMER×7`), `Collections.shuffle` lo mescola (ogni
ordine ha la stessa probabilità) e la carta `i` va al posto `i`. Nessun ruolo è favorito.

### Equilibrio delle fazioni (`unbalanced`)

Regole prese dal vecchio backend, con `n` = carte distribuite:

- buoni ≥ `floor(n / 2.5)`;
- cattivi ≤ `round(n / 3)`;
- cattivi ≥ `max(round(n / 8), 1)`.

| `n` | buoni almeno | cattivi al massimo | cattivi almeno |
|---|---|---|---|
| 5 | 2 | 2 | 1 |
| 8 | 3 | 3 | 1 |
| 12 | 4 | 4 | 2 |

Il vecchio codice andava in `NullPointerException` se non c'erano ruoli buoni o cattivi; ora
`unbalanced` li conta come 0 (con uno stream e `count()`), e la regola fallisce con un messaggio
che dice quanti ne servono.

### `LARGER_ROLE_NUMBER`: più carte dei giocatori

Il master sceglie più carte dei giocatori. Il mazzo si mescola e si prendono le prime `n` carte:
quella è la mano. Se la mano non è equilibrata, si rimescola, fino a 100 volte (`MAX_DEALS`); se
dopo 100 tentativi nessuna mano va bene, la richiesta fallisce con 400.

L'equilibrio si controlla sulla **mano**, non sul mazzo: altrimenti potrebbe capitare una partita
senza lupi, pescata dalle carte scartate. Il mazzo intero viene salvato in `Game.deck` (vedi
`model/README.md`): ai giocatori si mostrerà il mazzo, così nessuno sa quali ruoli sono davvero
in gioco.

### `MASTER_FREE`: il master gioca

In `MASTER_FREE` il creatore è comunque `Game.master` (gestisce la partita e le impostazioni) ed
è anche un `GamePlayer` con un ruolo. Vedrà solo le sue cose: questo sarà garantito dallo step 4 di `TODO.md`
(cosa vede il master e cosa vede il giocatore). Lo svolgimento (ognuno invia la propria
azione) è nello step 5.

`ILLUSIONIST_BLOCK` per ora è solo salvato nelle impostazioni: riguarda la risoluzione della notte
(step 5).

### `publicId`

Il codice pubblico della partita è tre nomi di ruolo più quattro cifre, per esempio
`seer-wolf-plaguespreader-0427`. Le combinazioni sono 20³ × 10 000 = 80 milioni, contro le 8000
del vecchio formato, dove i nomi delle partite finite restavano occupati per sempre. Il service
genera un codice e ripete finché `existsByPublicId` dice che è libero.

### Limite noto, accettato

Due creazioni nello stesso istante con lo stesso giocatore passano entrambe il controllo "non è in
partita". Non è gestito: è un'app interna e il caso è rarissimo.

### `UserService.delete` e la partita aperta

`UserService.delete` risponde 409 se l'account è in una partita aperta, come master o come
giocatore (`existsOpenGameOf`). Un account con partita in corso non si può cancellare.

I test sono in `src/test/java/dev/busato/lupus/service/GameServiceTest.java`.

## `DeckService`: salvare i mazzi

Un mazzo è un preset di ruoli. `DeckService` ne controlla le regole al salvataggio, con le stesse
regole della creazione partita. Il controllo di `maxNumber` e la lista delle carte sono un solo
metodo, `GameService.cards(Map<Role, Integer>)`: è `static` e package-private, quindi visibile alle
classi dello stesso package `service` e a nessun'altra. Lo usano sia la creazione della partita sia
i mazzi, così le due regole non possono divergere.

Regole al salvataggio:
1. ogni ruolo da `minNumber` a `maxNumber`, oppure 0 carte (per toglierlo basta non metterlo; il massone ha `minNumber` 2, gli altri 1);
2. numero di carte ≥ `players`;
3. se le carte sono **uguali** a `players`, l'equilibrio buoni/cattivi (`GameService.unbalanced`)
   si controlla subito, sul mazzo stesso;
4. se le carte sono **di più**, il mazzo serve per `LARGER_ROLE_NUMBER`: l'equilibrio non si
   controlla sul mazzo ma sulla mano distribuita alla creazione della partita (vedi sopra). Un
   mazzo con più carte può quindi essere salvato anche se, preso intero, non sarebbe equilibrato.

Altre regole:
- **Nome già usato dallo stesso utente** → 409 (`AlreadyUsedException("name")`). Il confronto non
  distingue maiuscole, come lo username; il vincolo `UNIQUE` del database è esatto e fa da ultima
  difesa.
- **Usare un mazzo**: il frontend legge `roles` dal mazzo e le copia nella `POST /game/create`. La
  partita salva la **propria** copia (`Game.deck`). Quindi modificare o cancellare il preset **non
  cambia** le partite già create.
- **Account cancellato**: `UserService.delete` cancella i suoi mazzi con `deleteByOwnerId`. È una
  delete vera, non soft: i mazzi sono pubblici (`GET /user/{username}/deck`) e non devono restare
  visibili. La riga di `Player` invece resta (soft delete, vedi `model/README.md`), perché le
  partite la referenziano.

## Chi vede cosa: `RoleVisibility` e `GameViewService`

Due classi con compiti separati. `RoleVisibility` decide **cosa** un giocatore può vedere;
`GameViewService` **legge** i dati dal database e applica quella decisione.

### `GameTables`: la tabella costruita una volta sola

`GameTables.of(game, seats, log)` converte posti e log delle entity nella `Table` del motore. Sta in
un posto solo perché la usano due parti: `GamePlayService` (il `Board` che valida ogni mossa del
master) e `GameViewService` (chi vede il branco). Con due conversioni separate, le due potrebbero
divergere: il master vedrebbe una regola e i giocatori un'altra. È `final` e package-private come
`RoleVisibility`: solo metodi statici, nessuna dipendenza.

### `RoleVisibility`: regole pure, non un bean

`RoleVisibility` è `final`, package-private, con costruttore privato e solo metodi `static`.
**Non è un bean**: le sue regole non hanno dipendenze (né repository, né altri service) e non
tengono stato. Un bean serve quando una classe ha dipendenze da iniettare o stato gestito da
Spring; qui non c'è niente di tutto ciò, e una classe di metodi statici è più semplice. Il
vantaggio è che si testa con JUnit puro, senza Spring e senza Mockito.

- `seesAll(game, viewerId)`: vede **tutti** i ruoli se la partita è finita, o se `viewerId` è il
  master di una partita che non è `MASTER_FREE`. Usa l'id perché il master non ha un `GamePlayer`.
- `canSee(game, table, viewer, target)`: una lista di regole, la prima che vale decide:
  1. `viewer == null` (spettatore, master senza posto) → niente;
  2. lo stesso posto → il proprio ruolo;
  3. due **lupo-aware** si vedono tra loro (`sharesPack`);
  4. `WOLVES_KNOW_DORKY` e il viewer è lupo-aware → vede il dorky (`seesDorky`);
  5. il giuda vede il lupo scelto da `judasWolf` (`seesJudasWolf`);
  6. due MASON si vedono tra loro (`sharesMasons`).

Ogni regola è un metodo piccolo: `canSee` si legge come l'elenco sopra.

**Il branco si calcola dal log.** Lupo-aware (`wolfAware`) è semplicemente `table.inPack`: il
cucciolo è sempre nel branco (regola 31), quindi è lupo-aware anche quando non può attaccare. Il
branco non è un campo salvato: `table.inPack` lo ricava dai posti e dallo storico (il dorky entra
quando indica un lupo). Così non può desincronizzarsi dalle
azioni: è la stessa decisione (D10) che usa il motore per le mosse.

**Il dorky fuori dal branco** non è lupo-aware: non vede nessuno e nessuno lo vede. Quando indica un
lupo entra nel branco e le regole dei lupi lo includono.

**`WOLVES_KNOW_DORKY` va in un verso solo.** Il branco sa chi è il dorky (l'impostazione dà
l'informazione ai lupi), ma il dorky non sa chi sono i lupi finché non entra. Per questo la regola
controlla `wolfAware(viewer)` e non il contrario.

**Il giuda e l'hash.** Giuda vede **un** lupo del branco iniziale: i posti con ruolo in
`Table.CORE_PACK` (vivi o morti, in ordine di posto), scelto con `hashCode` dell'id della partita
modulo il numero di lupi. L'hash dà sempre lo stesso lupo per quella partita senza salvarlo nel
database. Vivi e morti nella lista: se il lupo scelto muore, giuda non ne scopre un altro.

**Il log si legge solo se serve.** `players` carica il log (`findLog`, tutte le azioni della
partita) solo se qualcuno può essere nascosto: il master (o partita finita) vede tutto e non lo
carica; lo spettatore non vede niente e non lo carica. Il log può essere lungo, e `/game/players`
viene chiamato spesso.

Perché due metodi: `canSee` confronta solo i posti, mentre `seesAll` ha bisogno dell'id del master.
`seesAll` si calcola una volta per tutta la lista invece che una volta per posto.

Il ruolo dei morti resta nascosto fino alla fine della partita (scelta del progetto, come nel
vecchio backend). In `MASTER_FREE` il master è un giocatore normale: ha un posto e un ruolo, quindi
`seesAll` è falso per lui e vede il proprio posto tramite `canSee`.

### `GameViewService`: le letture

`GameViewService` fa le letture della partita: `status`, `players`, `configuration` e `live`.
Tutte sono `@Transactional(readOnly = true)`: non scrivono nulla, quindi Hibernate non deve
controllare quali oggetti sono cambiati (*dirty checking*) e il database può trattarle come sola
lettura.

È separato da `GameService`, che crea le partite. Ognuno dei due ha un motivo solo per cambiare:
le regole di creazione e le regole di visibilità non dipendono l'una dall'altra.

`players` cerca il posto di chi chiama (`viewer`) tra i posti della partita, calcola una volta
`seesAll` e, se serve, costruisce la tabella con `GameTables.of`. Per ogni posto chiede a
`RoleVisibility.canSee` se mostrare il ruolo (oppure vale `seesAll`) e passa il risultato al mapper:
se il ruolo non è visibile, nel JSON vale `role: null`. Il service decide, il mapper copia (vedi
`mappers/README.md`).

**Spettatori**: chiunque sia loggato può leggere qualunque partita, come nel vecchio backend. Uno
spettatore però vede solo le informazioni pubbliche: stato, posti, chi è vivo o morto, mazzo.

## Risposte private: `InsightService`

Le risposte di veggente, medium e dorky si salvano sulla riga dell'azione (`GameAction.seenWolf`), quando
la notte viene risolta. Perché sulla riga e non in una tabella nuova: la risposta è il risultato di
quell'azione, e il log è già la storia della partita; una tabella a parte si dovrebbe tenere allineata.

La lettura è una GET (`GET /game/insights/{publicId}`) e non un campo della POST: la risposta esiste
solo dopo la risoluzione (in `MASTER_FREE` il master non la riceve nella POST, e il giocatore la legge al
mattino). Le righe si creano solo alla risoluzione, quindi la lista è vuota durante la notte per
costruzione: nessun controllo di orario da fare.

Il blocco (regola 53) si ricava dal log: una riga `BLOCK` non bloccata con `target` = il giocatore, anche se
lui non ha azioni. Con `ILLUSIONIST_BLOCK` la lista è vuota (regola 23). Nessuna colonna nuova.
Un blocco su un giocatore che quella notte ha fatto un `EXPLORE` non bloccato non si vede (regola 27): il
controllo è in `exploredAnyway`. Le righe vecchie con un `EXPLORE` bloccato restano blocchi validi.

Chi vede cosa è `RoleVisibility.seesAnswersOf`: tutto solo per il master di una partita con master (non
MASTER_FREE), che gestisce la partita; un giocatore seduto vede solo le righe in cui lui è l'autore (o il
bersaglio, per i blocchi), **anche a partita finita**; uno spettatore o un anonimo non vede niente. Non
riusa `seesAll`: la fine partita apre i ruoli (`GET /game/players`), non le risposte private.

## Stream: `filter`, `findFirst`, `map`, `toList` (esempio: `GameViewService.players`)

```java
GamePlayer viewer =
    seats.stream()                                                // i posti, uno alla volta
        .filter(seat -> seat.getPlayer().getId().equals(viewerId)) // tiene solo il mio posto
        .findFirst()                                               // Optional<GamePlayer>
        .orElse(null);                                             // il mio posto, o null se non gioco
boolean all = RoleVisibility.seesAll(game, viewerId);          // calcolato una volta sola
Table table = GameTables.of(game, seats, log);                 // il log: sempre, serve anche agli unti
Set<Integer> anointed = game.getEndedAt() == null ? DayResolver.anointedToday(table) : Set.of(); // pubblici
return seats.stream()
    .map(seat -> gameMapper.mapToPlayer(
        seat, all || RoleVisibility.canSee(game, table, viewer, seat), anointed.contains(seat.getSeat())))
    .toList();                                                     // List<GamePlayerResponse>
```

Uno **stream** fa scorrere gli elementi di una lista attraverso una catena di passi:
- **`filter(condizione)`** lascia passare solo gli elementi per cui la lambda restituisce `true`;
- **`findFirst()`** prende il primo che arriva e lo mette in un `Optional` (vuoto se non è passato
  niente). Lo stream si ferma lì: non controlla gli altri posti;
- **`map(f)`** trasforma ogni elemento in un altro (qui `GamePlayer` → `GamePlayerResponse`);
- **`toList()`** raccoglie i risultati in una lista nuova, che non si può modificare.

`seat -> ...` è una **lambda**: una funzione senza nome, "dato un `seat`, calcola ...". Lo stesso
codice con i cicli:

```java
GamePlayer viewer = null;
for (GamePlayer seat : seats)
  if (seat.getPlayer().getId().equals(viewerId)) { viewer = seat; break; }
boolean all = RoleVisibility.seesAll(game, viewerId);
Table table = GameTables.of(game, seats, log);
Set<Integer> anointed = game.getEndedAt() == null ? DayResolver.anointedToday(table) : Set.of();
List<GamePlayerResponse> result = new ArrayList<>();
for (GamePlayer seat : seats)
  result.add(gameMapper.mapToPlayer(
      seat, all || RoleVisibility.canSee(game, table, viewer, seat), anointed.contains(seat.getSeat())));
```

**Come fa `seat` a essere un elemento di `seats`?** Il nome non c'entra: potresti scrivere
`x -> x.getPlayer()...` e funzionerebbe uguale. Sono due cose:
1. **chi chiama la lambda è lo stream**: `filter` la chiama una volta per ogni elemento, passando
   l'elemento come argomento. `seat` è il nome del parametro, come in un metodo
   `boolean isMine(GamePlayer seat)`;
2. **il tipo lo deduce il compilatore**: `seats` è `List<GamePlayer>`, quindi `seats.stream()` è
   `Stream<GamePlayer>`, e `filter` di uno `Stream<GamePlayer>` vuole una funzione che riceve un
   `GamePlayer` (`Predicate<GamePlayer>`). Per questo `seat.getPlayer()` compila: il parametro è un
   `GamePlayer` anche senza scriverlo. Si può scrivere esplicito: `(GamePlayer seat) -> ...`.

Perché si cerca prima `viewer`: le regole dipendono dal **ruolo di chi guarda** (un lupo vede gli
altri lupi), quindi serve il suo posto prima di decidere per ogni altro posto. `null` vuol dire "non
gioca" (spettatore, o master che non gioca), e `canSee` lo tratta come tale.

## `GamePlayService`: una sottofase per richiesta

`POST /game/actions/{publicId}` è l'unico punto in cui la partita avanza. Il master invia **una
sottofase alla volta** (la notte, il voto, un ballottaggio, il post-rogo), e il service fa sempre lo
stesso giro:

1. carica la partita (`GameNotFoundException` se non c'è; `GameEndedException` se è finita);
2. costruisce il `Table` del motore: posti (con morti), log delle azioni (`PastAction`) e impostazioni;
3. chiama il motore secondo `Game.subphase`:
   - `NIGHT` → `NightResolver.resolve(table, actions)`;
   - `VOTE`, `BALLOT_1`, `BALLOT_2` → `DayResolver.vote(...)`;
   - `EXTRA` → `DayResolver.plague(...)` (richiesta di sola peste) o `DayResolver.revenge(...)` (chiusura del giorno).
4. salva le azioni (con il bersaglio, il bloccato, il `LAST_CHANCE` automatico) e le morti;
5. controlla la vittoria con `VictoryChecker` e, se la partita finisce, la chiude;
6. avanza `Game.subphase` alla sottofase successiva (o al giorno dopo);
7. pubblica un `GameUpdatedEvent`.

**Perché tutto in una transazione.** Se il motore rifiuta la richiesta (`InvalidActionException`,
400), il metodo esce con un'eccezione e Spring fa **rollback**: non resta scritto nulla, né azioni
né morti. Il vecchio codice scriveva con connessioni separate e poteva lasciare dati a metà (una
notte salvata e le morti no). Qui il motore valida **tutto** prima di applicare, e la transazione
garantisce che l'eventuale errore lasci il database com'era.

**I candidati del ballottaggio non si salvano.** Quando il voto finisce in pareggio, i candidati del
ballottaggio si **ricalcolano** dai voti salvati con `DayResolver.nextCandidates` (non con `vote`: i
voti si contano come sono stati dati, senza rivalidarli, perché nel frattempo qualcuno può essere
morto per la peste). Non serve una colonna in più.

**Il votato invece si salva** in `Game.eliminatedSeat`. Dopo un sorteggio (`BALLOT_2`, regola 13) il
risultato dipende dal `Random` e non si può ricalcolare: va memorizzato, altrimenti la sottofase
`EXTRA` non saprebbe chi è stato mandato al rogo.

**`GameUpdatedEvent`.** Il service lo pubblica con `ApplicationEventPublisher`, lo stesso meccanismo
degli eventi di login di `AuthEventsLogger` (vedi `security/README.md`). Per ora nessuno lo ascolta:
lo farà il WebSocket dello step 6, con un listener che manda `#update` ai client. La logica di gioco
non cambia. Attenzione: un `@EventListener` normale parte **subito**, dentro la transazione; se poi il
commit fallisse, il listener avrebbe già agito. Per il WebSocket conviene `@TransactionalEventListener`,
che parte solo dopo il commit: la scelta si fa allo step 6.

**`MASTER_FREE` per ora è rifiutato** da questo endpoint (400): con quella impostazione i giocatori
mandano le azioni da soli, e serve lo step 5c.

## La peste di giorno e `options()`

La peste può arrivare **durante il giorno**, in VOTE, BALLOT_1 o BALLOT_2. Il master la invia in
una richiesta **sua**, con solo `actions`, e i voti in un'altra richiesta. Se una richiesta ha
entrambe le liste piene, è un 400: "Send the plague and the votes in separate requests".

Perché due richieste separate: l'ordine reale è chiaro. Prima muore l'unto (il master lo dichiara),
poi si vota fra i vivi. Mettere tutto nella stessa richiesta mescolerebbe due momenti del giorno e
renderebbe ambiguo chi era vivo quando si votava. Con la richiesta separata, la sottofase non cambia:
la peste uccide e basta, il voto arriva dopo.

`dayPlague` fa questo: valida la peste con `DayResolver.plague`, salva le azioni, scrive le morti, controlla
la vittoria. Poi, solo nei ballottaggi:
- se resta **un** candidato vivo, è lui il votato e va al rogo **in questa stessa richiesta** (vedi sotto);
- se non ne resta **nessuno**, il giorno finisce (`endDay`, notte del round successivo);
- altrimenti i candidati restanti continuano il ballottaggio.

## Il giorno: rogo subito, vittoria subito, EXTRA (regola 51)

Ogni morte del giorno è **istantanea**, e la vittoria si controlla subito dopo:
- **Il rogo** avviene nella richiesta che decide il votato: il voto che lo elegge (`vote`) o la peste che lascia
  un solo candidato (`dayPlague`). `stake` restituisce il rogo; il carpentiere si salva (`LAST_CHANCE`) o muore.
  Il rogo è salvato in sottofase `EXTRA`, e la vittoria si controlla con il votato se è davvero morto (giullare).
  Le morti di peste della stessa richiesta compaiono nella risposta insieme a quelle del rogo.
- **Con il master, EXTRA si salta** se dopo il rogo non c'è nulla da fare (`GameSteps.stake`): se la partita non è
  finita e `ActionOptions.of(..., EXTRA, ...)` è vuoto (il votato non è un Sam morto, nessun unto vivo da
  segnalare), si chiama `endDay` e la risposta del rogo è già la notte successiva (`round + 1`, `NIGHT`). Il
  tavolo è ricaricato (`reload`) per vedere le morti appena scritte. `closeDay` non cambia.
- **EXTRA** (quando resta aperta) aspetta la richiesta del master. Una richiesta **di sola peste** è istantanea: gli
  unti muoiono, la vittoria si controlla, e la sottofase resta EXTRA. Una richiesta **con la vendetta di Sam, o
  vuota**, chiude il giorno: la vendetta si applica, la vittoria si controlla, poi `endDay`. Peste e vendetta
  insieme sono un 400.
- Con MASTER_FREE, `MasterFreeService.closeIfNoRevenge` non deve chiudere nulla se `stake` ha già chiuso il giorno:
  controlla la sottofase (non più EXTRA) e restituisce la risposta invariata.

La peste in EXTRA usa la sottofase EXTRA nel log, quindi `PREVIOUS_SUBPHASE` la annulla con il rogo.

**Gli unti rigiocano la catena.** `anointedToday` ricalcola la catena nell'ordine dello storico: il rogo
avviene dopo le pesti di voto, e il votato era vivo quando queste sono successe. Per questo ogni `Seat`
porta anche la sottofase della morte (`deathSubphase`), presa da `GameTables`. Vedi `engine/README.md`.

**Regola 45: la vittoria del mattino vede la notte.** Dopo aver salvato la notte, `night` rilegge il log
(`reload`): il controllo della vittoria deve contare le azioni appena salvate. Un dorky che indica l'unico
lupo stanotte è già nel branco per il controllo di stamattina.

`options(publicId)` è la lettura che dice al frontend cosa mandare adesso: le stesse regole di `play`
(404, `MASTER_FREE`), ma con una transazione **`readOnly`**. Non scrive nulla, quindi Hibernate può
saltare il controllo dei cambiamenti e il database può trattarla come sola lettura. Una partita finita
dà una lista vuota invece del 409, perché la domanda "cosa posso mandare?" ha una risposta valida
anche quando la risposta è "niente".

## Timer: `GameTimer` (il backend non fa scadere niente)

`Game.deadline` è quando scade la sottofase in corso; `null` = nessun timer. Il backend **non fa
scadere nulla da solo**: non c'è un job che guarda l'orologio. Il frontend del master fa il conto alla
rovescia e, a tempo scaduto, manda lui il comando (`TIMER_EXPIRE`, o un `PREVIOUS_*`). Perché: un timer
lato server obbligherebbe a decidere cosa succede a scadenza (la notte passa? il voto va a caso?), e nelle
partite con master quella scelta spetta al master. Il backend tiene solo la scadenza.

`GameTimer` (package-private, solo `static`) ha tre metodi:
- `restart`: nuova sottofase → scadenza = ora + `timerMinutes`. Niente timer se la partita non ne ha, è
  finita, o siamo in `EXTRA` (il dopo-rogo non ha tempo).
- `extend`: aggiunge minuti alla scadenza se è ancora nel futuro, altrimenti parte da adesso. Così la
  proroga funziona anche dopo la scadenza.
- `expire`: scadenza = adesso.

`GamePlayService.play` riavvia il timer solo se cambiano round o sottofase, o se la partita finisce: una
peste durante il voto non lo riavvia. Il WebSocket (step 6) manderà un aggiornamento solo quando la
scadenza cambia, non a ogni secondo: il conto alla rovescia è locale al frontend.

## Scritture concorrenti sulla stessa partita: il lock

Ogni scrittura su una partita in corso (`GamePlayService.play` e `GameCommandService.command`, che copre anche il timer e il TIMEOUT) parte con `GameTables.findForUpdate`: il lock pessimistico sulla riga della partita (spiegato in `repository/README.md`). Così due conferme arrivate insieme si eseguono una dopo l'altra, e la seconda vede la notte aggiornata dalla prima. Le letture (`options`, `log`, insight, GET) restano senza lock. Il test è `MasterFreeConcurrencyFlowTest`: sei conferme e poi sei voti inviati nello stesso istante, senza `@Transactional`.

## Comandi del master: `GameCommandService`

`POST /game/status/{publicId}` (solo master) esegue un comando fuori dai passi di gioco. Ogni comando
riuscito pubblica un `GameUpdatedEvent`. Su una partita **finita** si accettano solo i due
`PREVIOUS_*`, che la riaprono: gli altri comandi danno 409.

- `END_GAME`: pareggio (`DRAW`), subito, qualunque sia la sottofase.
- `SKIP_DAY`: solo nel giorno del round 1, nel voto, e solo se in quel voto non è ancora registrato
  nulla. Va al round 2, notte.
- `TIMER_EXTEND` (minuti obbligatori, 400 senza timer), `TIMER_EXPIRE` (400 senza timer).

### Riavvolgere: il "punto" e la regola

Un **punto** è una coppia (round, sottofase). I punti si ordinano per round e poi per sottofase
(NIGHT < VOTE < BALLOT_1 < BALLOT_2 < EXTRA), quindi la notte di un round viene prima del suo giorno.
Un punto "ha qualcosa" se c'è un'azione con quel round e quella sottofase, o un posto morto in quel punto.

- `PREVIOUS_SUBPHASE`: il bersaglio è l'ultimo punto, non dopo quello attuale, che ha qualcosa, **EXTRA
  escluso**. Se nella sottofase attuale è già successo qualcosa, la si rifà; altrimenti si torna a quella
  prima.
- `PREVIOUS_PHASE`: la stessa regola, sulle fasi. Il bersaglio è l'inizio della fase trovata: (round,
  NIGHT) o (round, VOTE).
- Nessun bersaglio: 400 "Nothing to undo".

I bersagli sono i punti con qualcosa registrato (`pointsWithRows`) più l'inizio di ogni fase già passata
(`rewindPoints`: notte e voto dei round precedenti, e la notte di oggi se il giorno è in corso). Serve al
giorno saltato con `SKIP_DAY`: non registra nulla, ma è una fase passata a cui tornare, quindi da una
notte del round 2 senza azioni `PREVIOUS_PHASE` va al voto del round 1 e non alla notte del round 1.

Perché EXTRA non è mai un bersaglio: il votato dell'EXTRA può venire dal sorteggio del secondo
ballottaggio (`Random`), e non si può rigiocare allo stesso modo. Si rifà quindi il voto. Perché "ha
qualcosa" e non "è la sottofase precedente": una sottofase senza azioni e senza morti non ha lasciato
niente da annullare, e il punto giusto è l'ultimo in cui la partita ha davvero fatto un passo.

Il rewind applica quattro cose: cancella le azioni dal bersaglio in poi (`GameActionRepository.deleteFrom`),
azzera le morti dal bersaglio in poi, rimette round, fase e sottofase, e riapre la partita (`endedAt` e
`winner` a `null`) prima di riavviare il timer. I candidati del ballottaggio non si salvano: si
ricalcolano dai voti rimasti, come già fa `GamePlayService`.

## Classi

- `GamePlayService` — `POST /game/actions/{publicId}` e `GET` (le opzioni): carica la partita, chiama il
  motore secondo la sottofase, salva il risultato, controlla la vittoria, avanza la sottofase, pubblica
  l'evento. Gestisce anche la peste di giorno (`dayPlague`).
- `GameUpdatedEvent` — `record` con `publicId` della partita, pubblicato a ogni cambio di stato
  (azione, sottofase, fine partita). Nessun listener per ora.
- `AuthService` — registrazione (controlla lo username, email generata dallo username, salva l'hash BCrypt) e lettura della
  sessione (utente + publicId della partita di cui è master, se c'è).
- `UserService` — profilo proprio e degli altri, modifica (username, con l'email che lo segue, password), cancellazione
  (soft delete con email liberata), ricerca.
- `FriendService` — lista (con partite in comune), aggiunta e rimozione degli amici.
- `RoleService` — tutti i `Role` raggruppati per `RoleType` in un `EnumMap` (mappa ottimizzata
  per chiavi enum, ordinata come l'enum). Tutti i tipi sono presenti anche se vuoti, così il
  frontend non deve gestire chiavi mancanti. Dipende solo dal mapper: nessun repository.
- `GameService` — creazione della partita: controlli delle regole, distribuzione dei ruoli
  (mazzo mescolato, `LARGER_ROLE_NUMBER`), `publicId`, salvataggio. Lettura delle partite del giocatore (`list`, `GET /game/list`: array, dalla più recente, max 50)
  e della partita per `publicId`, con i mapper.
- `DeckService` — salvataggio, modifica, lista e cancellazione dei mazzi salvati: regole sui ruoli
  e sulle carte (stesso `GameService.cards`), nome unico per utente.
- `RoleVisibility` — regole di visibilità dei ruoli: chi può vedere il ruolo di chi, in una
  partita. Solo metodi `static`, niente bean: non ha dipendenze.
- `GameViewService` — letture della partita: stato, posti (con i ruoli visibili a chi chiama),
  configurazione, bacheca delle partite in corso. Separato da `GameService`, che le crea.
- `GameTimer` — la scadenza della sottofase (`restart`, `extend`, `expire`). Non fa scadere nulla.
- `GameCommandService` — i comandi del master (`POST /game/status/{publicId}`) e il rewind a un punto.
- `GameTables.playable` — controllo condiviso dai passi di gioco e dai comandi: 404 se manca, 400 in partita senza master.

## MASTER_FREE: `GameSteps`, `MasterFreeService`, `GamePlayService`

**Peste di notte.** `options` mostra la `PLAGUE` a tutti i vivi (segnalazione) solo di giorno e in EXTRA. Di notte è l'unzione dello spargitore: solo lui la riceve, e può ungere se stesso. Per lo stesso motivo `plagueReports` di notte è sempre vuoto: la riga `PLAGUE` in sospeso è l'unzione, non una segnalazione, e contarla rivelerebbe a tutti chi è stato unto.

I passi del gioco (notte, voto, rogo, peste, EXTRA, chiusura del giorno) stanno in `GameSteps`, un
`@Component` senza transazione proprio: lo usano sia il master (`GamePlayService`) sia MASTER_FREE
(`MasterFreeService`). Così la regola c'è una volta sola. `GamePlayService.play` smista: partita con
master → passi del master; MASTER_FREE → `MasterFreeService.play`.

**Il branco in diretta.** `MasterFreeService.packTonight(game)` dà il branco vivo di una notte MASTER_FREE
(username per id giocatore), e mappa vuota in ogni altro momento. Il `GameSocketHandler` lo usa per decidere a chi
inoltrare la bozza del branco (il socket non conosce il branco da solo). È `readOnly`: legge solo.

**Bozze e conferme.** In MASTER_FREE una POST è una conferma: resta in `pending_action` e non cambia il
gioco finché il passo non è completo. Fuori dal branco è definitiva (un secondo invio: 409). Nel
branco chi attacca può cambiare idea: ogni membro vivo sostituisce la sua conferma precedente.

**Conteggio delle conferme (`confirmed` / `confirmTotal`).** In MASTER_FREE `GET /game/actions` dice quanti hanno
confermato il passo in corso sul totale atteso: di notte tutti i vivi, in voto/ballottaggio i votanti, in EXTRA nulla
(`0`/`0`). Lo calcolano `expectedSeats` e `hasConfirmed` dalle righe di `pending_action`: non si salva nulla in più.
Se attacca un solo lupo, la sua conferma vale per tutto il branco.

**Attacco collettivo (`collectiveMaul`, `collectiveActors`).** Se nel **mazzo** pubblico (`Game.deck`) non ci sono
illusionista né kamikaze, il `MAUL` non ha bisogno di un lupo scelto: `collectiveActors` sostituisce l'attaccante di
ogni `MAUL` con il primo lupo vivo per posto che può attaccare, prima di qualunque validazione o confronto. Così il
master e MASTER_FREE usano la stessa regola e le righe salvate hanno un attore tecnico (una sola riga per attacco).
Il mazzo, e non i ruoli vivi o distribuiti: altrimenti i lupi saprebbero chi è morto. Se nessun lupo può attaccare la
lista resta com'è e la validazione la rifiuta.

**Chi decide l'attacco (`attackerDecides`).** Di norma il lupo che attacca decide da solo: il branco sceglie in diretta
chi attacca (bozze), poi solo lui conferma attaccante e vittima; gli altri lupi non confermano mai (`confirmPack`: un
`actor` diverso da sé è 400, un secondo attacco mentre ce n'è uno è 409). Il branco intero conferma la vittima solo
quando l'attacco è collettivo: mazzo senza illusionista e kamikaze, più di un lupo che può attaccare, nessun esploratore
o berserker. Il mazzo, e non i ruoli vivi, decide anche qui. Con il timer conta una conferma dell'attaccante.

**Accordo del branco.** Se il branco può attaccare, con `attackerDecides` basta la conferma di un attacco (`packAgreed`):
il lupo che attacca. Nel branco intero (`attackerDecides` falso) la notte si risolve solo quando **tutti** i membri
vivi (cucciolo compreso) hanno mandato la stessa coppia (tipo, attaccante, vittima). Il confronto usa
un insieme di stringhe per membro (`shapeOf`), così l'ordine delle righe non conta. Il controllo di
"può attaccare" è `NightResolver.packMayAttack`, la validazione di ogni azione è `NightResolver.checkAction`:
le regole restano nel motore.

**Chiusura delle sottofasi.**
- NIGHT: ogni vivo fuori dal branco ha confermato (la sua azione, o `SLEEP` se non ha poteri), e il branco è d'accordo.
  Allora `GameSteps.night(..., complete=true)`, cioè lo stesso codice del master.
- VOTE / BALLOT: quando hanno votato tutti i votanti (`DayResolver.voters`). Solo i voti dei votanti
  attuali contano: un votante morto durante un ballottaggio non vota più.
- EXTRA: Sam (morto, votato) manda `REVENGE` o una richiesta vuota, e il giorno si chiude. Finché Sam aspetta,
  anche i vivi possono segnalare l'unto (vedi sotto): la sottofase resta EXTRA. Segnalazione e `REVENGE`
  nella stessa richiesta: 400.
- Dopo il rogo, se il votato non è un Sam morto e nessun unto è vivo da segnalare, il giorno si chiude subito nella
  stessa risposta (regola 51: EXTRA si salta).
- Quando la sottofase cambia (o la partita finisce) le conferme in sospeso si cancellano.

**Timer scaduto (`TIMEOUT`).** Il backend non ha un job che scade alle deadline: al `TIMEOUT` controlla
che la scadenza sia passata (altrimenti 400, senza timer 400). Di notte risolve con le conferme
arrivate (il branco senza accordo non attacca); di giorno ogni votante senza voto vota a caso tra i
bersagli validi. Nelle partite con master il `TIMEOUT` è 400: lo manda il master.

**Unto che parla.** Ogni giocatore vivo può segnalare l'unto (`PLAGUE`, `actor` = sé). Più della metà
dei vivi segnala lo stesso unto → la peste si applica come con il master, con l'untore (anche morto)
come attore. Le segnalazioni di quell'unto si cancellano. L'unto non può segnalare se stesso (400). In EXTRA
la segnalazione passa da `GameSteps.plagueAfterStake` (la sottofase resta EXTRA), non da `dayPlague`.
**Voti dopo una morte per peste.** I voti in attesa stanno in `pending_action` e si ricontrollano tutti insieme
quando arriva l'ultimo. Se l'unto muore e la sottofase continua, `voteAfterDeath` cancella i voti verso di lui: chi
li aveva dati vota di nuovo (niente 409), gli altri voti restano. Senza questa pulizia l'ultimo voto (e anche il
`TIMEOUT`) falliva con 400 "Seat X cannot vote for Y" e la partita restava ferma. Poi, se al ballottaggio il morto era
l'ultimo votante mancante, i voti si contano nella stessa richiesta: nessun altro voto arriverebbe a farlo.
Alternativa scartata: ignorare il voto verso il morto, perché introdurrebbe l'astensione.

Conta solo chi è vivo: le segnalazioni di un giocatore morto (il suo voto sull'unto) non valgono più, sia per la soglia sia per `plagueReports` (`plagueReports` filtra i mittenti vivi, come `confirmReport`).

**Nessuna fuga di informazioni.** Ogni risposta di MASTER_FREE passa da `withoutPrivate`: `insights` e
`toldBlocked` sono sempre vuoti, anche a chi chiude la notte. Le risposte private si leggono con
`GET /game/insights/{id}`.

**`SLEEP`: tutti confermano ogni notte.** Un vivo senza poteri notturni (fuori dal branco) manda `SLEEP`
(`actor` = sé, nessun bersaglio): così la notte non rivela chi ha poteri e si chiude quando tutti hanno
confermato. `SLEEP` è solo una riga di `pending_action`: `nightActions` la filtra, il motore non la vede. Da
un seduto con poteri, da un morto o da un membro del branco che può attaccare: 400 (il cucciolo solo la prima notte, che non può attaccare, dorme come gli altri); due volte: 409. `GET /game/actions` offre
al seduto senza poteri una sola voce `SLEEP` (required, senza bersagli).

**Scelte non scritte nella sezione 3** (vedi anche `docs/expected-behavior.md`, sezione 6): `GET /game/actions` in MASTER_FREE mostra anche i voti già
dati (la scelta resta offerta, il 409 avvisa).

## Statistiche e log (`StatisticService`, `GameViewService.log`)

**Log della partita.** `GameViewService.log` restituisce le righe in ordine di replay (round, poi inserimento).
La tabella (`GameTables.of`) si costruisce sempre, anche per il master: serve a `actors`. Una riga `MAUL` di un attacco
collettivo elenca il branco vivo di quella notte (`Table.packAt(round)`), le altre righe il solo attore; con l'attore
nascosto la lista è vuota. La visibilità delle righe non cambia.
Il master (partita con master) e chiunque a partita finita vedono tutto, anche `blocked` e `seenWolf`. Gli altri
vedono le righe di giorno (il giorno la peste non mostra l'untore, `actor` null), le notti solo se sono
dell'attore stesso o di entrambi nel branco (`RoleVisibility.seesNightAction`); `blocked` e `seenWolf` sono sempre
null. Un passante (anonimo) vede solo il giorno, più l'unzione di notte a notte chiusa.
L'unzione (`PLAGUE` di notte non bloccata, `isAnointing`) è pubblica solo con `nightClosed` = true (`log`): a notte
chiusa la vede chiunque, con `actor` null (anche per lo spargitore, che la vede con sé); la bozza (`draftLog`,
`nightClosed` = false) non la rivela. Una unzione bloccata non è pubblica.
`visibleLog` è il filtro condiviso: `log` lo usa con le righe salvate, `draftLog` con la bozza del master (righe non
salvate, passate dal socket a ogni sessione). Così una freccia in diretta è visibile esattamente come nel log.

**Statistiche (`StatisticService`).** `logs` e `statistic` leggono solo le partite finite a cui il giocatore ha un
posto: una partita in corso rivelerebbe il ruolo. `statistic` raggruppa quelle partite per ruolo (in ordine di
enum), e conta le partite da master con `countMastered` (esclusa MASTER_FREE, dove il master gioca).

## Ruoli nuovi: segni, log e conferme multiple

- **`MarkService`** calcola i segni dei ruoli (incantato, bersaglio del boia, puntato, punto dell'avvoltoio, invitato)
  dal `Table` (seat + log) a ogni lettura, in sola lettura. Non li salva: perché il log è già la fonte della verità, e
  un rewind (`PREVIOUS_PHASE`) li cancella senza una riga in più. Il boia è l'unico segno che non viene dal log: c'è dall'inizio
  della partita (il bersaglio è scelto allora), quindi un rewind non lo toglie.
- **Log (`GameViewService.entry`)**: `landedOn` solo per il master e a fine partita; `outcome` a chi vede l'azione;
  `seen` (WATCH = chi è andato dal sorvegliato, TRACK = dove è andato il pedinato) con la stessa visibilità, calcolato
  sulle notti chiuse del log intero con `Visits` (non sulle righe visibili al viewer). Una peste di notte caduta altrove
  mostra il bersaglio reale a chi non vede tutto.
- **MASTER_FREE, più bersagli (`MasterFreeService.confirmOwn`)**: un'azione può essere più righe dello stesso attore
  (SWAP, CHARM). Il numero si controlla con `NightResolver.checkCount` prima di salvare: un numero sbagliato è un 400
  e non salva nulla. Una sola conferma per notte (409 alla seconda).
