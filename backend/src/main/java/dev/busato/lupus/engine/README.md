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

- `CORE_PACK` — i ruoli sempre nel branco: `WOLF`, `BERSERKER`, `EXPLORER`. Il branco invece è
  calcolato, non fisso: vedi "Il branco calcolato" sotto. `PACK` (alias deprecato) è stato rimosso:
  la visibilità usa `inPack` (vedi `service/README.md`).
- `seats()`, `seat(n)`, `alive()`, `aliveInPack()`, `inPack(seat)` — letture sui posti.
- `history()` — il log delle azioni già fatte. Lo stato dei poteri non è salvato da nessuna parte:
  si **ricava** dal log (decisione D10 di `dbReport.md`). Per esempio, il cavaliere non può proteggere
  due notti di fila lo stesso giocatore: il motore cerca nel log la `PROTECT` della **notte
  precedente**, bloccata o no (regola 39, `KnightBehavior.lastNightProtection`). Così il database non ha bisogno di
  colonne "stato del potere" da tenere allineate.
- `isFirstNight()` — il medium non agisce la prima notte.

### `Seat`: un posto al tavolo

```java
public record Seat(int seat, UUID playerId, Role role, boolean alive, Integer deathRound) {}
```

Un posto come lo vede il motore: numero (da 1, come `GamePlayer.seat`), giocatore, ruolo, vivo o
morto e il round della morte (`null` se vivo o sconosciuto: serve alla regola del cucciolo). Nessuna
informazione sul nome: le regole lavorano sui numeri di posto. Il costruttore a quattro argomenti
mette `deathRound` a `null`.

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

## Il branco calcolato (rules.md 12, D10)

Chi è nel branco non è una colonna del database: lo calcola `Table.inPack(seat)` dai posti vivi e
dallo storico. Le regole, in quest'ordine (prima il cacciatore dorky, poi il cucciolo, senza cicli):

- **Lupo, berserker, esploratore**: sempre nel branco (`CORE_PACK`).
- **Dorky**: entra se almeno una volta ha puntato un lupo, un berserker, un esploratore o un cucciolo
  (anche se la mossa è stata bloccata), oppure se non c'è nessun lupo vivo contando il cucciolo.
  Il dorky entra perché è la storia a dirlo: non serve nessuno stato "è entrato" da salvare.
- **Cucciolo**: è sempre nel branco (regola 31), anche quando non può attaccare: il branco è
  l'insieme dei lupi che si vedono tra loro, e il cucciolo li vede sempre (regola 40).
- **Cucciolo che può attaccare**: `Table.puppyMayAttack()`. Attacca solo se non c'è nessun altro
  membro del branco vivo (il branco base, o il dorky se è entrato). Inoltre, un membro del branco
  morto al round `r` lascia il cucciolo solo dal round `r + 2` in poi (`round > 1 + lastDeath`): la
  prima notte in cui è l'ultimo lupo non attacca (regola 18). Chi non è mai morto ha `lastDeath = 0`.
  Il cucciolo conta nel `aliveInPack`: con lupo e cucciolo vivi l'hobbit è immune (regola 40).

**Il branco di una notte passata: `Table.packAt(round)`.** `inPack` guarda la situazione di adesso. Per il log serve
il branco com'era all'inizio di una notte (chi era vivo, chi aveva già puntato): `packAt(round)` fa lo stesso calcolo
ma con `deathRound >= round` come "vivo" e solo le punte di round precedenti per il dorky. Un morto di giorno nel
suo round di morte era vivo di notte, quindi conta ancora per quella notte. `inPack` non cambia.

