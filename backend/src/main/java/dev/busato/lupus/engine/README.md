# `engine/` — il motore di gioco (regole pure)

Qui sono scritte le **regole** di Lupus in Fabula: chi può fare cosa di notte, chi muore, chi
vince. Il motore riceve una partita già "in memoria" (un `Table`), riceve le azioni, e restituisce
cosa è successo. Non sa nulla di HTTP, di JPA o di Spring.

## Classi pure, senza Spring né database

Le classi di questo package sono **pure**: non hanno `@Component`, non ricevono iniezioni, non
toccano il database. Dipendono solo da altre classi del package e dai tipi del `model/` (enum come
`Role`, `ActionType`). L'unica eccezione è `InvalidActionException`, che estende
`ErrorResponseException` per diventare un 400 quando arriva al controller.

Il flusso completo è in tre tempi, e il motore sta nel mezzo:

```
GamePlayService (service)         engine (puro)                     GamePlayService
carica la partita dal DB  ──►  Table + Action  ──►  NightResolver / DayResolver  ──►  salva azioni,
costruisce il Table              (validazione + effetti)               morti, vittoria, sottofase
```

**Perché puro.** Le regole sono la parte più delicata del progetto e la più facile da rompere
senza accorgersene. Tenerle lontane da HTTP e da JPA permette di provarle **tutte**, una regola per
test, combinazione per combinazione (per esempio: il criceto attaccato dal branco mentre il
cavaliere lo protegge), senza avviare Spring né un database. Un test così gira in millisecondi.
Se il motore dipendesse dal database, ogni test dovrebbe creare partite, giocatori e azioni
nel DB, e sarebbe lento e fragile.

Il service fa solo la parte "sporca": leggere dal database, chiamare il motore, scrivere il
risultato. Vedi `service/README.md`, sezione "`GamePlayService`".

## Dati di ingresso

### `Table`: la partita in memoria

`Table` è la fotografia della partita che serve alle regole: il round, i posti, lo storico delle
azioni e le impostazioni. È **immutabile**: i campi sono `final`, le liste sono copie non
modificabili, e il motore non cambia mai un `Table`. Quello che cambia (morti, visite, risposte)
esce come risultato.

- `PACK` — l'insieme dei ruoli del branco (per ora `WOLF`, `PUPPY`, `BERSERKER`, `EXPLORER`). È una
  costante statica perché è una regola fissa, non un dato della partita.
- `seats()`, `seat(n)`, `alive()`, `aliveInPack()` — letture sui posti.
- `history()` — il log delle azioni già fatte. Lo stato dei poteri non è salvato da nessuna parte:
  si **ricava** dal log (decisione D10 di `dbReport.md`). Per esempio, il cavaliere non può proteggere
  due notti di fila lo stesso giocatore: il motore cerca nel log l'ultima `PROTECT` **non bloccata**
  di quel cavaliere (`KnightBehavior.lastEffectiveProtection`). Così il database non ha bisogno di
  colonne "stato del potere" da tenere allineate.
- `isFirstNight()` — il medium non agisce la prima notte.

### `Seat`: un posto al tavolo

```java
public record Seat(int seat, UUID playerId, Role role, boolean alive) {}
```

Un posto come lo vede il motore: numero (da 1, come `GamePlayer.seat`), giocatore, ruolo, vivo o
morto. Nessuna informazione sul nome: le regole lavorano sui numeri di posto.

### `Action`: un'azione inviata

```java
public record Action(int actor, ActionType type, Integer target) {}
```

Chi (`actor`, un posto), che cosa (`type`, un `ActionType`), su chi (`target`, un posto, oppure
`null` = nessun bersaglio). `target` è `Integer` e non `int` proprio per poter valere `null`: un
`int` non può essere nullo.

### `PastAction`: un'azione già nel log

```java
public record PastAction(int round, GamePhase phase, GameSubPhase subphase,
    int actor, ActionType type, Integer target, boolean blocked) {}
```

Come `Action`, ma con round, fase e l'indicazione se era stata bloccata. È quello che il service
legge da `GameAction` e passa dentro `Table.history()`.

## Notte: `RoleBehavior`, `Roles`, `NightState`, `NightResolver`

### `RoleBehavior`: una classe per ruolo

Ogni ruolo con un potere notturno ha una sua classe in `roles/`, che implementa `RoleBehavior`
con quattro cose:

