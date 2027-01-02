# `model/` — entity JPA (le tabelle)

Ogni classe `@Entity` corrisponde a una tabella, ogni campo a una colonna. Con
`spring.jpa.hibernate.ddl-auto=update` è **Hibernate a creare le tabelle** da queste classi
all'avvio: lo schema del database nasce da qui. I ruoli del gioco non sono righe di una tabella
ma un `enum` Java (`Role`): nessun dato iniziale da caricare.

## Cos'è JPA (e Hibernate, e Spring Data)

**JPA** (Jakarta Persistence API) è lo standard Java per mappare classi su tabelle (ORM,
Object-Relational Mapping). È solo una specifica: annotazioni e interfacce.

| Strato | Cosa fa | Dove lo vedi |
|---|---|---|
| **JPA** | definisce le annotazioni che legano classe e tabella | `@Entity`, `@Id`, `@Column`, `@ManyToOne` |
| **Hibernate** | l'implementazione: esegue l'SQL, trasforma righe in oggetti, crea le tabelle (`ddl-auto`) | non lo vedi, lavora sotto |
| **Spring Data JPA** | implementa da solo le interfacce dei repository | `extends JpaRepository`, `findByType...` |

Rispetto a JDBC a mano (`PreparedStatement`, `ResultSet`, `rs.getString("name")`, chiudere le
connessioni) non scrivi più SQL ripetitivo né la copia colonna → campo; le relazioni diventano
campi Java (`player.getGame()` invece di una JOIN). Attenzione a: lazy loading fuori dalla
transazione (errore) e query N+1 (vedi `repository/README.md`).

## Cos'è Lombok

Una libreria che **genera codice ripetitivo durante la compilazione**: scrivi l'annotazione e
Lombok aggiunge i metodi nel `.class` (nel sorgente non li vedi, ma esistono).

| Annotazione | Genera |
|---|---|
| `@Getter` / `@Setter` | `getX()` / `setX()` per ogni campo |
| `@NoArgsConstructor` / `@AllArgsConstructor` | costruttore vuoto / con tutti i campi |
| `@Builder` | `Player.builder().username("wolf").email("w@x.it").build()` |
| `@RequiredArgsConstructor` | costruttore con i campi `final` (usato per la dependency injection nei bean) |
| `@Data` | getter + setter + `equals` + `hashCode` + `toString` |
| `@Slf4j` | un campo `log` per i log |

Prezzo: è "magia" a compile-time, serve l'annotation processor nel `pom.xml`
(`maven-compiler-plugin` → `annotationProcessorPaths`) e il plugin in IntelliJ. I DTO non lo
usano perché i `record` Java fanno già lo stesso per classi immutabili; le entity sì, perché JPA
le vuole modificabili e con costruttore vuoto.

## Bean?

**No.** Le entity sono dati, non servizi: le crea Hibernate quando legge una riga, o tu con il
builder quando ne salvi una nuova. Non si iniettano e non contengono dipendenze.

## Annotazioni JPA

| Annotazione | Significato |
|---|---|
| `@Entity` | la classe è una tabella gestita da Hibernate |
| `@Table(name = "game_player")` | nome della tabella (default: nome della classe) |
| `@Id` | chiave primaria |
| `@GeneratedValue` / `@UuidGenerator` | chiave generata automaticamente (UUID v7, vedi sotto) |
| `@Column(nullable = false, length = 20, unique = true)` | vincoli della colonna; nome colonna dedotto: `withWhoWins` → `with_who_wins` |
| `@Enumerated(EnumType.STRING)` | salva un `enum` come testo |
| `@ManyToOne(fetch = FetchType.LAZY)` + `@JoinColumn(name = "game_id")` | chiave esterna verso un'altra entity |
| `@OneToMany(mappedBy = "game")` | lato inverso: la lista di entity che puntano a questa |
| `@CreationTimestamp` / `@UpdateTimestamp` | (Hibernate) data di creazione / ultima modifica automatica |

## Annotazioni Lombok

`@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor`.
- `@NoArgsConstructor` è **obbligatorio** per JPA: Hibernate crea l'oggetto vuoto e poi lo riempie.
- `@Builder` richiede `@AllArgsConstructor`.
- Niente `@Data` sulle entity: genera `equals`/`hashCode`/`toString` su tutti i campi, che con le
  relazioni lazy scatenano query nascoste o ricorsioni infinite (A.toString → B.toString → A...).

## Regole

- Le entity **non escono dal service**: al controller arrivano DTO (via `mappers/`). Così il
  JSON non cambia se cambia la tabella, e non si espongono campi interni (es. password).