Il perché: il branco deve poter cambiare forma durante la partita senza che il master debba
dichiararlo. Basta ricalcolare dallo storico, ed è quello che fa già il resto del motore (il
cavaliere, la peste).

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
prima notte), `PlagueBehavior` (unge), `IllusionistBehavior` (blocca). Il branco ha una classe per
ruolo: `PackBehavior` (lupo, e la regola dei bersagli condivisa `packTargets`: mai un membro del branco,
cucciolo compreso), `BerserkerBehavior` (sbrana, o furia: due `RAGE` una volta per partita), `ExplorerBehavior`
(sbrana, o `EXPLORE` una volta per partita), `PuppyBehavior` (sbrana solo se può), `DorkyBehavior`
(punta se è fuori dal branco, sbrana se è dentro).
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
- **visite**: non sono più qui. Le ricava `Visits` dal risultato (vedi "Ruoli nuovi");
- **fuori casa e scambi** (`invite`, `leave`, `isAway`, `disguise`): chi è dall'oste o uscito, chi è truccato;
  `isPackKilled` e `isDefused` dicono se un attacco del branco ha ucciso qualcuno, e se il kamikaze è
  stato ucciso da un lupo artificiere;
- **risposte private** (`insight`): veggente e medium, consegnate al mattino;
- **unto** (`anoint`): chi ha ricevuto la peste.

Il punto importante è `maul`: l'attacco del branco non sa chi è protetto o chi è un criceto. Chiede
allo `NightState` (`isProtected`), e allo `Table` (`aliveInPack`, il ruolo del bersaglio). Così
**un ruolo non deve conoscere gli altri**: il cavaliere scrive "protetto", il branco legge
"protetto", e nessuno dei due sa dell'altro. Le interazioni passano dallo stato.

`strike(table, target)` è l'attacco che ignora il cavaliere (esploratore e furia): solo criceto e
hobbit (con più di un lupo vivo) restano immuni. `maul` è `strike` con in più il controllo del
cavaliere.

### `NightResolver`: valida tutto, poi applica

`NightResolver.resolve(table, actions[, complete])` è una lista di passi, ognuno in un metodo privato:
`validate`, `applyInOrder`, `berserkerDeath`, `kamikazeExplosion`, `toldBlocked`.

**1. Validazione di tutta la notte** (`validate`). Prima di applicare qualcosa, controlla l'intera
lista (il master invia tutte le azioni insieme):
- `checkAction`: l'attore esiste ed è vivo (`checkActor`); il ruolo può mandare quel tipo di azione
  stanotte (`nightActions`); senza bersaglio solo se `mayPass`, con bersaglio passa `validate`
  (`checkTarget`, che controlla `targets`);
- `checkOneActionPerSeat` (che chiama `checkCount`): un posto manda tante azioni quante ne dà il
  ruolo (`RoleBehavior.count`: 1, o 2 per la furia e lo scambio, 1 o 2 per il pifferaio). Più azioni: stesso
  tipo, bersagli diversi, numero uguale a `count`. Una sola `RAGE` la lascia a `checkAtMostOneAttack`;
- `checkAtMostOneAttack`: il branco manda **al più un attacco**: un `MAUL`, o un `EXPLORE`, o due
  `RAGE`. Niente miscele, niente doppi;
- `checkPackSentAttack`: se un membro vivo del branco può attaccare, la notte completa deve contenere
  quell'attacco (il controllo "almeno uno");
- `checkRequiredActions`: i posti fuori dal branco con un'azione obbligatoria (il dorky che non è
  ancora entrato) devono mandarla. Anche questo solo nella notte completa.