| Metodo | Cosa decide |
|---|---|
| `nightActions(table, me)` | quali azioni può mandare stanotte (vuoto = non manda niente, o è morto) |
| `mayPass(type)` | se l'azione può non avere bersaglio (lo sceriffo può non sparare) |
| `targets(table, me, type)` | i posti che può scegliere, in positivo: "posso scegliere questi" (vivi non se stesso, morti, ecc.) |
| `validate(table, me, action)` | metodo `default`: lancia se il bersaglio non è in `targets()` |
| `apply(table, me, action, state)` | l'effetto, scritto nello `NightState` |

Esempi: `SeerBehavior` (investiga, il criceto muore), `KnightBehavior` (protegge, non due volte di
fila), `SheriffBehavior` (spara, può non sparare), `MediumBehavior` (chiede di un morto, mai la
prima notte), `PlagueBehavior` (unge), `IllusionistBehavior` (blocca), `PackBehavior` (sbrana).
I ruoli senza potere usano `NoNightPower`, che non manda nulla e rifiuta ogni azione.

**Le regole sul bersaglio stanno in `targets()`, in positivo.** Ogni ruolo dichiara la lista dei
posti che può scegliere ("posso scegliere questi"), e non la lista di quelli che non può. `validate`
è un metodo `default` dell'interfaccia: controlla che il bersaglio sia nella lista, e lancia se non
lo è. Così c'è **una sola fonte delle regole**: la lista che il frontend riceve (`ActionOptions`) e
il controllo della POST (`NightResolver` → `validate`) leggono la stessa cosa e non possono
divergere. Prima, `ActionOptions` provava `validate` su ogni posto e catturava le eccezioni: ora
nessuna eccezione viene usata come controllo di flusso.

I messaggi di errore sono **generici** ("cannot choose seat N for TYPE"): il frontend mostra solo
bersagli validi, quindi l'errore lo vede solo chi chiama l'API a mano, e per lui basta sapere che
il posto non è ammesso. Il motivo preciso (è morto, è se stesso, è lo stesso di ieri) sta nella
lista `targets()` del ruolo, che è il posto dove leggerlo.

Perché una classe per ruolo e non un grande `switch` su `Role`: ogni ruolo sta in un file corto,
si testa da solo, e aggiungerne uno non tocca gli altri. Lo `switch` diventerebbe un file di
centinaia di righe in cui ogni modifica rischia di rompere un ruolo diverso.

### `Roles`: quale classe per quale ruolo