- Relazioni sempre `LAZY` di default; si caricano quando servono con `JOIN FETCH` nel repository.

## Enum invece di numeri

Il vecchio backend salvava i "tipi" come numeri (`type = 1` voleva dire "cattivo", `-1` master) e
ogni pezzo di codice doveva ricordarsi il significato. Ora sono `enum` Java:

```java
public enum RoleType { GOOD, EVIL, VICTORY_STEALER, NEUTRAL }

@Enumerated(EnumType.STRING)
private RoleType type;
```

- Il compilatore impedisce valori sbagliati (`type = 7` non esiste più) e l'IDE completa i nomi.
- `@Enumerated(EnumType.STRING)` salva il **nome** della costante (`'GOOD'`) in una colonna di
  testo; Jackson lo scrive uguale nel JSON (`"type": "GOOD"`). La costante **è** il valore: non
  serve un campo numerico o testuale dentro l'enum come nel vecchio `RoleType(1, "evil")`.
- Mai `EnumType.ORDINAL` (il default!): salva la posizione (0, 1, 2...), e se un giorno inserisci
  una costante in mezzo tutti i dati già salvati cambiano significato.
- "Nessun valore" si esprime con `null`, non con una costante finta: `Game.winner = null` vuol
  dire "partita in corso", al posto del vecchio `NOT_FINISH(-1)`; `Game.endedAt = null` vuol dire
  lo stesso.
- Con `ddl-auto` Hibernate aggiunge un vincolo `CHECK (type IN ('GOOD', 'EVIL', ...))` sulla
  colonna, ma **non lo aggiorna** se poi aggiungi una costante: l'insert fallisce. Da noi basta
  resettare il database; in FinanceWebApp (dove il DB non si può resettare) si usa un
  `AttributeConverter` proprio per evitare questo vincolo (`JobFrequencyConverter`).
- Gli enum stanno in `model/` perché sono valori delle entity; un enum usato da una sola entity
  può anche stare dentro la classe (`Role.Type`), come fa FinanceWebApp. Questi li teniamo in file
  propri perché li usano più entity.

## Relazioni

Le relazioni tra tabelle si dichiarano nelle entity con poche annotazioni. Gli esempi sono quelli
del progetto.

**`@ManyToOne`: il lato "proprietario", con la colonna di chiave esterna.**
`GamePlayer` ha `game` e `player`, quindi la tabella `game_player` ha le colonne `game_id` e
`player_id` con il vincolo `FOREIGN KEY`. `@JoinColumn(name = "game_id")` dà il nome della colonna.
Molte righe possono puntare alla stessa riga: molti `GamePlayer` per un solo `Game`.
In Java però il campo è l'oggetto `Game`, non un `UUID`: `gamePlayer.getGame().getRound()` invece
di una JOIN a mano.

```java
@ManyToOne(fetch = FetchType.LAZY, optional = false)
@JoinColumn(name = "game_id")
private Game game;
```

`fetch = LAZY`: il default di `@ManyToOne` è `EAGER` (leggi un `GamePlayer` e Hibernate carica
subito la `Game`, e poi il suo `master`: una catena di query inutili). Con `LAZY` al posto della
`Game` c'è un **proxy**, un segnaposto che conosce solo l'id: la query parte la prima volta che
chiedi un dato vero (`getGame().getRound()`). `getGame().getId()` non fa query, l'id è già nella
colonna. Il prezzo: il proxy si carica solo **dentro una transazione**; toccato dopo (es. nel
controller, con `open-in-view=false`) lancia `LazyInitializationException`. Per questo il service
è `@Transactional` e restituisce DTO già costruiti dal mapper.

`optional = false` dice che la relazione è obbligatoria: la colonna diventa `NOT NULL`, Hibernate
controlla già in Java che il campo non sia `null` prima di mandare l'SQL, e caricando i dati può
usare una `INNER JOIN` invece di una `LEFT JOIN`. Il contrario: `GameAction.target` è
`optional = true` perché un'azione può non avere bersaglio (`target_id` nullable).

**`@OneToMany(mappedBy)`: il lato "inverso", senza colonna.**
`Game.players` è la lista dei giocatori, ma la colonna `game_id` sta in `GamePlayer`.
`mappedBy = "game"` dice "la relazione è gestita dal campo `game` dell'altra classe": non crea
tabelle né colonne, serve solo per leggere la lista. Per cambiare la partita di un giocatore si
modifica `GamePlayer.game`, non la lista.

```java
@OneToMany(mappedBy = "game")
@OrderBy("seat")   // la lista arriva ordinata dal database
private List<GamePlayer> players = new ArrayList<>();
```