**Il flag `complete`.** `resolve(table, actions, complete)`: con `true` (default, `resolve(table, actions)`)
la notte è completa e i due controlli "almeno uno" girano. Con `false` il timer è scaduto (MASTER_FREE):
chi non ha agito non fa nulla (regola C), quindi un veggente senza azione è valido e il branco può non
attaccare. Restano tutti gli altri controlli (un'azione per posto, bersagli validi, niente doppi attacchi),
perché un'azione *inviata* deve essere comunque corretta. Perché un flag e non due metodi: la validazione
è la stessa, cambia solo la parte "cosa manca", e così non si duplica il codice.

Se qualcosa non va, lancia `InvalidActionException` con un messaggio che dice cosa (il controller
lo rimanda come 400). Perché validare **prima** di applicare: se la validazione fallisse a metà,
una parte degli effetti sarebbe già scritta. Con la validazione prima, il motore è all-or-nothing.

**2. Applicazione in ordine fisso** (`applyInOrder`, `rules.md` sezione 5):

`BLOCK → SWAP → INVITE → VISIT → DISGUISE → PROTECT → MAUL → EXPLORE → RAGE → INVESTIGATE → SHOT → PLAGUE → CHARM → BET → LOOK → POINT → SCAVENGE → WATCH → TRACK`

Poi, nell'ordine:
- `berserkerDeath`: il berserker muore se la sua furia non è stata bloccata (il berserker bloccato
  non muore, e la furia è consumata);
- `packDeaths`: l'attacco del branco che uccide l'oste uccide anche il suo invitato; quello che uccide
  il padrone di casa di una cortigiana uccide anche lei;
- `kamikazeExplosion`: se il kamikaze è tra i morti di stanotte, per qualunque causa, muoiono anche
  tutti quelli che sono andati a casa sua (`Visits`: contano anche i bloccati, e l'illusionista
  che lo ha bloccato). Non esplode se a ucciderlo è stato un lupo artificiere. Un solo livello: chi muore
  nell'esplosione non esplode a sua volta.
- `scoredByVultures`: dopo tutte le morti, un `SCAVENGE` riuscito su chi è morto stanotte dà un punto
  (se l'avvoltoio è vivo e non è invitato);
- `toldBlocked`: chi è bloccato e viene avvisato (regola 23); non l'esploratore che ha esplorato (regola 27).

- L'ordine è una `List<ActionType>` e le azioni vengono ordinate con `indexOf`. Il blocco viene
  per primo perché decide chi è bloccato; la protezione prima dell'attacco perché il cavaliere deve
  essere già "in casa" quando il branco arriva.
- Un'azione di un attore **bloccato** non ha effetto, ma la sua visita conta (`visit` viene chiamato
  comunque). Il risultato la riporta con `blocked = true`. Eccezione (regola 27): l'`EXPLORE` non si
  blocca mai, quindi l'esploratore bloccato che esplora riesce e non viene avvisato; il suo `MAUL` sì.
  Sta in un solo punto, la decisione di `blocked` in `applyOne`, perché è lì che si decide l'effetto di
  un'azione: così non serve un controllo in ogni ruolo né in ogni lettura del log.
- Le **morti si applicano alla fine**, nello `NightState`. Quindi chi muore stanotte agisce comunque:
  il veggente ucciso dal branco ha già investigato. È la regola di sezione 5 e il motivo per cui le
  morti non escono dal ciclo dentro gli effetti.

Il risultato è un `NightResult` (vedi sotto). Il `NightResolver` non scrive nulla: il service
salva.

## Ruoli nuovi: bersaglio scelto e bersaglio reale

Ogni azione ha due bersagli. `Action.target()` (e `PastAction.target()`) è quello **scelto** dal giocatore:
è lui che il master vede e che il divieto "non lo stesso di ieri" legge. `ResolvedAction.landed()` (e
`PastAction.landed()`) è quello **reale**: uguale al scelto, salvo uno scambio del traghettatore, che lo
sposta sull'altro posto (`landedOn` vale `null` se non è cambiato). Il motore applica sempre l'effetto al
reale, quindi l'`Action` passata a `RoleBehavior.apply` ha come bersaglio il reale. Il veggente fa
eccezione solo nella risposta: `NightState.choose` ricorda lo scelto, così l'`Insight` lo nomina e la
risposta riguarda il reale.

**Esito** (`ActionOutcome`, campo `outcome`): `null` se niente di speciale.
- `NOBODY_HOME`: l'azione arriva a una casa vuota (un invitato dell'oste, una cortigiana uscita). Non ha
  effetto, e per il bersaglio è come se nessuno fosse in casa. Non lo ricevono `BLOCK`, `SWAP`, `INVITE`,
  `POINT`, `LOOK`, `WATCH`, `TRACK`, `BET`, `SCAVENGE`: non dipendono dalla casa.
- `INVITED`: chi agisce è stato invitato all'oste quella notte: l'azione non ha effetto. Il traghettatore
  e il blocco prima dell'invito restano validi.
- `SCORED`: l'avvoltoio ha fatto punto (il bersaglio è morto stanotte, l'avvoltoio è vivo).