`Roles.of(role)` restituisce il `RoleBehavior` del ruolo. Dentro c'è una `EnumMap<Role,
RoleBehavior>`: una mappa ottimizzata per chiavi enum (più veloce di una `HashMap`, e ordinata come
l'enum). Viene riempita una volta sola, nel blocco `static`, e poi resta solo in lettura. Tutti i
ruoli hanno una voce: quelli senza potere puntano a `NoNightPower`, così `Roles.of` non restituisce
mai `null`.

### `NightState`: cosa succede durante la notte

`NightState` è la lavagna della notte. Ogni effetto scrive qui, e nessun ruolo parla direttamente
con un altro:

- **blocchi** (`block`, `isBlocked`): chi è bloccato dall'illusionista;
- **protezioni** (`protect`, `isProtected`): chi è protetto dal cavaliere;
- **morti** (`kill`, `deaths`): raccolte e applicate alla fine;
- **visite** (`visit`, `visitorsOf`): chi è andato a casa di chi (serviranno al kamikaze);
- **risposte private** (`insight`): veggente e medium, consegnate al mattino;
- **unto** (`anoint`): chi ha ricevuto la peste.

Il punto importante è `maul`: l'attacco del branco non sa chi è protetto o chi è un criceto. Chiede
allo `NightState` (`isProtected`), e allo `Table` (`aliveInPack`, il ruolo del bersaglio). Così
**un ruolo non deve conoscere gli altri**: il cavaliere scrive "protetto", il branco legge
"protetto", e nessuno dei due sa dell'altro. Le interazioni passano dallo stato.

### `NightResolver`: valida tutto, poi applica

`NightResolver.resolve(table, actions)` lavora in due tempi.

**1. Validazione di tutta la notte.** Prima di applicare qualcosa, controlla l'intera lista (il
master invia tutte le azioni insieme):
- ogni attore esiste, è vivo, manda una sola azione;
- il ruolo può mandare quel tipo di azione stanotte (`nightActions`);
- senza bersaglio solo se `mayPass`; con bersaglio, passa `validate` (che controlla `targets`);
- il branco manda **esattamente un** `MAUL` se c'è almeno un membro vivo (gli altri membri del
  branco non mandano nulla);
- ogni ruolo con un potere vivo manda la sua azione.

Se qualcosa non va, lancia `InvalidActionException` con un messaggio che dice cosa (il controller
lo rimanda come 400). Perché validare **prima** di applicare: se la validazione fallisse a metà,
una parte degli effetti sarebbe già scritta. Con la validazione prima, il motore è all-or-nothing.

**2. Applicazione in ordine fisso** (`rules.md`, sezione 5):

`BLOCK → PROTECT → MAUL → INVESTIGATE → SHOT → PLAGUE → LOOK`

- L'ordine è una `List<ActionType>` e le azioni vengono ordinate con `indexOf`. Il blocco viene
  per primo perché decide chi è bloccato; la protezione prima dell'attacco perché il cavaliere deve
  essere già "in casa" quando il branco arriva.
- Un'azione di un attore **bloccato** non ha effetto, ma la sua visita conta (`visit` viene chiamato
  comunque). Il risultato la riporta con `blocked = true`.
- Le **morti si applicano alla fine**, nello `NightState`. Quindi chi muore stanotte agisce comunque:
  il veggente ucciso dal branco ha già investigato. È la regola di sezione 5 e il motivo per cui le
  morti non escono dal ciclo dentro gli effetti.

Il risultato è un `NightResult` (vedi sotto). Il `NightResolver` non scrive nulla: il service
salva.

## Risultato della notte

- `ResolvedAction(action, blocked)` — un'azione con l'esito: `blocked` dice se l'effetto non c'è stato.
- `Insight(seat, target, wolf)` — la risposta privata di veggente o medium: "il posto `target` è
  (o non è) un lupo, secondo `seat`". Si consegna al mattino.
- `NightResult(actions, deaths, insights, anointed, toldBlocked)`:
  - `actions` — tutte le azioni con l'esito;
  - `deaths` — i posti morti stanotte;
  - `insights` — le risposte private;
  - `anointed` — il posto unto stanotte (o `null`);
  - `toldBlocked` — i bloccati a cui al mattino viene detto "sei stato bloccato". Con
    l'impostazione `ILLUSIONIST_BLOCK` è vuoto (regola 23): il bloccato non lo sa.

## Giorno: `DayResolver`

`DayResolver` gestisce le sottofasi del giorno, una per volta. Restituisce sempre un risultato e
non scrive niente.

### `vote`: il voto e i ballottaggi

`vote(table, step, candidates, votes, random)` serve per `VOTE`, `BALLOT_1` e `BALLOT_2`:

- **VOTE**: votano **tutti, anche i morti** (PDF: "including ghosts"; scelta confermata), ognuno su
  un altro vivo. Il voto non elimina mai direttamente: va sempre al ballottaggio il primo più il
  secondo e **tutti** quelli pari al secondo (possono essere più di due). Visto che ognuno vota un
  altro, anche il più votato dà un voto a qualcuno: il secondo ha sempre almeno un voto.
- **BALLOT_1**: votano i vivi che non sono candidati, verso i candidati. Se c'è un solo più votato,
  va al rogo; se c'è ancora un pareggio, si passa a `BALLOT_2` con i pari.
- **BALLOT_2**: se il pareggio persiste, **nessuno stallo**: un sorteggio tra i pari decide chi va
  al rogo (regola 13). Per questo serve il `Random`.

Il risultato è un `VoteOutcome(eliminated, candidates, counts)`: se `eliminated` è valorizzato,
c'è un votato; altrimenti `candidates` dice chi sta nel ballottaggio successivo. `counts` sono i
voti per candidato (zeri compresi). Ogni voto è controllato da `tally`: un voto per se stessi, un
voto doppio, un votante non ammesso o un votante mancante sono `InvalidActionException`.

### `extra`: dopo il rogo

`extra(table, eliminated, extras)` gestisce la sottofase `EXTRA`, quando il votato è noto:

- **Carpentiere** (regola 6): si salva da solo, una volta sola, in modo automatico. Non è una scelta
  del master: l'effetto è registrato come `LAST_CHANCE` in `recorded`, e il rogo non avviene.
- **Sam** (regola 9): se è lui il votato, può uccidere un altro vivo, una sola volta. Un'azione
  `REVENGE` da chiunque altro, o da Sam quando non è stato votato, è un errore.
- **Untore** (sezione 4.20): la peste uccide un unto **di oggi** (vedi sotto).

Il risultato `ExtraOutcome(deaths, recorded, executed)`:
- `deaths` — i posti che muoiono dopo il voto (il votato se non si salva, la vendetta di Sam, la peste);
- `recorded` — le azioni automatiche da salvare (il `LAST_CHANCE` del carpentiere);
- `executed` — `true` se il votato è morto davvero al rogo (non salvato dal carpentiere). Serve al
  giullare: vince solo se giustiziato (regola 12).

### `anointedToday`: chi è unto oggi

L'unto di oggi è il bersaglio della peste **di stanotte** (non bloccata), più i **due vicini vivi**
al tavolo. Il tavolo è circolare (regola 10): da un posto si cerca in avanti e indietro il primo
vivo, e se il vicino è morto si passa al successivo nella stessa direzione (`nearestAlive`, con
`Math.floorMod` per non uscire dall'elenco). Se l'unto stesso è morto, nessuno è unto.

### Unzione a catena: chi è unto oggi

La peste del giorno (sezione 4.20, regola 10) non si ferma al primo colpo. All'alba è unto solo il
bersaglio della notte. Il giorno il master può dichiarare la peste di un unto: quello muore, e il
suo effetto **passa ai due vivi più vicini** a destra e a sinistra (si salta chi è morto). Quei vivi
diventano unti a loro volta, e così la catena continua finché il master non dichiara più colpi.

L'unzione **finisce al tramonto**: il giorno dopo `anointedToday` ricalcola tutto da zero, con la
notte nuova. Per questo non si salva un flag "unto": si ricalcola dallo storico e dai vivi ogni volta.
In EXTRA (dopo il rogo) il votato non è colpibile dalla peste, anche se è unto (`excluded`).

### `ActionOptions`: cosa si può mandare adesso

`ActionOptions.of(table, subphase, eliminated, candidates)` dice al frontend cosa il master può
inviare, con i bersagli ammessi. I bersagli li prende da `targets()` del ruolo, la stessa lista su
cui la POST controlla il bersaglio (`validate`). Così c'è una sola fonte delle regole, e la lista non può
divergere da quello che il motore accetta davvero.

- Ogni `ActionOption` ha `required`: `false` vuol dire che si può omettere. Lo sceriffo può non
  sparare, e la vendetta di Sam è facoltativa.
- Il `VOTE` ha come attori **tutti** i votanti (anche i morti, alla prima votazione); nei ballottaggi
  votano i vivi che non sono candidati. Con un solo candidato rimasto non c'è voto.
- Il branco ha un solo `MAUL` per notte: gli attori sono tutto il branco, ne agisce uno solo.

### `nextCandidates`: i candidati dai voti salvati

Per sapere chi sta nel ballottaggio, il service non rilancia `vote` sui voti salvati: chiama
`nextCandidates(table, step, candidates, votes)`. La differenza è che `vote` **rivalida** ogni voto,
e nel frattempo qualcuno può essere morto (la peste). Un votante morto farebbe fallire la validazione
con un errore che per il master non ha senso. Quindi `nextCandidates` conta i voti **come sono stati
dati** (un votante morto conserva il suo voto) e alla fine toglie i candidati morti. Non sorteggia:
il sorteggio della regola 13 resta in `vote`.

## Vittoria: `VictoryChecker`

`VictoryChecker.check(table, executedToday)` restituisce un `Optional<WinFaction>`: vuoto = la
partita continua. Ordine delle regole:

1. **Giullare** (regola 12): vince solo se il rogo di oggi ha giustiziato il giullare.
2. **Villici o criceto** (regola 15): nessun lupo vivo. Vincono il criceto (se vivo) o i contadini.
3. **Branco contro gli altri** (regola 14): il branco è `Table.inPack`; gli "altri" sono i vivi fuori
   dal branco, esclusi giuda, illusionista e dorky (`NO_SIDE`). Se il branco è più numeroso, vincono
   i lupi.
4. **Parità**: se il branco è pari agli altri, vincono i lupi solo se **nessuno** degli altri può
   ancora uccidere un lupo. Quelli che possono (`WOLF_KILLERS`): sceriffo, kamikaze, Sam, untore.

Il controllo non dice da dove viene il risultato: `table` deve già riflettere le morti di stanotte
o di oggi. Il service lo chiama dopo aver applicato le morti.

Basta che siano **vivi**: nessuno dei quattro ha un potere "a una volta" (lo sceriffo spara ogni
notte, il kamikaze esplode quando muore, Sam e l'untore agiscono di giorno), quindi da vivi possono
sempre ancora uccidere un lupo.

## Primo blocco di ruoli: cosa manca

Il primo blocco copre i ruoli notturni più semplici e le sottofasi del giorno. Quattro ruoli sono
per ora **membri normali del branco**, con un'approssimazione marcata nel codice con `shortcut:`:

- **berserker** ed **esploratore**: sbranano come un lupo. Il loro potere (furia, visita al
  criceto) arriva con il secondo blocco;
- **cucciolo**: sbrana come un lupo; la regola della prima notte da ultimo lupo (regola 18) non è
  ancora implementata;
- **dorky**: è in `Roles` con `PackBehavior`, ma **non** è in `Table.PACK`. Quindi può mandare un
  `MAUL` pur non essendo ancora nel branco, e il conteggio della vittoria non lo conta come lupo. È
  un'incoerenza da chiudere con il secondo blocco, quando il dorky diventa lupo (regola 19).

Il **kamikaze** non ha ancora una classe di comportamento (`NoNightPower`): la sua esplosione
(uccide chi lo ha visitato quella notte) userà `NightState.visitorsOf`, già pronto, e il secondo
blocco la collegherà.

## `Random`: il sorteggio nei test

Il sorteggio del secondo ballottaggio (regola 13) riceve un `Random` come **parametro** invece di
crearlo dentro il metodo. Il service passa un `Random` vero; nei test si passa `new Random(42)`,
che produce sempre la stessa sequenza. Così un test può dire "con questo seme esce il posto 3" e
la verifica è ripetibile. Se il `Random` fosse creato dentro, ogni esecuzione sceglierebbe un
caso diverso e il test sarebbe instabile.

## Classi

Tipi di dato (record):
- `Seat` — un posto: numero, giocatore, ruolo, vivo.
- `Action` — un'azione inviata: attore, tipo, bersaglio (`null` = nessuno).
- `PastAction` — un'azione del log, con round, fase e se era bloccata.
- `Table` — la partita in memoria: round, posti, storico, impostazioni. Immutabile; `PACK`.
- `Vote` — un voto di giorno: votante e bersaglio.
- `ActionOption` — una cosa che il master può inviare ora: tipo, attori, bersagli, se è obbligatoria.
  La costruisce `ActionOptions.of(...)`, metodo statico: nessuna istanza.
- `VoteOutcome` — esito di un passo di voto: votato (o `null`), candidati, conteggi.
- `ExtraOutcome` — esito della sottofase EXTRA: morti, azioni automatiche, se il votato è giustiziato.
- `Insight` — risposta privata di veggente o medium.
- `ResolvedAction` — azione notturna con l'esito (bloccata o no).
- `NightResult` — tutto ciò che è successo di notte.

Notte:
- `RoleBehavior` — interfaccia: azioni possibili, validazione del bersaglio, effetto di un ruolo.
- `Roles` — mappa `Role → RoleBehavior` (`EnumMap`).
- `NightState` — lavagna della notte: blocchi, protezioni, morti, visite, risposte, unto.
- `NightResolver` — valida tutta la notte, poi applica nell'ordine BLOCK → PROTECT → MAUL → INVESTIGATE → SHOT → PLAGUE → LOOK.
- `roles/PackBehavior` — il branco: un solo `MAUL` per notte.
- `roles/SeerBehavior` — il veggente investiga; `seenAsWolf` è condiviso con il medium.
- `roles/KnightBehavior` — il cavaliere protegge; non due volte di fila (usa lo storico).
- `roles/SheriffBehavior` — lo sceriffo spara; può non sparare; chi colpisce un neutrale muore lui.
- `roles/MediumBehavior` — il medium chiede di un morto; non la prima notte.
- `roles/PlagueBehavior` — l'untore unge un vivo (anche se stesso).
- `roles/IllusionistBehavior` — l'illusionista blocca un altro vivo.
- `roles/NoNightPower` — ruoli senza potere: non mandano nulla.
- `roles/RoleChecks` — liste di posti condivise dai ruoli (vivi, vivi tranne se stesso). Package-private.

Giorno:
- `DayResolver` — voto (`vote`), sottofase EXTRA (`extra`), unto del giorno (`anointedToday`).
- `VictoryChecker` — chi vince, se qualcuno, dopo notte o giorno.