**`@ElementCollection`: una collezione di valori, non di entity.**
Le impostazioni di una partita (`Game.settings`) sono un `Set<GameSetting>`: un enum non è
un'entity, non ha id né ciclo di vita. Hibernate crea una tabella di appoggio, `game_setting`
(`game_id`, `setting`), con una riga per impostazione attiva. Presente nel set = attiva.

**`@OnDelete(action = CASCADE)`: il database cancella le righe figlie.**
Quando cancelli una `Game`, il database cancella da solo le sue `GamePlayer` (`ON DELETE
CASCADE` nel `FOREIGN KEY`). È un'istruzione per il database, una sola `DELETE`.
L'alternativa JPA è `cascade = CascadeType.REMOVE` sulla relazione: Hibernate carica e cancella
le figlie **una per una** dal codice Java (più lento, ma fa eseguire i callback JPA su ogni
figlia). Noi usiamo quella del database perché le cancellazioni sono rare e semplici.

**`@Check`, `@UniqueConstraint`, `@Index`: vincoli e indici.**
- `@UniqueConstraint(columnNames = {"game_id", "player_id"})` in `game_player`: un giocatore
  non può essere due volte nella stessa partita. È il vincolo `UNIQUE` del database, quindi vale
  anche se il codice sbaglia.
- `@Check(constraints = "player_id <> friend_id")` in `Friendship`: `CHECK` del database. Nessuno
  può seguire se stesso. Il vincolo non è sull'intera tabella ma su una riga: si scrive sulla classe.
- `@Check` (annotazione di Hibernate) aggiunge un vincolo `CHECK` alla tabella: una regola che il
  **database** controlla a ogni `INSERT`/`UPDATE`, rifiutando la riga se è falsa. Hibernate la
  scrive nel `CREATE TABLE`. In `Game`:
  `@Check(constraints = "(ended_at IS NULL) = (winner IS NULL)")` → `CHECK ((ended_at IS NULL) = (winner IS NULL))`.
  `ended_at IS NULL` e `winner IS NULL` sono due booleani; `=` li confronta. È vera se sono **tutti
  e due nulli o tutti e due valorizzati**:

  | `endedAt` | `winner` | Risultato |
  |---|---|---|
  | null | null | ✅ partita in corso |
  | 21:30 | `WOLVES` | ✅ partita finita |
  | 21:30 | null | ❌ finita senza risultato |
  | null | `WOLVES` | ❌ vincitore ma non finita |

  Perché: "finita" e "ha un risultato" sono la stessa informazione su due colonne; il vincolo
  impedisce che diventino incoerenti (es. il service imposta `endedAt` e dimentica `winner`: il
  salvataggio fallisce con `DataIntegrityViolationException`). Il service rispetta comunque la
  regola: il vincolo è l'ultima difesa contro i bug. Si usa `IS NULL` e non `= NULL` perché in SQL
  `= NULL` non è mai vero né falso (è "sconosciuto"), mentre `IS NULL` dà sempre `true` o `false`.
- `@Index(columnList = "game_id, round, phase")` in `game_action`: un indice per le query "tutte
  le azioni di questo round". Un indice accelera le letture ma rallenta le scritture: si mette
  dove si legge spesso per una colonna.

I test dei vincoli sono in `repository/GameRepositoryTest` (un `save` che viola il vincolo lancia
`DataIntegrityViolationException`).

**`@UuidGenerator(style = VERSION_7)`: l'id lo genera Java, non il database.**
Un UUID v7 contiene il tempo di creazione nei primi bit: gli id nuovi finiscono in fondo all'indice
invece che in posti casuali, come succede con UUID v4. Il database non deve generare l'id, quindi
Hibernate lo sa **prima** dell'`INSERT` (utile per usare l'id subito). Negli URL non rivela quanti
utenti o partite esistono (non è un contatore come 1, 2, 3...), ma rivela **quando** è stata
creata la riga: chi vede l'id può ricavarne la data e l'ora di creazione. Per partite e giocatori
va bene; per dati in cui anche l'ora di creazione è riservata servirebbe un UUID v4 (casuale).

**`@CreationTimestamp`: data impostata da Hibernate.** Sulla colonna `startedAt` (o
`registeredOn`) Hibernate scrive l'istante al momento dell'`INSERT`. `updatable = false` impedisce
di modificarla dopo.

**`@Builder.Default`: il valore iniziale con il builder.** Lombok `@Builder` ignora
l'inizializzazione del campo (`private int round = 1;`) e metterebbe `0`. Con `@Builder.Default`
il valore vale anche nel builder. Serve per `round`, `phase`, le liste e i set.