**Ordine.** Il blocco prima, poi lo scambio (letto una volta, dopo i blocchi), poi l'invito (che decide chi è
fuori), poi le visite. `POINT`, `LOOK`, `WATCH` e `TRACK` leggono il risultato; le morti e lo `SCAVENGE`
vengono dopo. Le azioni che lo scambio non muove sono in `NOT_SWAPPED`.

**Visite** (`Visits`). Ogni azione con bersaglio visita la casa reale, anche bloccata o vuota. Non contano:
la visita bloccata della cortigiana (resta a casa), chi è `INVITED`, la visita a sé stesso, e l'`INVITE`,
che è l'invitato che va dall'oste (solo se non bloccato e non sull'oste). `Visits.visitorsOf(actions, casa,
escluso)` (chi è andato a casa, per il sorvegliato) e `Visits.housesOf(actions, chi)` (dove è andato, per il
pedinato) sono i due aiuti per la risposta del mattino.

**Il pifferaio, il boia, lo scommettitore** non hanno effetto di notte: il loro stato sta nel log.
`Table.charmed()` (incantati), `Table.bet()` (puntato valido), `Table.hangmanTarget()` (il bersaglio del boia,
scelto dall'hash dell'id partita nel `GameTables`, come il lupo di Giuda). `Table.vulturePoints()` e
`vulturePointsNeeded()` contano i punti dell'avvoltoio.

**Vittoria** (`VictoryChecker.check`): prima il giullare, il boia, l'avvoltoio, il pifferaio (ruba-vittoria),
poi lupi o contadini. Lo scommettitore vince sopra questi due se il puntato è vivo (`withGambler`); criceto
e ruba-vittoria battono lo scommettitore.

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
    l'impostazione `ILLUSIONIST_BLOCK` è vuoto (regola 23): il bloccato non lo sa. Non contiene
    l'esploratore che ha esplorato (regola 27).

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

### Il rogo: `stake`

Il rogo avviene **nella richiesta che decide il votato** (rogo subito, regola 51): `vote` o la peste che
lascia un solo candidato chiamano `stake(table, eliminated)`, che restituisce `StakeOutcome(deaths, recorded,
executed)`:
- **Carpentiere** (regola 6): si salva da solo, una volta sola. L'effetto è `LAST_CHANCE` in `recorded`, e
  nessuno muore. Alla seconda volta muore.
- `executed` è `true` se il votato è morto davvero al rogo: il giullare vince solo così (regola 12).

Il service salva il rogo in sottofase `EXTRA` e controlla subito la vittoria. Se nessuno ha vinto, la partita
aspetta la richiesta di EXTRA.

### EXTRA: peste istantanea, poi vendetta o chiusura

In EXTRA la richiesta può essere di due tipi:
- **Sola PLAGUE**: istantanea come nel voto. Gli unti muoiono con `plague(table, actions, EXTRA)`, si controlla
  la vittoria con `executed` assente, e la sottofase resta EXTRA. Il carpentiere salvato dal rogo può morire
  di peste qui: sono due morti diverse (regola 10).
- **Vendetta o vuota**: chiude il giorno. `revenge(table, eliminated, actions)` valida la vendetta di Sam
  (regola 9: solo se il votato è Sam, una volta, su un altro vivo), poi si controlla la vittoria e si passa
  alla notte successiva. PLAGUE e REVENGE nella stessa richiesta sono rifiutati.

`ActionOptions` in EXTRA offre la PLAGUE e, solo se il votato è un Sam morto, la REVENGE.

### `anointedToday`: chi è unto oggi (rispetta la catena)

All'alba è unto il bersaglio della peste **di stanotte** (non bloccata), regola 10. Poi ogni peste del giorno
passa l'unzione ai vivi più vicini a destra e a sinistra (il tavolo è circolare, i morti si saltano). Il
risultato sono gli unti **ancora vivi**.

Il calcolo **rigioca la catena nell'ordine in cui è successa**, invece di guardare solo i vivi di adesso.
Perché: il rogo uccide il votato prima della EXTRA, e se la catena guardasse i vivi di adesso passerebbe
l'unzione attraverso di lui (sbagliato: quando la peste è avvenuta era ancora vivo). Quindi:
- i vivi all'alba sono quelli vivi ora più quelli morti **di giorno** in questo round (`deathSubphase` diverso
  da NIGHT);
- i morti del rogo (morti in EXTRA, e non per peste in EXTRA) restano vivi fino alla prima peste di EXTRA;
- ogni peste toglie il suo bersaglio dai vivi e aggiunge i due vicini vivi in quel momento.

Esempio: posti 1..6, la notte unge 2 (l'untore è 1). Di giorno, in VOTE, 2 muore di peste: unge 1 e 3. Poi
3 è giustiziato. In EXTRA gli unti sono `{1}`, non `{1, 4}`: l'unzione non passa per 3.

L'unzione **finisce al tramonto**: il giorno dopo `anointedToday` ricalcola tutto da zero. Non si salva un
flag "unto": si ricalcola dallo storico e dai vivi ogni volta.

### Vittoria dopo la notte (regola 45)

Il controllo della vittoria del mattino deve vedere le azioni della notte appena salvate. Un dorky che ha
indicato l'unico lupo stanotte è già nel branco per il controllo di stamattina. Per questo `GamePlayService`
rilegge il log dopo aver salvato la notte (`reload`). Il log letto prima del salvataggio non contiene le
azioni di stanotte.

### `ActionOptions`: cosa si può mandare adesso

`ActionOptions.of(table, subphase, eliminated, candidates)` dice al frontend cosa il master può
inviare, con i bersagli ammessi. I bersagli li prende da `targets()` del ruolo, la stessa lista su
cui la POST controlla il bersaglio (`validate`). Così c'è una sola fonte delle regole, e la lista non può
divergere da quello che il motore accetta davvero.

- Ogni `ActionOption` ha `required`: `false` vuol dire che si può omettere. Lo sceriffo può non
  sparare, e la vendetta di Sam è facoltativa.
- Il `VOTE` ha come attori **tutti** i votanti (anche i morti, alla prima votazione); nei ballottaggi
  votano i vivi che non sono candidati. Con un solo candidato rimasto non c'è voto.
- Il branco ha un solo attacco per notte: un `MAUL` (attori: i membri del branco che possono attaccare, ne agisce uno),
  oppure un `EXPLORE` o due `RAGE` del berserker. Se c'è `EXPLORE` o `RAGE` il `MAUL` non è obbligatorio.
  Il dorky fuori dal branco ha un `POINT` obbligatorio.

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
3. **Branco contro gli altri** (regola 14): il branco è `Table.inPack`; gli "altri" sono **tutti** i
   vivi fuori dal branco, anche giuda, illusionista e dorky non ancora entrato. Se il branco è più
   numeroso, vincono i lupi.
4. **Parità**: se il branco è pari agli altri, vincono i lupi solo se **nessuno** degli altri può
   ancora uccidere un lupo. Quelli che possono (`WOLF_KILLERS`): sceriffo, kamikaze, Sam, untore.

**Esempio: 1 lupo, 1 illusionista, 1 contadino → si continua** (1 contro 2). Perché: la vittoria in
parità vale perché il branco, votando insieme, non può più essere mandato al rogo. L'illusionista, il
giuda e il dorky fuori dal branco non votano con il branco in modo sicuro: l'illusionista e il dorky
non conoscono i lupi, il giuda ne conosce uno solo. Possono votare il lupo per sbaglio, quindi
contano tra gli altri. La loro fazione resta quella dei lupi: se il branco vince, vincono anche loro.
Prima erano esclusi dal conteggio (`NO_SIDE`), e qui vincevano subito i lupi.

Il controllo non dice da dove viene il risultato: `table` deve già riflettere le morti di stanotte
o di oggi. Il service lo chiama dopo aver applicato le morti.

Basta che siano **vivi**: nessuno dei quattro ha un potere "a una volta" (lo sceriffo spara ogni
notte, il kamikaze esplode quando muore, Sam e l'untore agiscono di giorno), quindi da vivi possono
sempre ancora uccidere un lupo.

## Veggente, medium e vittoria

- Il dorky fuori dal branco, quando punta (non bloccato), riceve una risposta al mattino: lupo se il
  bersaglio è lupo, berserker, esploratore o cucciolo (`CORE_PACK` o `PUPPY`, la stessa condizione che lo
  fa entrare nel branco). Perché: in MASTER_FREE la risposta la dà l'app, in privato, e il blocco
  dell'illusionista è già noto al mattino (rules.md MASTER_FREE A). Un dorky bloccato non riceve nulla,
  come un veggente bloccato.
- Il veggente usa `SeerBehavior.seenAsWolf(table, target)`. Lupo, berserker ed esploratore sono
  lupi. Il cucciolo è lupo solo se **può attaccare** stanotte (la prima notte da solo è "buono", e
  con un altro membro del branco vivo è "buono"). Il dorky è lupo se è nel branco; se non è ancora
  entrato lo è solo con l'impostazione `DORKY_SEEN_AS_WOLF`.
- Il medium (regola 44) vede sempre lupi il cucciolo e il dorky **morti**, anche se il dorky non è
  mai entrato nel branco; per gli altri morti usa `seenAsWolf`.
- `VictoryChecker`: il branco è `aliveInPack` (il cucciolo è sempre dentro). Gli "altri" sono tutti i
  vivi fuori dal branco. Nessun lupo né cucciolo vivo: vincono i villici (o il criceto).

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
- `Table` — la partita in memoria: round, posti, storico, impostazioni. Immutabile; `inPack`.
- `Vote` — un voto di giorno: votante e bersaglio.
- `ActionOption` — una cosa che il master può inviare ora: tipo, attori, bersagli, se è obbligatoria.
  La costruisce `ActionOptions.of(...)`, metodo statico: nessuna istanza.
- `VoteOutcome` — esito di un passo di voto: votato (o `null`), candidati, conteggi.
- `StakeOutcome` — esito del rogo: morti, azioni automatiche, se il votato è giustiziato.
- `Insight` — risposta privata di veggente o medium.
- `ResolvedAction` — azione notturna con l'esito (bloccata o no).
- `NightResult` — tutto ciò che è successo di notte.

Notte:
- `RoleBehavior` — interfaccia: azioni possibili, validazione del bersaglio, effetto di un ruolo.
- `Roles` — mappa `Role → RoleBehavior` (`EnumMap`).
- `NightState` — lavagna della notte: blocchi, protezioni, morti, visite, risposte, unto.
- `NightResolver` — valida tutta la notte, poi applica nell'ordine BLOCK → PROTECT → MAUL → INVESTIGATE → SHOT → PLAGUE → LOOK.
- `roles/PackBehavior` — il lupo: `MAUL`, e i bersagli del branco (`packTargets`).
- `roles/BerserkerBehavior` — sbrana, o furia (`RAGE` due volte, una sola per partita).
- `roles/ExplorerBehavior` — sbrana, o `EXPLORE` una volta per partita.
- `roles/PuppyBehavior` — sbrana solo quando `puppyMayAttack()`.
- `roles/DorkyBehavior` — punta (`POINT`) fuori dal branco; sbrana dentro.
- `roles/SeerBehavior` — il veggente investiga; `seenAsWolf(table, target)` è condiviso con il medium.
- `roles/KnightBehavior` — il cavaliere protegge; non due volte di fila (usa lo storico).
- `roles/SheriffBehavior` — lo sceriffo spara; può non sparare; chi colpisce un neutrale muore lui.
- `roles/MediumBehavior` — il medium chiede di un morto; non la prima notte.
- `roles/PlagueBehavior` — l'untore unge un vivo (anche se stesso).
- `roles/IllusionistBehavior` — l'illusionista blocca un altro vivo.
- `roles/NoNightPower` — ruoli senza potere: non mandano nulla.
- `roles/RoleChecks` — liste di posti condivise dai ruoli (vivi, vivi tranne se stesso). Package-private.

Giorno:
- `DayResolver` — voto (`vote`), rogo (`stake`), peste (`plague`), vendetta (`revenge`), unto del giorno (`anointedToday`).
- `VictoryChecker` — chi vince, se qualcuno, dopo notte o giorno.

## Validazione riusata da MASTER_FREE

`NightResolver` espone `checkAction`, `checkAtMostOneAttack` e `packMayAttack`: il service MASTER_FREE
controlla ogni conferma con le stesse regole del master, invece di copiarle. Il motore resta puro.