## Perché `Role` è un enum e non una tabella

Prima `role` era una tabella con i ruoli come dati. Ora `Role` è un `enum` Java con 20 costanti
(i ruoli giocabili; il master non è un ruolo). Motivi:

- Le regole del gioco fanno riferimento ai ruoli **nel codice** (`if (role == Role.WOLF)`). Con
  una tabella il codice dipende da righe che qualcuno può rinominare o cancellare: un
  `UPDATE role SET name = 'lupo'` rompe la logica senza che il compilatore se ne accorga.
- La lista cambia con le regole, cioè con il codice, non con i dati: a ogni modifica si fa un
  deploy comunque.
- Niente join per leggere un ruolo: `GamePlayer.role` è una colonna di testo (`'WOLF'`).
- `GET /api/rules/roles` legge direttamente `Role.values()`: nessun accesso al database.

Il prezzo: aggiungere un ruolo richiede una modifica al codice e un nuovo valore nel `CHECK` del
database (vedi sopra); è il compromesso accettato.

## Decisioni sul modello

- **Il master è `Game.master`, non un ruolo.** Il master non gioca, non vince e non ha una
  squadra: metterlo in `Role` avrebbe reso `Role` un enum con un'eccezione (il vecchio
  `RoleType.MASTER`, `withWhoWins = null`).
- **Cancellazione logica di `Player`** (`deletedAt`): l'account non si cancella, si marca. Le
  partite restano con il loro master e i loro giocatori (cancellare l'utente romperebbe la storia
  delle partite); un account con `deletedAt` valorizzato non può fare login.
- **Amicizia unidirezionale:** `Friendship` A→B non implica B→A. Chi segue non è per forza seguito
  (come su Twitter, non come un'amicizia Facebook). Un'amicizia reciproca sarebbero due righe.
- **Nessun `GAME_ROLES`:** non c'è una tabella con i ruoli ammessi per partita. Il numero massimo
  di ogni ruolo è in `Role.maxNumber`; il controllo di quante copie usare sarà nel service.
- **Impostazioni di partita come `@ElementCollection`** (`game_setting`), non come colonne booleane:
  se se ne aggiunge una nuova non si cambia lo schema. Nessuna è ancora implementata nella logica
  di gioco.
- **Valori delle fazioni come nel vecchio DB** (`WinFaction`: `FARMERS`, `WOLVES`, `HAMSTER`,
  `JESTER`, `DRAW`): stessi nomi e stesso significato della vecchia tabella, solo testo invece di
  numeri.
- **`null` invece di valori magici:** `deathRound`/`deathPhase`/`diedAt` a `null` = vivo;
  `winner`/`endedAt` a `null` = partita in corso. Il `CHECK` di `game_player` garantisce che le tre
  colonne della morte siano tutte `null` o tutte valorizzate.

## Callback del ciclo di vita: `@PrePersist` / `@PreUpdate`

```java
@PrePersist
@PreUpdate
void normalizeEmail() {
  if (email != null) email = email.toLowerCase(Locale.ROOT); // null solo per un account cancellato
}
```

Hibernate chiama il metodo appena prima dell'`INSERT` (`@PrePersist`) e dell'`UPDATE`
(`@PreUpdate`) di quella riga. Lo usiamo per salvare l'email sempre in minuscolo **in un solo
punto**, qualunque codice salvi il `Player`: oggi la registrazione, domani la modifica del profilo.
Così il vincolo `UNIQUE` su `email` diventa di fatto case-insensitive.

Alternative:
- **Nel service**: si scrive `toLowerCase` in ogni metodo che salva l'email. Funziona, ma va
  ricordato in ogni service presente e futuro; se ne dimentichi uno, nel database finiscono
  email con maiuscole.
- **Colonna `citext`** di Postgres: confronti case-insensitive dal database. Richiede l'estensione
  `citext` e un tipo di colonna che `ddl-auto` non genera da solo.
- **Indice `UNIQUE` su `lower(email)`**: stesso effetto sul vincolo, ma `ddl-auto` non crea indici
  funzionali: andrebbe in uno script SQL a mano.

Il callback non tocca lo username: lo mostriamo come l'utente lo ha digitato, quindi le sue
ricerche restano `IgnoreCase` (vedi `repository/README.md`).

### Perché `toLowerCase(Locale.ROOT)` e non `toLowerCase()`

`toLowerCase()` senza argomenti usa la **lingua di default della JVM**, presa dal sistema
operativo, e alcune lingue hanno regole diverse. Il caso classico è il turco: `I` minuscola
diventa `ı` (senza puntino), non `i`. Su un server in turco `"MARIO@INFO.IT".toLowerCase()`
dà `"marıo@ınfo.ıt"`, e quell'email non corrisponde più a quella salvata.

`Locale.ROOT` vuol dire "nessuna lingua": regole neutre, uguali su qualunque macchina. Regola:
- `Locale.ROOT` per i dati che il programma confronta (email, codici, chiavi);
- la lingua dell'utente solo per il testo da mostrare.

Lo stesso vale per `toUpperCase` e `String.format` con i numeri. Il secondo cambia il separatore
decimale: `3,5` in italiano, `3.5` in inglese.

## `Game.deck`: le carte scelte dal master

`Game.deck` è una `Map<Role, Integer>`: per ogni ruolo, quante carte il master ha scelto. È una
collezione di valori (come `settings`), non di entity: la mappa non ha id né ciclo di vita.

```java
@ElementCollection
@CollectionTable(name = "game_role", joinColumns = @JoinColumn(name = "game_id"))
@MapKeyEnumerated(EnumType.STRING)
@MapKeyColumn(name = "role", length = 20)
@Column(name = "cards", nullable = false)
private Map<Role, Integer> deck = new EnumMap<>(Role.class);
```

- `@ElementCollection` + `@CollectionTable`: crea la tabella `game_role` con colonne `game_id`,
  `role` e `cards`, una riga per ruolo. `joinColumns` dà il nome della colonna che punta alla partita.
- `@MapKeyEnumerated(EnumType.STRING)` + `@MapKeyColumn(name = "role")`: la **chiave** (il ruolo) è
  salvata come testo (`WOLF`), e la colonna si chiama `role`. Senza `STRING` Hibernate userebbe il
  numero d'ordine dell'enum, che cambierebbe se si inserisse un ruolo in mezzo.
- `@Column(name = "cards", nullable = false)`: il **valore** (il numero di carte) è la colonna `cards`.
- `EnumMap` come per `settings`: le chiavi sono enum, quindi la mappa resta ordinata come l'enum.

Come `settings`, le righe di `game_role` sono legate alla partita e Hibernate le cancella insieme
a lei, senza una entity propria. In `GameService.create` la mappa salva solo i ruoli con numero
maggiore di zero.

Con `LARGER_ROLE_NUMBER` il mazzo può avere più carte dei giocatori: il mazzo intero resta qui,
le carte scartate non si perdono e il frontend può mostrare il mazzo a tutti i giocatori senza
che nessuno sappia quali ruoli sono davvero in gioco (vedi `service/README.md`).

## `Deck`: mazzi salvati, e perché JSON

Un **mazzo salvato** è un preset di ruoli che il master riusa tra una partita e l'altra (es. "2
lupi, veggente, 7 contadini"). È una entity a sé, con id UUID v7 come le altre, perché ha un
proprietario, un nome e un ciclo di vita suo: si crea, si rinomina, si cancella.

```java
@Table(name = "deck", uniqueConstraints = @UniqueConstraint(columnNames = {"owner_id", "name"}))
@Check(constraints = "players >= 5")
public class Deck {
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "owner_id")
  private Player owner;

  @JdbcTypeCode(SqlTypes.JSON)
  private Map<Role, Integer> roles;
  ...
}
```

- `owner`: `@ManyToOne` verso `Player`, colonna `owner_id`.
- `name`: massimo 50 caratteri. Il nome è unico **per proprietario**: `@UniqueConstraint(owner_id, name)`
  impedisce due mazzi con lo stesso nome allo stesso utente, ma due utenti diversi possono
  chiamare un mazzo "Notte". Il service confronta senza distinguere maiuscole
  (`existsByOwnerIdAndNameIgnoreCase`), quindi `Notte` e `notte` sono lo stesso nome; il vincolo
  del database è esatto e fa solo da ultima difesa.
- `players`: per quanti giocatori è pensato il mazzo. `@Check(players >= 5)` come il minimo di
  una partita: il database rifiuta un mazzo per 4 giocatori anche se il service avesse un bug.
- `roles`: `Map<Role, Integer>` salvata in una colonna **jsonb** (vedi sotto).
- `createdAt`: data di creazione, impostata da Hibernate come negli altri.

### `@JdbcTypeCode(SqlTypes.JSON)`: la mappa diventa JSON

Hibernate 7 converte la mappa in JSON quando salva e la ricostruisce quando legge, da sola e senza
librerie aggiuntive. Nel codice resta una `Map<Role, Integer>`, come `Game.deck`: il JSON è un
dettaglio di persistenza. Su Postgres la colonna è di tipo `jsonb`.

Per i dati in formato JSON Postgres ha tre tipi di colonna diversi da un `BLOB`:

| Tipo | Cosa salva | Cosa sa il database |
|---|---|---|
| `BLOB` (Binary Large Object) | byte grezzi: immagini, file | niente: sono byte, non sa cosa c'è dentro |
| `json` | il testo JSON così com'è | solo che è JSON valido; ogni lettura rianalizza il testo |
| `jsonb` | il JSON già analizzato, in formato binario | lo valida all'inserimento, è più veloce da interrogare e permette indici e operatori (`roles ->> 'WOLF'`) |

Per dati JSON in Postgres si usa `jsonb`. Un `BLOB` è sbagliato qui: il database non potrebbe
leggere né interrogare il contenuto.

### Perché JSON per il mazzo e una tabella per la partita

- **Il mazzo** si legge e si scrive sempre **intero**: la lista dei mazzi, la modifica di un mazzo
  che sostituisce tutte le carte. Nessuno cambia una carta alla volta né cerca "il mazzo che
  contiene un lupo". Una colonna basta: niente tabella di appoggio, niente JOIN, un solo `INSERT`.
- **Le carte della partita** (`game_role`) servono per le statistiche ("partite con 2 lupi"): una
  tabella si interroga con SQL semplice (`WHERE role = 'WOLF' AND cards = 2`). Con un JSON la stessa
  domanda è più complessa e non ha indici semplici.

Il prezzo del JSON:
- Il database **non controlla il contenuto**: non sa che `WOLF` è un ruolo né che il numero di
  carte è positivo. Lo fa `DeckService` (e `@Min(1)` nel DTO, vedi `dto/README.md`).
- Se una costante di `Role` viene rinominata, i JSON già salvati contengono il nome vecchio e non
  si leggono più. Vale anche per `@Enumerated(EnumType.STRING)`: la colonna conserva il nome
  vecchio. Da noi si può resettare il database; con dati veri servirebbe una migrazione.

## Caricare le collezioni a blocchi: `@BatchSize`

`Game.settings` e `Game.players` sono collezioni **lazy**: Hibernate le carica solo quando qualcuno
le legge. Senza altro, la bacheca (`GET /game/live`) leggerebbe le impostazioni di 50 partite una
alla volta: 50 query in più (N+1).

`@BatchSize(size = 50)` su entrambe cambia questo: alla prima lettura di una collezione, Hibernate
carica quella di fino a 50 partite insieme, con una sola query `WHERE game_id IN (...)`. Il
risultato è lo stesso, cambia solo il numero di query.

Così la bacheca fa **3 query** in tutto: partite con il master (`findLive`), impostazioni, giocatori
(per contarli). Perché qui e non un `JOIN FETCH` sulle collezioni: vedi `repository/README.md`.

## A che punto è il round: `Game.subphase` e `Game.eliminatedSeat`

`Game.phase` (notte o giorno) non basta a dire cosa manca: di giorno la partita può essere al voto,
a un ballottaggio, o già alla fase dopo il rogo. Per questo `Game` ha un campo in più:

- `subphase` (`GameSubPhase`) — il passo corrente: `NIGHT`, `VOTE`, `BALLOT_1`, `BALLOT_2`, `EXTRA`.
  È quello che il service legge per scegliere il metodo del motore (vedi `service/README.md`). Lo
  stesso vincolo di `GameAction` (`@Check`) vale per il log: `NIGHT` solo di notte e viceversa.
- `eliminatedSeat` — il posto **votato** tra il voto e la sottofase `EXTRA`, o `null`. Si salva perché
  dopo un sorteggio (`BALLOT_2`) il votato non si può ricalcolare: il sorteggio dipende dal `Random`.
  I candidati del ballottaggio invece **non** si salvano: si ricalcolano dal voto, che è deterministico.

## Timer e sottofase di morte

`Game.timerMinutes` è la durata scelta dal master alla creazione (1-30 minuti, `null` = nessun timer).
`Game.deadline` è quando scade la sottofase in corso (`null` = nessun timer attivo). Sono due campi
distinti perché la durata non cambia mai, mentre la scadenza si sposta a ogni sottofase e a ogni
proroga. Il backend non fa scadere nulla da solo: vedi `service/README.md`, "Timer".

`GamePlayer.deathSubphase` dice in quale sottofase è morto un posto. `deathRound` e `deathPhase`
non bastano: di giorno ci sono VOTE, BALLOT_1, BALLOT_2 ed EXTRA, e per riavvolgere la partita
serve sapere esattamente dove è successa la morte. I quattro campi di morte (`deathRound`,
`deathPhase`, `deathSubphase`, `diedAt`) vanno insieme: il `@Check` di `GamePlayer` vuole o tutti
`null` (vivo) o tutti pieni.

`ddl-auto=update` aggiunge la colonna ma **non riscrive i `CHECK`**: sul DB di sviluppo il vincolo è
stato sostituito a mano, altrimenti non farebbe rispettare il quarto campo.

`GameCommand` è l'enum dei comandi del master (`END_GAME`, `PREVIOUS_PHASE`, `PREVIOUS_SUBPHASE`,
`SKIP_DAY`, `TIMER_EXTEND`, `TIMER_EXPIRE`). Non è salvato: arriva nel body di `POST /game/status`.

## Classi

Entity (tabelle), tutte con `id` UUID v7:
- `Player` — utente registrato (`username`, `email`, `passwordHash`, `deletedAt` per la cancellazione logica; `email` è `null` solo se l'account è cancellato).
- `Friendship` — "segue" unidirezionale tra due `Player`.
- `Game` — partita: `publicId` (per gli URL), `master`, `round`, `phase`, `subphase` (passo corrente, sopra), `eliminatedSeat` (votato, sopra), `winner`, `settings`, `deck` (carte scelte dal master, vedi sopra), `players` (con `@BatchSize`, vedi sopra).
- `GamePlayer` — un giocatore in una partita: `role`, `seat` (posto al tavolo), morte (`deathRound`, `deathPhase`, `deathSubphase`, `diedAt`).
- `GameCommand` — i comandi del master fuori dalle sottofasi di gioco (vedi `service/README.md`).
- `GameAction` — riga del log: chi (`actor`) ha fatto cosa (`type`) a chi (`target`), in quale round e fase.
- `Deck` — mazzo salvato di un utente: `owner`, `name` (unico per proprietario), `players`, `roles` (jsonb), `createdAt` (vedi sopra).

Enum:
- `Role` — i 20 ruoli giocabili, con tipo, fazione, numero massimo e descrizione. Lista fissa nel codice.
- `RoleType` — `GOOD`, `EVIL`, `VICTORY_STEALER`, `NEUTRAL`.
- `WinFaction` — fazione che può vincere: `FARMERS`, `WOLVES`, `HAMSTER`, `JESTER`, `DRAW` (solo come risultato di una partita).
- `GamePhase` — `NIGHT`, `DAY`.
- `GameSubPhase` — le sottofasi, al posto del vecchio numero 0/1/2 di `subphase`: `NIGHT`, `VOTE`, `BALLOT_1`, `BALLOT_2`, `EXTRA`. Come le altre enum è `@Enumerated(STRING)`; il `@Check` su `GameAction` vieta `NIGHT` di giorno e il contrario.
- `ActionType` — `VOTE` (voto di giorno) e i poteri dei ruoli (`MAUL`, `PROTECT`, ...). `SLEEP` non è un
  potere: in MASTER_FREE è la conferma di chi non ha poteri di notte. Esiste solo in `pending_action`, mai nel
  motore né in `game_action`. Il `CHECK` sul tipo, creato da Hibernate con i valori vecchi, va aggiornato a mano
  (`ddl-auto=update` non lo cambia).
- `GameSetting` — `MASTER_FREE`, `ILLUSIONIST_BLOCK`, `LARGER_ROLE_NUMBER`, `DORKY_SEEN_AS_WOLF` (il veggente vede il dorky da lupo anche fuori dal branco), `WOLVES_KNOW_DORKY` (i lupi vedono il dorky anche fuori dal branco; il dorky non vede i lupi, in un verso solo), `TIE_WOLVES_WIN` (pareggio al secondo ballottaggio: vincono i lupi invece del sorteggio al rogo; la controlla `GameSteps.vote`) (alla creazione: `LARGER_ROLE_NUMBER` e `MASTER_FREE` sono applicate da `GameService`; il loro effetto sul gioco e `ILLUSIONIST_BLOCK` arrivano con lo step 5).

## Email derivata dallo username: `Player.emailFor`

```java
public static String emailFor(String username) {
  return username + "@lupus.com";
}
```

Gli utenti non danno più un'email: la registrazione e la modifica dello username la calcolano qui.
Perché: il frontend non deve chiedere un dato che non serve (il login accetta già lo username), e
lo username è già unico ignorando le maiuscole, quindi anche l'email derivata lo è. Perché cambia
quando si rinomina: se lo username cambia e l'email restasse la vecchia, un nuovo utente che si
registra con il vecchio nome otterrebbe la stessa email e il vincolo `UNIQUE` lo bloccherebbe con
un 500. Per questo `UserService.update` chiama `emailFor` ogni volta che cambia lo username.
Il `@PrePersist` poi la mette in minuscolo, come per ogni email. Gli account esistenti tengono la
loro email finché non cambiano nome.

## Email `null` solo per gli account cancellati

Quando un account viene cancellato (soft delete) lo username resta occupato, ma l'email torna
libera, così chi la usava può registrarsi di nuovo. Per questo `UserService.delete` mette
`deletedAt = adesso` ed `email = null`. La colonna `email` è quindi nullable, con due protezioni:

```java
@Check(constraints = "email IS NOT NULL OR deleted_at IS NOT NULL")
```

- `@Check` (Hibernate) crea un vincolo `CHECK` nella tabella: è il **database** a rifiutare un
  account attivo senza email, anche se un service avesse un bug. Si legge "o l'email c'è, o
  l'account è cancellato".
- `UNIQUE` in Postgres non confronta i `NULL` tra loro (`NULL` = "valore sconosciuto", mai uguale a
  un altro): più account cancellati con `email = null` non violano il vincolo.
- Alternativa scartata: un'email finta (`<id>@deleted`). Funziona, ma mette nel database un dato
  falso che ogni query deve riconoscere; `null` dice esattamente "non c'è più".
- `ddl-auto=update` non aggiunge un `CHECK` né toglie un `NOT NULL` a una tabella esistente: per
  questo lo schema è stato ricreato.

## MASTER_FREE (5c): `PendingAction`, `seenWolf`, `TIMEOUT`

- **`PendingAction`** (tabella `pending_action`): una conferma non ancora risolta di una partita
  MASTER_FREE (chi l'ha mandata, chi agisce, su chi, in quale sottofase). Non è un'azione di gioco:
  quando la sottofase si risolve le righe vengono cancellate, e lo stesso succede a ogni "torna
  indietro". Le partite con master non ne creano mai. Perché una tabella a parte e non `GameAction`:
  il log è la storia di ciò che è successo, le conferme sono bozze impegnate che possono ancora
  cambiare (il branco).
- **`GameAction.seenWolf`** (nullable): la risposta privata di veggente, medium e dorky, salvata con
  l'azione (per `GET /game/insights`, sezione 4). `null` se l'azione è bloccata o non dà risposta.
- **`GameCommand.TIMEOUT`**: il timer è scaduto. Lo può mandare un giocatore seduto, solo in
  MASTER_FREE (vedi `service/MasterFreeService`).

## Ruoli nuovi: valori enum, `landedOn`, `outcome`

- **`Role`**: 11 ruoli nuovi (`WATCHMAN`, `TRACKER`, `HARLOT`, `WOLF_BOMBER`, `FERRYMAN`, `INNKEEPER`,
  `FORGER`, `VULTURE`, `HANGMAN`, `PIPER`, `GAMBLER`), ognuno con `maxNumber` e `minNumber` 1. Le regole
  complete sono in `docs/new-roles-api.md` (sezione 2).
- **`WinFaction`**: `VULTURE`, `HANGMAN`, `PIPER`, `GAMBLER`, per chi vince con quel ruolo.
- **`ActionType`**: `WATCH`, `TRACK`, `VISIT`, `SWAP`, `INVITE`, `DISGUISE`, `SCAVENGE`, `CHARM`, `BET`.
  Un'azione con più bersagli (es. `CHARM` a due giocatori) è più righe nel log, una per bersaglio.
- **`ActionOutcome`** (nuovo enum, `GameAction.outcome`): `NOBODY_HOME` (bersaglio fuori casa), `INVITED`
  (chi agiva era dall'oste), `SCORED` (punto dell'avvoltoio). Nullable: `null` = niente di speciale.
- **`MarkType`** (nuovo enum): `CHARMED`, `HUNTED`, `BET`, `POINT`, `INVITED`. Non è una colonna: serve per la
  risposta di `GET /game/marks/{publicId}`, calcolata dal log.
- **`GameAction.landedOn`** (nuovo, `ManyToOne` LAZY, colonna `landed_on_id`): il bersaglio **reale** dopo lo
  scambio del traghettatore. `null` = uguale a `target`. Stessa forma di `target`, incluso
  `@OnDelete(CASCADE)`.

Perché serve lo script `database/04_newRoles.sql`: Hibernate aggiunge colonne (`landed_on_id`, `outcome`) e
valori no, perché i valori dei `CHECK` sono scritti nel database quando la tabella viene creata. Per gli enum
salvati come testo (`EnumType.STRING`) il vincolo `CHECK` è l'unico controllo sui valori nel database: va
aggiornato a mano sui database esistenti, altrimenti un ruolo nuovo viene rifiutato al salvataggio.
