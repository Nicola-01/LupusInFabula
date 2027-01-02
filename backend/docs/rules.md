# Regole del gioco: spec per la riscrittura del motore

Documento di lavoro per la riscrittura del motore di gioco nel nuovo backend (`backend/`).
Descrive le regole applicate dal vecchio codice, le confronta con il PDF e raccoglie le decisioni
ancora aperte. Le decisioni in sezione 12 sono prese e vanno seguite nell'implementazione.

Ogni regola cita la fonte: `file:riga` (percorso abbreviato, vedi sezione 0) oppure `PDF p. N`.
Le righe sono quelle del file al momento della stesura.

---

## 0. Abbreviazioni delle fonti

Vecchio backend: `/home/nicola/Desktop/LupusInFabula/src/main/java/it/unipd/dei/webapp/lupus/`, abbreviato con `old/`.

| Sigla | File |
|---|---|
| `GAPRR` | `old/rest/GameActionsPostRR.java` (motore notte e giorno, validazione, vittoria) |
| `GSURR` | `old/rest/GameStatusUpdateRR.java` (fine partita, round precedente, salta giorno) |
| `GCRR` | `old/rest/GameCreationPostRR.java` (creazione partita, cardinalita' ruoli) |
| `PGA` | `old/utils/PossibleGameActions.java` (bersagli validi) |
| `GRA` | `old/utils/GameRoleAction.java` (ruolo -> nome, tipo, azione) |
| `WF` / `RT` / `GPH` | `old/utils/WinFaction.java` / `RoleType.java` / `GamePhase.java` |
| `dao/X` | `old/dao/X.java` |
| `res/X` | `old/resource/X.java` |
| `GL` | `frontend/src/components/game/currentGame/gameLogic.js` |
| `SEED` | `src/main/database/02_populate_db.sql` |
| `SCHEMA` | `src/main/database/01_database_tables.sql` |
| `NRole`, `NAT`, `NGP`, `NGSP`, `NGA` | `backend/src/main/java/dev/busato/lupus/model/` : `Role.java`, `ActionType.java`, `GamePhase.java`, `GameSubPhase.java`, `GameAction.java` |
| `PDF p. N` | `hw1/WebApplication_HW1_LIFGroup.pdf`, sezione 1.1 (p. 2-4). La numerazione e' quella del PDF. |

Nel PDF, la sezione 1.1 occupa le pagine 2-4: regole di notte e di giorno a p. 2, votazione e vittoria a p. 3, tabella dei ruoli (Table 2) a p. 4.

---

## 1. Scopo e fonti

Questo documento e' la base per riscrivere il motore di gioco (notte, giorno, vittoria, comandi del master).

Fonti, in ordine di priorita' per le regole:
1. Vecchio codice (`GAPRR`, `GSURR`, `PGA`, `GRA`, DAO): e' il riferimento del comportamento. Le decisioni prese (sezione 2) lo confermano.
2. Tabella dei ruoli del nuovo backend (`NRole`) e seed del vecchio DB (`SEED`): descrivono l'intento dei ruoli. Spesso dicono piu' del PDF.
3. PDF p. 2-4: regole generali. Dove differisce dal codice, la differenza e' in sezione 9.
4. `GL`: dice quali azioni e bersagli la UI del master permette. Non e' la fonte della regola, ma mostra come il codice viene usato.

---

## 2. Decisioni gia' prese

Copiate come date. Non modificarle in questo documento.

- Le sezioni 3-8 descrivono il vecchio codice; le regole del nuovo motore sono quelle della sezione 12, che prevalgono. Fazioni come nel vecchio DB: illusionist e plague spreader neutrali, l'illusionist vince con i lupi (D9).
- D7: le azioni si salvano senza l'esito (le morti sono in game_player). Si salva anche "nessun bersaglio".
- D8: "torna al round precedente" cancella le azioni del round e annulla le morti di quel round.
- D10: lo stato dei poteri (dorky diventato lupo, unto, carpenter usato, ultimo protetto, poteri "una volta per partita") si ricava dal log delle azioni.
- Il giorno e' diviso in sottofasi salvate nel backend (voto, ballottaggio, azioni extra): ogni voto e' un'azione salvata quando arriva.
- MASTER_FREE: ogni giocatore invia la propria azione (confermata = definitiva); prima della conferma la scelta e' solo una bozza condivisa via WebSocket, non salvata. La fase si risolve quando ci sono tutte le azioni previste. I lupi scelgono insieme, in diretta, quale lupo attacca; poi solo quel lupo conferma attaccante e bersaglio, e gli altri suggeriscono soltanto. Eccezione: se attacca tutto il branco (mazzo senza illusionista e kamikaze, piu' di un lupo che puo' attaccare, nessun esploratore o berserker), tutti devono accordarsi sul bersaglio (regola 43). Gioco live: nessun limite al tempo di accordo, salvo il timer.
- Timer opzionale (impostazione della partita, durata regolabile, es. 5/10 minuti per fase): alla scadenza la fase si risolve forzatamente, le azioni mancanti = nessuna azione; il master puo' prorogare (+3 min) o farlo scadere subito.
- Il timer vale anche per le partite con il master, non solo MASTER_FREE.
- Sottofasi (enum `GameSubPhase` del nuovo backend): `NIGHT`, `VOTE`, `BALLOT_1`, `BALLOT_2`, `EXTRA` (al posto dei numeri 0/1/2 del vecchio codice).
- Motore: package `engine/` con una classe per ruolo (validazione + comportamento), uno stato della notte in memoria (`NightState`), `NightResolver` (ordine della notte) e `DayResolver`; classi pure, testate senza database.

---

## 3. Struttura di un round

### 3.1 Creazione e primo turno

- Il PDF (p. 3) richiede "at least five participants, one of whom will be the game-master": 4 giocatori + master. Il vecchio codice richiede 5 giocatori esclusi il master (`GCRR:129`, `160-162`). Il nuovo backend richiede 5 esclusi il master. Decisione M1 (sezione 12).
- Il master non e' un ruolo assegnabile (`GCRR:84`). Nel seed e' la riga `master` (`SEED:2`).
- Ogni ruolo selezionato ha cardinalita' tra 0 e `maxNumber` (`GCRR:318`; `NRole` campo `maxNumber`).
- Vincoli sul totale (non nel PDF), calcolati a `GCRR:326-328`, applicati a `GCRR:332-337`: buoni >= floor(N / 2.5) (`GCRR:326`); cattivi <= round(N / 3) (`GCRR:327`); cattivi >= max(round(N / 8), 1) (`GCRR:328`). Se il totale non rispetta i vincoli, la creazione fallisce (`GCRR:173`).
- I ruoli vengono assegnati a caso (`GCRR:262`).
- Stato iniziale della partita: rounds = 0, phase = notte (0), subphase = 0, who_win = -1 (`SCHEMA:87-98`).
- Il primo round e' il round 1: `currentRound = rounds == 0 ? 1 : rounds` (`GAPRR:139`). La prima notte e' la notte del round 1.

### 3.2 Notte N

- `phase = 0` (`GPH:15` NIGHT). Tutte le azioni notturne hanno `subphase = 0` (`GAPRR:1074`, `1088`, ecc.: valore fisso 0).
- Le azioni dei ruoli sono inviate in un'unica richiesta (vedi 3.5) e risolte insieme (sezione 5).
- Fine notte: `phase = DAY`, stesso round (`GAPRR:214-218`).
- Dopo la notte si controlla la vittoria (`GAPRR:192`).

### 3.3 Giorno N

- `phase = 1` (`GPH:20` DAY).
- Sottofasi (valori del vecchio codice, salvati in `action.subphase`):
  - voto: `votes_0`, salvato con subphase 0 (`GAPRR:264`, `409-428`);
  - ballottaggio 1: `votes_1`, subphase 1 (`GAPRR:266`, `274`, `446`);
  - ballottaggio 2: `votes_2`, subphase 2 (`GAPRR:276`, `284`);
  - azioni extra (Sam, untore) e azione del carpentiere: subphase uguale al numero di sottofasi di voto gia' fatte, cioe' 1, 2 o 3 (`GAPRR:266`, `276`, `286`, `313`, `332`, `562`).
- Nel nuovo backend le sottofasi sono l'enum `NGSP`: NIGHT, VOTE, BALLOT_1, BALLOT_2, EXTRA (`NGSP`). Il vecchio numero 0 corrisponde a VOTE nel giorno e a NIGHT di notte.
- Il campo `game.subphase` non viene mai scritto, quindi letto come 0 (`GAPRR:141`; `dao/UpdateGameDAO:24`, `29`).
- Fine giorno: `round = round + 1`, `phase = NIGHT` (`GAPRR:207-209`, `218`). Il nuovo round inizia con la notte.

### 3.4 Vittoria

- Il controllo vittoria avviene dopo ogni fase (`GAPRR:192`). Dettagli in sezione 7.

### 3.5 Formato delle richieste (vecchio codice)

Notte: `POST game/actions/<id>` con JSON che contiene la chiave `gameAction` (`res/GameAction.java:28`, `103-104`; parser `115-143`), con un array (o un singolo oggetto) di:
```
{ "player": "...", "role": "...", "target": "..." }
```
- Il parser cerca la chiave `gameAction` (`res/GameAction.java:115-143`). Tutti e tre i campi devono essere presenti (`res/GameAction.java:187-189`). `target` puo' essere stringa vuota, ma non null: una stringa vuota non passa la validazione dei bersagli.
- Il valore di `role` e' il nome del ruolo (`GRA`, campo name), non l'azione (es. `"plague spreader"`, non `"plague"`).

Giorno: `POST game/actions/<id>` con:
```
{ "votes_0": [...], "votes_1": [...], "votes_2": [...], "extraActions": [...] }
```
- `votes_*` e `extraActions` sono array di oggetti `{player, role, target}`.
- `votes_1` e' letto sempre (`GAPRR:173`). Il parser lancia EOF se la chiave manca, tranne per `extraActions` e `votes_2` (`res/GameAction.java:128-131`). Vedi domanda aperta sul frontend (sezione 11, Q41).
- Il controllo vittoria e lo stato di gioco sono sempre quelli descritti in 3.4.

Risposte (vecchio codice):
- Notte: `NightActionsResults` (`GAPRR:213`). Giorno: `DayActionsResults` (`GAPRR:207`).
- Vittoria: JSON `gameWin` con `message`, `winnerFaction` (numero, vedi sotto) e `players` (`res/VictoryMessage.java:77-93`).

### 3.6 Valori numerici del vecchio codice

| Enum | Valori | Fonte |
|---|---|---|
| `GamePhase` (phase) | NIGHT = 0, DAY = 1 | `GPH:15`, `GPH:20`; `SCHEMA:95` |
| `game.subphase` | 0..3 nel DB, sempre 0 in pratica | `SCHEMA:96`; `dao/UpdateGameDAO:24` |
| `WinFaction` (who_win) | NOT_FINISH = -1, FARMERS = 0, WOLVES = 1, HAMSTER = 2, JESTER = 3, DRAW = 10 | `WF:16-41`; `SCHEMA:93` |
| `RoleType` (type) | MASTER = -1, GOOD = 0, EVIL = 1, VICTORY_STEALER = 2, NEUTRAL = 3 | `RT:15-35`; `SCHEMA:67` |

Nel nuovo backend questi valori sono enum con nome (`NGP`, `NGSP`, `WinFaction`, `RoleType`, `NRole`).

---

## 4. Ruoli

Ci sono 20 ruoli in `NRole` (righe 13-145). Per ogni ruolo: tipo e fazione, quando agisce, azione (`NAT`), bersagli, effetto, interazioni, casi speciali.

Convenzioni:
- "Bersagli" dice se puo' scegliere se stesso e se puo' scegliere lo stesso bersaglio di due notti di seguito.
- "Nessun bersaglio": azione non inviata (`GL:162`) o non ammessa dal codice.
- Azione nel giorno = azione extra (non il voto).

### 4.1 Carpentiere (`carpenter`)

- Tipo GOOD, fazione FARMERS (`NRole:13-19`; `SEED:3`; `GRA:20` azione "last chance").
- Quando agisce: di giorno, quando viene votato, una volta per partita (`SEED:3`; `PDF p. 4`).
- Azione: `LAST_CHANCE`. Il bersaglio e' il carpentiere stesso (`GAPRR:562`).
- Effetto: se il carpentiere e' il giocatore votato e il potere non e' ancora usato, non muore, e non muore nessun altro per quel voto (`GAPRR:530-541`). Il potere e' automatico: il carpentiere non puo' rifiutarlo nel codice (`GAPRR:530-541`; PDF p. 4 "can refuse"; decisione M8, sezione 12).
- Potere usato: esiste un'azione `last chance` nella partita (`dao/CarpenterAbilityDAO:22`, `53`).
- Il controllo avviene dopo le azioni extra (`GAPRR:369`). Se un'azione extra ha gia' ucciso il carpentiere votato, il voto viene rifiutato (`GAPRR:358-367`).

### 4.2 Contadino (`farmer`)

- Tipo GOOD, FARMERS (`NRole:20-25`; `SEED:4`).
- Nessuna azione (`GRA:25` azione null).
- Per il veggente appare buono. `GL:11` elenca i ruoli visti come cattivi: berserker, dorky, esploratore, lupo (`GL:82-84`, `GL:116-119`).

### 4.3 Hobbit (`hobbit`)

- Tipo GOOD, FARMERS (`NRole:26-30`; `SEED:5`).
- Nessuna azione (`GRA:30`).
- Effetto passivo: se viene sbranato dai lupi e i lupi vivi sono piu' di 1, non muore (`GAPRR:968-985`; `PDF p. 4`).
- Conteggio dei lupi: `wolfCount()` conta lupi, berserker, esploratore, cucciolo-lupo e dorky-lupo vivi, all'inizio della notte (`GAPRR:1152-1170`).
- Se i lupi vivi sono 1 o meno, l'hobbit muore anche se protetto dal cavaliere (`GAPRR:978-983`). Vedi sezione 10, B11, e sezione 12.
- Non e' immune a berserker ed esploratore (`GAPRR:915-923`, `1083-1099`). Vedi M2 (sezione 9) e sezione 12.
- **Nuovo motore:** immune al branco se i lupi vivi sono piu' di uno, anche a esploratore e berserker; con un solo lupo vivo puo' essere sbranato, ma il cavaliere lo protegge (sezione 12, regole 2 e 7).

### 4.4 Kamikaze (`kamikaze`)

- Tipo GOOD, FARMERS (`NRole:31-37`; `SEED:6`).
- Nessuna azione inviata: la sua azione e' passiva (`GRA:35` "blowup"; `PGA:98-106` esclude kamikaze dalle azioni).
- Effetto: se e' attaccato di notte (azione maul, rage o explore su di lui) e non e' bloccato dall'illusionista, fa esplodere l'attaccante: muore il lupo che l'ha attaccato (`GAPRR:1045-1067`, `878-879`, `1061`). Il kamikaze muore se l'attacco lo uccide (`GAPRR:976`).
- L'attaccante e' cercato tra le azioni di ruoli `wolf`, `explorer`, `puppy` e `dorky` (se lupo). Il `berserker` non e' tra questi (`GAPRR:1052-1059`). Vedi sezione 10, B7.
- Il cavaliere non blocca l'esplosione (`GAPRR:1045-1049`).
- Nel PDF: "If it's attacked during night, kills the wolf that has attacked" (`PDF p. 4`). La parte mancante, "(wolf bombarder can defuse the bomb)" (`PDF p. 4`), non e' implementata nel vecchio codice: vedi M3 (sezione 9).
- **Nuovo motore:** se muore di notte uccide tutti quelli che sono andati a casa sua; si disinnesca solo con il lupo artificiere (sezione 12, regola 3; `new-roles.md`).

### 4.5 Cavaliere (`knight`)

- Tipo GOOD, FARMERS (`NRole:38-44`; `SEED:7`).
- Quando agisce: ogni notte, da subito (round 1 incluso).
- Azione: `PROTECT`.
- Bersagli: giocatori vivi. Non puo' scegliere lo stesso bersaglio della notte precedente (`PGA:345-346`; `dao/LastPlayerProtectedByKnightDAO:22`, `61-63`). Puo' scegliere se stesso: il codice fa `return` prima del controllo "non se stesso" (`PGA:345-346` contro `PGA:349-350`). La descrizione del ruolo dice il contrario (`NRole:42-44`; `SEED:7`). Bug B23 (sezione 10).
- Effetto: il bersaglio non muore per il branco (maul) (`GAPRR:927-950`, `968-972`).
- Il cavaliere protegge solo dal branco (`GAPRR:927-972`).
- Non protegge da: esploratore (`GAPRR:914-923`), berserker (`GAPRR:1081-1101`), sceriffo (`GAPRR:1018-1041`), kamikaze (vedi 4.4). Il PDF non dice nulla su questi casi, la descrizione del ruolo dice "from being mauled by wolves" (`NRole:42-43`).
- Protegge l'hamster ma lo fa morire: "se il guardiano lo protegge muore" (`GAPRR:945-948`; `SEED:19`).
- Non protegge dall'untore (`SEED:7`: "does not protect against anointing").
- Se il bersaglio e' lo stesso della notte precedente la notte viene rifiutata (`GAPRR:927-935`).
- Se il cavaliere e' bloccato dall'illusionista, la protezione non vale (`GAPRR:872-888`).
- **Nuovo motore:** il cavaliere protegge anche l'hobbit, anche con un solo lupo vivo (sezione 12, regola 7).
- **Nuovo motore:** puo' proteggere anche se stesso; resta il divieto di proteggere la stessa persona (se stesso incluso) due notti di fila.

### 4.6 Massone (`mason`)

- Tipo GOOD, FARMERS, maxNumber 2 (`NRole:45-50`; `SEED:8`).
- Nessuna azione (`GRA:45` azione null).
- Nel mazzo: 0 oppure 2 massoni (`minNumber` 2); con `LARGER_ROLE_NUMBER` la mano distribuita non contiene mai un massone solo.
- Non e' nella tabella dei ruoli del PDF (`PDF p. 4`). Il codice lo ha senza effetti: se esiste nel nuovo gioco, decisione in sezione 12.

### 4.7 Medium (`medium`)

- Tipo GOOD, FARMERS (`NRole:51-57`; `SEED:9`).
- Quando agisce: da subito dopo la prima notte, cioe' non nella notte 1 (`GAPRR:1106`, `1358`, `1368`; `SEED:9`).
- Azione: `LOOK`. Bersagli: il PDF e `SEED:9`/`NRole` dicono solo giustiziati; il codice accetta qualunque morto (`PGA:333-334`). Se non ci sono morti, il medium non agisce (`PGA:288-290`; `GAPRR:1359`).
- Effetto previsto: registrare un'azione `look` su un morto. Bug B2: il codice non lo registra mai, perche' il controllo e' dentro il blocco dei bersagli vivi (`GAPRR:910`, `1105-1113`).
- Nel PDF: "Can ask if the player burned is a wolf or not" (`PDF p. 4`). Decisione in sezione 12.
- **Nuovo motore:** il medium guarda qualunque morto, in qualunque fase (notte o giorno), ma non nella prima notte; in MASTER_FREE la risposta la da' l'app al mattino (sezione 12, regola 11 e MASTER_FREE A).

### 4.8 Sam (`sam`)

- Tipo GOOD, FARMERS (`NRole:58-64`; `SEED:10`).
- Quando agisce: di giorno, solo se viene votato (`GAPRR:311`: il giocatore votato deve avere ruolo `sam`).
- Azione: `REVENGE` (`GRA:55`).
- Bersagli: giocatori vivi, tranne Sam (`PGA:208-213`). Ammesso anche un bersaglio gia' morto? No: la lista esclude i morti.
- Effetto: il bersaglio muore subito, prima dell'esito del voto (`GAPRR:311-317`).
- Azione facoltativa: se non la invia, non succede nulla (`GAPRR:297-347`, nessun controllo di completezza nel giorno).
- Descrizione del ruolo: "If Sam should die during the day (for any reason...)" (`NRole:62-63`; `SEED:10`). Il codice fa agire Sam solo se viene votato. Decisione in sezione 12.
- Nel PDF: "If it's voted out can kill another player" (`PDF p. 4`).
- Il controllo di validita' di Sam usa un indice fisso (`PGA:437-439`). Vedi sezione 10, B13.

### 4.9 Veggente (`seer`)

- Tipo GOOD, FARMERS (`NRole:65-71`; `SEED:11`).
- Quando agisce: ogni notte, da subito.
- Azione: `INVESTIGATE`.
- Bersagli: giocatori vivi, tranne il veggente (`PGA:349-350`).
- Effetto: il veggente vede se il bersaglio e' lupo o no. Il codice registra solo l'azione (`GAPRR:1003-1009`). Il master risponde con un cenno (`PDF p. 2`: "Master nods").
- Se il bersaglio e' l'hamster, l'hamster muore (`GAPRR:1011-1014`; `SEED:11`: "the seer remains uninformed").
- L'hamster muore anche se il veggente lo sonda: l'azione del veggente non viene annullata.
- **Nuovo motore:** in MASTER_FREE la risposta (lupo / non lupo) la da' l'app, in privato, al mattino (sezione 12, MASTER_FREE A).
- **Nuovo motore:** il veggente che sonda il criceto riceve la risposta normale (non lupo) e il criceto muore.

### 4.10 Sceriffo (`sheriff`)

- Tipo GOOD, FARMERS (`NRole:72-78`; `SEED:12`).
- Quando agisce: ogni notte, da subito.
- Azione: `SHOT`. Puo' non sparare: la scelta "No shot" non viene inviata (`PGA:269-270`; `GL:162`).
- Bersagli: giocatori vivi, tranne lo sceriffo (`PGA:349-350`), oppure "No shot".
- Effetto (`GAPRR:1018-1041`):
  - se il bersaglio ha tipo EVIL (1) o VICTORY_STEALER (2): muore il bersaglio (lupi, giuda, criceto, giullare);
  - se il bersaglio ha tipo GOOD (0) o NEUTRAL (3): muore lo sceriffo (villici, illusionista, untore).
- Non e' bloccato dalla protezione del cavaliere (nessun controllo in `GAPRR:1018-1041`).
- Se bloccato, non fa nulla (`GAPRR:872-888`).
- Nel PDF: "if it's not a wolf it will die" (`PDF p. 4`). Il PDF e' ambiguo ("it"). `SEED:12`: lupi e vittoria-rubata muoiono; se e' un villico muore lo sceriffo. Il codice tratta anche i neutrali (illusionista, untore) come non-lupo (muore lo sceriffo). Decisione in sezione 12.

### 4.11 Berserker (`berserker`)

- Tipo EVIL, fazione WOLVES (`NRole:79-86`; `SEED:13`).
- Quando agisce: ogni notte finche' e' vivo (`PGA:296-301`). Nessun controllo "una volta per partita" nel codice. La descrizione del ruolo dice "one time" (`NRole:83-84`; `SEED:13`). Vedi sezione 10, B6.
- Azione: `RAGE`. Puo' inviare due azioni nella stessa notte (due bersagli). Il secondo bersaglio e' "No rage" come opzione (`PGA:296-301`), ma l'opzione non viene inviata (`GL:162`) e non passa la validazione (rifiuto: `PGA:296-301`, `422-423`).
- Bersagli: giocatori vivi, non lupi (il berserker e' nella lista lupi: `PGA:112`), non se stesso (`PGA:349-350`).
- Effetto (`GAPRR:1081-1101`):
  - il bersaglio muore se non e' il criceto (`GAPRR:1083`);
  - il berserker ignora la protezione del cavaliere (`GAPRR:1081-1101` non controlla la protezione; PDF p. 4);
  - con due furie su bersagli non criceto (`berserker_count == 2`) muoiono i due bersagli e il berserker (`GAPRR:1091-1094`). Il criceto non conta nel contatore: vedi sezione 10, B8;
  - con un solo bersaglio valido il berserker sopravvive (`GAPRR:1095-1097`). Decisione in sezione 12.
- Conteggio lupi: il berserker e' contato come lupo (`GAPRR:1158-1160`).
- Nel branco la scelta del berserker va fatta dal lupo designato (`GL:122-135`, `157-161`).
- **Nuovo motore:** con un bersaglio e' un attacco normale del branco (non muore, non consuma la furia); con due e' la furia, una volta per partita: uccide entrambi superando la protezione del cavaliere, e il berserker muore quella notte (sezione 12, regola 8).

### 4.12 Dorky (`dorky`)

- Tipo EVIL, fazione WOLVES (`NRole:87-94`; `SEED:14`).
- Quando agisce: ogni notte, finche' non e' diventato lupo (`GAPRR:991`). Da lupo, agisce con il branco (`GAPRR:1496-1506`).
- Azione: `POINT` (da non lupo). Diventato lupo: `MAUL` (`GAPRR:1496-1506`).
- Bersagli: giocatori vivi, non se stesso (`PGA:349-350`). Se e' lupo, non puo' scegliere altri lupi (`PGA:352-354`).
- Effetto da non lupo: registra il puntamento (`GAPRR:991-1000`). Nessun effetto immediato. Il puntamento non viene annullato da una morte del dorky stesso.
- Diventa lupo se (`dao/IsDorkyAWolfDAO:74-106`):
  - almeno un bersaglio e' lupo, cucciolo (anche se non e' lupo), esploratore o berserker (`dao/IsDorkyAWolfDAO:84-92`);
  - oppure non ci sono lupi vivi tra lupo, cucciolo, esploratore, berserker (`dao/IsDorkyAWolfDAO:95-106`). Il cucciolo conta anche se non e' lupo.
- Il puntamento di una notte cambia lo stato solo dalla notte dopo: la mappa delle azioni e' calcolata prima di salvare i puntamenti (`GAPRR:846` contro `GAPRR:1119`). Il flag `dorkyIsWolf` nei risultati e' calcolato dopo (`GAPRR:1127`).
- Il puntamento bloccato dall'illusionista viene contato lo stesso (`GAPRR:889-891`; `dao/IsDorkyAWolfDAO:74-92`). Vedi sezione 10, B3.
- Nel PDF: "Every night can ask if a player is a wolf and if it is, it can join the group" (`PDF p. 4`). La regola "ultimo lupo" non c'e' nel PDF (`SEED:14` e `IsDorkyAWolfDAO:95-106` si'). Decisione in sezione 12.
- **Nuovo motore:** in MASTER_FREE la risposta la da' l'app, in privato, al mattino (sezione 12, MASTER_FREE A).

### 4.13 Esploratore (`explorer`)

- Tipo EVIL, fazione WOLVES (`NRole:95-101`; `SEED:15`).
- Quando agisce: una volta per partita, con azione `EXPLORE`. Dopo, e' un lupo normale (`MAUL`).
- Uso una volta: esiste almeno una riga `explore` nella partita (`dao/IsExplorerAWolfDAO:22`, `59`). Vedi sezione 10, B3 (anche le righe bloccate contano).
- Bersagli: giocatori vivi non lupi (l'esploratore e' nella lista lupi: `PGA:113-114`), non se stesso.
- Effetto della prima azione: uccide il bersaglio, tranne il criceto (`GAPRR:914-923`). Ignora la protezione del cavaliere e l'hobbit (nessun controllo in `GAPRR:914-923`). Il PDF dice "ignoring other effects" (`PDF p. 4`), ma non dice se questo include l'immunita' del criceto: il codice la mantiene. Decisione in sezione 12.
- Dopo l'uso, la sua azione e' un attacco del branco (`MAUL`): `GAPRR:1445-1451`, `1518-1526`.
- Conta come lupo (`GAPRR:1158-1160`, `1246-1247`) e come azione unica del branco (`GAPRR:1245-1264`).
- **Nuovo motore:** l'esploratore non uccide un hobbit quando ci sono piu' lupi vivi (sezione 12, regola 2).

### 4.14 Giuda (`giuda`)

- Tipo EVIL, fazione WOLVES (`NRole:102-107`; `SEED:16`).
- Nessuna azione (`GRA:85`).
- Vince con i lupi (`SEED:16`).
- Nel calcolo della vittoria non conta come lupo nel rapporto di maggioranza (`GAPRR:1629-1630`, `1645-1651`). Il PDF (p. 4) lo dice lupo. Decisione in sezione 12.
- Non e' nel branco per i bersagli (`PGA:109-119`): i lupi possono sbranarlo.
- Per il veggente e' un contadino: non e' nella lista dei ruoli visti come cattivi (`GL:11`; `PDF p. 4`; `GL:82-84`).
- Lo sceriffo lo uccide, perche' e' di tipo EVIL (`GAPRR:1026`).
- **Nuovo motore:** nel conteggio della vittoria conta tra gli altri, contro il branco; conosce un lupo del branco iniziale (scelto con `hash(id della partita) mod numero di lupi`, lupi ordinati per posto) e ne vede il ruolo esatto; se quel lupo muore non ne scopre un altro (sezione 12, regola 16).

### 4.15 Cucciolo (`puppy`)

- Tipo EVIL, fazione WOLVES (`NRole:108-115`; `SEED:17`).
- Non lupo: non ha azione (`PGA:279-280`; `GAPRR:1294-1304`: un'azione del cucciolo non lupo e' rifiutata). Per il veggente e' un villico (`PDF p. 4`).
- Diventa lupo se non ci sono altri lupi vivi (lupo, berserker, esploratore, dorky-lupo) (`dao/IsPuppyAWolfDAO:24`, `73-83`).
- Da lupo: azione `MAUL` (`GAPRR:1441-1444`, `1467-1478`, `1508-1515`).
- Conta come lupo (`GAPRR:1163-1166`).
- Il cucciolo e' sempre tra i lupi per i bersagli, anche se non e' lupo: i lupi non possono sbranarlo (`PGA:113-116`).
- Nel seed: "he cannot be mauled on the first night he is alone" (`SEED:17`). Non c'e' nel codice. Decisione in sezione 12.
- **Nuovo motore:** la prima notte in cui e' l'ultimo lupo non puo' sbranare (sezione 12, regola 18).

### 4.16 Lupo (`wolf`)

- Tipo EVIL, fazione WOLVES (`NRole:116-121`; `SEED:18`).
- Azione collettiva: il branco sceglie un bersaglio, e uno dei lupi (il designato) lo attacca. Nel codice: una sola azione del branco per notte (`GAPRR:1245-1264`); l'ordine nell'array e' verificato solo per le furie (B10).
- Nella UI il designato e' obbligatorio (`GL:122-135`, `GL:157-161`). Il backend accetta qualsiasi lupo vivo come attaccante (`PGA:293-294`, `418`). Decisione in sezione 12 (MASTER_FREE).
- Bersagli: giocatori vivi non lupi (`PGA:352-354`).
- Effetto (`GAPRR:952-987`): il bersaglio muore se non e' protetto dal cavaliere, non e' criceto, non e' hobbit. Con hobbit: muore solo se i lupi vivi sono 1 o meno.
- Attaccante = l'ultimo lupo/cucciolo/esploratore/dorky-lupo trovato tra le azioni con quel bersaglio (`GAPRR:957-966`).
- Nel PDF (p. 2): i lupi scelgono la preda e poi chi la attacca.
- **Nuovo motore:** in MASTER_FREE il lupo che attacca conferma da solo attaccante e bersaglio; gli altri lupi suggeriscono in diretta (bozza) e non confermano. Se attacca tutto il branco (regola 43), tutti i lupi vivi confermano la stessa vittima (sezione 12, MASTER_FREE B).

### 4.17 Criceto (`hamster`)

- Tipo VICTORY_STEALER, fazione HAMSTER (`NRole:122-127`; `SEED:19`).
- Nessuna azione (`GRA:100`).
- Muore di notte solo se: sondato dal veggente (`GAPRR:1011-1014`), protetto dal cavaliere (`GAPRR:945-948`), oppure colpito dallo sceriffo (`GAPRR:1026`, che pero' contrasta con il PDF, sezione 9).
- E' immune a sbranamento (`GAPRR:968-970`), esploratore (`GAPRR:915`) e berserker (`GAPRR:1083`).
- Vince se W - N = 0 e il criceto e' vivo (`GAPRR:1645-1646`, vedi sezione 7). PDF p. 4: "wins if it survives with villagers".
- **Nuovo motore:** il veggente che sonda il criceto riceve la risposta normale (non lupo) e il criceto muore.

### 4.18 Giullare (`jester`)

- Tipo VICTORY_STEALER, fazione JESTER (`NRole:128-132`; `SEED:20`).
- Nessuna azione (`GRA:105`).
- Vince da solo se viene votato al rogo (`GAPRR:1642-1643`; `dao/IsJesterVotedOutDAO`). PDF p. 4: "wins alone if it's burned".
- Il controllo e' il primo della lista vittoria (`GAPRR:1642`). Vedi sezione 7 e bug B5 (sezione 10).
- **Nuovo motore:** vince solo se votato e giustiziato, non per la peste (sezione 12, regola 12).

### 4.19 Illusionista (`illusionist`)

- Tipo NEUTRAL, fazione WOLVES (`NRole:133-137`; `SEED:21`: type 3, with_who_wins 1). Decisione D9. Il PDF lo dice villico (`PDF p. 4`).
- Quando agisce: ogni notte, da subito.
- Azione: `BLOCK`.
- Bersagli: giocatori vivi, non se stesso (`PGA:349-350`).
- Effetto (`GAPRR:864-901`): per il bersaglio, si cancella l'azione del ruolo del bersaglio (la prima azione con quel ruolo nella notte). L'azione annullata viene salvata con `blocked = true` (`GAPRR:889-891`). Il blocco viene salvato anche come riga dell'illusionista (`GAPRR:897`).
- Se il bersaglio e' il kamikaze, il suo potere di esplosione e' annullato (`GAPRR:878-879`, `1061`).
- Limiti del codice (vedi sezione 10, B4): cancella la chiave sbagliata per dorky-lupo ed esploratore-lupo; per il lupo funziona solo se il designato e' un `wolf`.
- Conteggio: e' in W (fazione lupi) ma anche in N, quindi non conta nel rapporto (`GAPRR:1631-1632`).
- L'impostazione `illusionistBlock` (il bersaglio non sa di essere bloccato) non e' implementata (`SEED:26`). Decisione in sezione 12.
- **Nuovo motore:** nel conteggio della vittoria conta tra gli altri, contro il branco (sezione 12, regola 14).

### 4.20 Untore (`plague spreader`)

- Tipo NEUTRAL, fazione FARMERS (`NRole:138-145`; `SEED:22`: type 3, with_who_wins 0). Il PDF lo dice villico (`PDF p. 4`).
- Quando agisce: ogni notte, da subito.
- Azione notte: `PLAGUE`. Bersagli: giocatori vivi, incluso se stesso (`PGA:340-342`). Il bersaglio e' "unto".
- Azione giorno: in estensione `extraActions` con ruolo `plague spreader`. Bersagli: prima l'unto, poi tutti i vivi (`PGA:215-227`). Il codice non controlla i vicini (decisione in sezione 12).
- Puo' colpire se stesso (`PGA:216-227`, `340-342`).
- Effetto notte: registra l'unto (`GAPRR:1070-1077`).
- Lo stato "unto" = il bersaglio dell'azione `plague` del round corrente (`dao/PlayerWithPlagueInGameDAO:19`; `GAPRR:70`). La query gira solo se c'e' un'azione dell'untore.
- Effetto giorno (`GAPRR:319-356`):
  - se l'untore invia azioni extra, almeno una deve colpire l'unto (`GAPRR:328-356`);
  - se l'untore non invia azioni extra la richiesta e' valida e l'unto sopravvive (`GAPRR:298`, `301`, `349-355`);
  - l'untore votato puo' comunque agire (`GAPRR:319-337`);
  - l'untore vivo ma con unto morto non ha bersagli (`PGA:215-220`);
  - il giocatore votato non puo' morire anche per un'azione extra (`GAPRR:358-367`).
- Il PDF dice che chi risponde "si'" o "no" muore, e i due vicini subiscono lo stesso (`PDF p. 4`). Nel codice la morte dell'unto avviene solo se l'untore la registra. Decisione in sezione 12.
- Un untore bloccato non unge (`GAPRR:872-888`), ma l'unto di notte viene letto dalla riga bloccata (`dao/PlayerWithPlagueInGameDAO:19`). Vedi sezione 10, B3.
- ~~Q42 Untore, vicini di posto~~: deciso, passa al vivo piu' vicino (sezione 12, regola 10).

---

## 5. Ordine di risoluzione della notte

Ordine del vecchio codice (`GAPRR:handleNightPhase` a `842`, con le verifiche prima a `1187`). Ogni passo elenca la riga in cui avviene.

Verifiche prima degli effetti (`correctnessOfNightActions`, `GAPRR:1187-1407`):
1. Ogni giocatore e ogni bersaglio appartengono alla partita (`GAPRR:1197-1223`). I morti non hanno azioni (`GAPRR:1335`, `1466`).
2. Ogni azione e' valida per ruolo e bersaglio (`PGA:407-449`, chiamato a `GAPRR:1226-1242`). Gli unici rifiuti ammessi sono "No shot" (`PGA:269-270`) e "No rage" (`PGA:296-301`).
3. Lupo, esploratore o berserker: al massimo un'azione del branco (`GAPRR:1245-1264`), il berserker fino a due (`GAPRR:1266-1292`).
4. Cucciolo non lupo: nessuna azione (`GAPRR:1294-1304`).
5. Conteggio: il numero di azioni deve essere uguale ai ruoli con effetto vivi meno i lupi vivi piu' una azione del branco (`GAPRR:1370-1403`). Con due rage: piu' due. Esclusi dai "ruoli con effetto": kamikaze, cucciolo non lupo, sam, carpentiere, medium (salvo `GAPRR:1355-1361`: conta solo se non e' la notte 1 e ci sono morti) e sceriffo se non ha sparato (`GAPRR:1306-1310`, `1322-1354`).

Effetti (`handleNightPhase`, `GAPRR:842-1144`):

1. Costruzione della mappa azioni: ogni bersaglio ha un flag per ogni azione. Solo le azioni di giocatori vivi contano (`GAPRR:1422-1534`, `1466`). Casi speciali: dorky-lupo riceve `maul` (`GAPRR:1496-1506`); cucciolo-lupo riceve `maul` (`GAPRR:1508-1515`); esploratore gia' usato riceve `maul` (`GAPRR:1517-1526`, `1445-1451`).
1b. Rivalidazione di ogni azione (`GAPRR:851-862`); se fallisce il metodo ritorna false senza messaggio.
2. Illusionista (`GAPRR:864-901`): per ogni bersaglio con `block`:
   - se il bersaglio e' kamikaze, segna `isKamikazeBlocked` (`GAPRR:878-879`);
   - cancella l'azione del ruolo del bersaglio (la prima trovata) sul suo bersaglio (`GAPRR:882-894`);
   - salva la riga bloccata e la riga dell'illusionista (`GAPRR:889-891`, `897`).
3. Per ogni bersaglio vivo (`GAPRR:904-1115`). L'ordine dei bersagli e' quello del `HashMap`: non cambia il risultato, perche' le morti sono raccolte e applicate alla fine (`GAPRR:1122-1125`) e le verifiche usano lo stato di inizio notte (`GAPRR:117`).
   1. Esploratore, azione `explore`: uccide il bersaglio, tranne il criceto (`GAPRR:914-923`).
   2. Cavaliere, azione `protect`: se il bersaglio e' quello della notte precedente, la notte viene rifiutata (`GAPRR:927-935`). Altrimenti salva la protezione; se il bersaglio e' criceto, muore (`GAPRR:937-948`).
   3. Lupi, azione `maul`: il bersaglio muore se non protetto, non criceto, non hobbit; oppure se hobbit e lupi vivi <= 1 (`GAPRR:952-987`).
   4. Dorky, azione `point`: registra il puntamento se il dorky non e' lupo (`GAPRR:989-1000`).
   5. Veggente, azione `investigate`: registra; se il bersaglio e' criceto, muore (`GAPRR:1002-1016`).
   6. Sceriffo, azione `shot`: se il bersaglio e' EVIL o VICTORY_STEALER, muore il bersaglio; altrimenti muore lo sceriffo (`GAPRR:1018-1041`).
   7. Kamikaze, se il bersaglio e' kamikaze, attaccato (maul/rage/explore/puppy) e non bloccato: muore l'attaccante trovato (`GAPRR:1043-1067`).
   8. Untore, azione `plague`: registra; l'unto diventa il bersaglio (`GAPRR:1069-1077`).
   9. Berserker, azione `rage`: se il bersaglio non e' criceto, registra e uccide il bersaglio; al secondo, muore anche il berserker (`GAPRR:1079-1101`).
   10. Medium, azione `look`: registrata solo se il bersaglio e' vivo, cioe' mai (`GAPRR:1103-1113`, `910`). Vedi B2.
4. Inserimento delle azioni (`GAPRR:1119-1121`), poi delle morti (`GAPRR:1122-1125`) e dei risultati (`GAPRR:1127-1128`). Ogni DAO usa una connessione nuova (`GAPRR:1120`, `1123`), quindi non c'e' transazione: un errore a meta' (catch `GAPRR:1130-1140`) lascia scritture parziali.
5. Controllo vittoria (`GAPRR:192`).

Nota: le morti usano il `deadPlayers` di inizio notte (`GAPRR:117`). Un giocatore ucciso nella stessa notte conserva quindi la sua azione: l'effetto viene applicato comunque. Le azioni sono valutate sullo stato di inizio notte (`GAPRR:117`), quindi l'ordine di conferma delle azioni non conta.

Nota (bassa priorita'): `getActionsMap` puo' restituire null (`GAPRR:1484-1491`) e `handleNightPhase` non lo controlla (`GAPRR:865`); in pratica e' irraggiungibile.

---

## 6. Il giorno

Ordine del vecchio codice (`handleDayPhase`, `GAPRR:255-401`):

1. Voto (`GAPRR:263-264`, `409-428`):
   - votano tutti i giocatori, anche i morti (`PGA:188-205`; PDF p. 3: "All players, including ghosts");
   - non si puo' votare se stessi (`PGA:199`). Nessuna astensione: il voto deve essere un altro giocatore vivo (`PGA:199`);
   - ogni votazione salva azioni `VOTE` con la sottofase corrente: 0 voto, 1 ballottaggio 1, 2 ballottaggio 2; il contatore cresce dopo ogni votazione (`GAPRR:265`, `276`, `286`, `418`, `446`);
   - doppio voto rifiutato (`GAPRR:600-623`);
   - la lista dei voti deve coincidere con la lista dei giocatori in ordine alfabetico, ma e' accettato anche un prefisso (`GAPRR:590-623`). Vedi B17.
2. Conteggio (`votesResult`, `GAPRR:469-514`):
   - ordina i conteggi;
   - se il secondo ha 0 voti, vince il primo (`GAPRR:481-484`);
   - al voto: il primo + il secondo + tutti quelli con lo stesso conteggio del secondo (`GAPRR:486-509`). Possono quindi essere piu' di due. PDF p. 3: solo due sospettati. Decisione in sezione 12.
   - al ballottaggio: il primo; se pari al secondo, anche il secondo e i pari (`GAPRR:491-509`).
3. Se c'e' un solo sospettato, e' il votato (`GAPRR:268-269`).
4. Ballottaggio 1 (`GAPRR:272-279`): votano i vivi non candidati (`GAPRR:681-693`; `GL:294-296`). Vincono i votati nel conteggio del ballottaggio (`votesResult(true)`).
5. Ballottaggio 2 (`GAPRR:282-289`): stesso meccanismo, sui pareggi del ballottaggio 1.
6. Se il ballottaggio 2 e' ancora pari: `notVote = true`, il giorno finisce subito senza salvare i voti e senza uccidere nessuno. Nemmeno le azioni extra vengono validate o salvate. La vittoria dei lupi e' decisa in 7 (`GAPRR:291-292`, `1651`). Vedi B14 e sezione 12.
7. Azioni extra (`GAPRR:297-347`):
   - validate con `isValidAction(extra=true)` (`GAPRR:298`, `738-774`, `PGA:436-446`);
   - se il votato e' Sam, Sam puo' uccidere un bersaglio (`GAPRR:311-317`);
   - l'untore puo' inviare uno o piu' bersagli (`GAPRR:319-337`);
   - ogni altro ruolo: errore `NOT_VALID_ACTION` (`GAPRR:338-346`).
8. Controllo untore (`GAPRR:349-356`): se ci sono azioni dell'untore, almeno una deve colpire l'unto. L'unto e' quello del round corrente (`PlayerWithPlagueInGameDAO`, `GAPRR:70`); la query gira solo se c'e' un'azione dell'untore.
9. Controllo voto (`GAPRR:358-367`): il votato non deve essere morto per un'azione extra di questo giorno (`GAPRR:104-113`).
10. Esito del voto (`GAPRR:369`, `530-541`, `556-576`):
   - se il votato e' carpentiere e il potere non e' usato, sopravvive, e l'azione `last chance` viene salvata (`GAPRR:532-535`, `562-564`). La riga `last chance` e' inserita subito con `InsertIntoActionDAO` (`GAPRR:563`), non in `insertActions`;
   - altrimenti muore.
11. Salvataggio: prima le azioni (`GAPRR:371-373`), poi le morti (`GAPRR:375-377`).

Sam e l'untore nel giorno: `PGA:188-227` costruisce le loro liste. Se Sam e' morto, non c'e' la voce `sam` (`PGA:188`). Se l'unto e' morto, non c'e' la voce dell'untore (`PGA:216-220`). Vedi B13.

Ordine dei turni di voto: il PDF dice "starting with the one to the left of the one who died first and proceeding clockwise" (`PDF p. 3`). Il codice non lo verifica (ordina per nome, `GAPRR:604-607`). Vedi M5 in sezione 9 e sezione 12.

Alla fine del giorno: round + 1, fase notte (`GAPRR:207-209`).

**Nuovo motore:** nessun controllo sull'ordine dei voti, ogni voto si salva all'arrivo (sezione 12, regola 5); timer per sottofase (regola 4); pareggio al secondo ballottaggio senza stallo, muore uno a caso tra i pari (regola 13); timer scaduto in MASTER_FREE: voto a caso tra i bersagli validi (MASTER_FREE C).

---

## 7. Vittoria

Controllo in `isAVictory` (`GAPRR:1593-1656`). Eseguito dopo la notte e dopo il giorno (`GAPRR:192`).

Definizioni:
- W = giocatori vivi con fazione WOLVES. Include giuda, illusionista, cucciolo e dorky anche se non sono ancora lupi (`GAPRR:1613-1622`, `1617-1618`; `SEED:14-21`).
- N = giuda vivi + illusionista vivi (`GAPRR:1629-1632`).
- T = tutti i giocatori vivi, di tutte le fazioni (contadini, lupi, criceto, giullare), incluso l'untore che e' FARMERS (`GAPRR:1636-1638`; `SEED:22`).

Ordine dei controlli (il primo che vale vince):
1. Giullare votato al rogo: JESTER (`GAPRR:1642-1643`; `dao/IsJesterVotedOutDAO`, vedi B5).
2. W - N = 0 e criceto vivo: HAMSTER (`GAPRR:1645-1646`).
3. W - N = 0: FARMERS (`GAPRR:1648-1649`).
4. W - N >= T - W, oppure pareggio al ballottaggio 2 (`notVote`): WOLVES (`GAPRR:1651-1652`).
5. Altrimenti nessuna vittoria: il gioco continua (`GAPRR:1655`).

Note:
- `RT.EVIL.getType()` vale 1, come `WF.WOLVES.getId()`: il codice usa `roleTypeCardinality.getOrDefault(RoleType.EVIL.getType(), 0)` (`GAPRR:1651`). Il conteggio funziona per coincidenza (vedi B21).
- La lista dei vincitori include tutti i membri della fazione, anche morti (`GAPRR:1617-1620`). Il giullare e' controllato per esistenza senza controllo di vita; il criceto solo se vivo (`GAPRR:1624-1627`). La vittoria del giullare dipende da `IsJesterVotedOutDAO` (B5).
- Quando vince una fazione: fine partita, fase DAY, round invariato, `who_win` salvato (`GAPRR:193-201`, `dao/UpdateGameDAO`).
- Pareggio: solo con il comando del master (sezione 8, `GSURR:138-146`).
- PDF p. 3: vittoria dei lupi "at any point in time they are equal in number to the still-living villagers" (cioe' i lupi uguagliano i villici vivi); vittoria dei villici "if the villagers lynch all the werewolves". Il codice e' diverso su chi conta e quando vince i villici: vedi sezione 9 e sezione 12.

**Nuovo motore:** i lupi vincono se branco > altri, o branco = altri e nessun altro puo' piu' uccidere un lupo (sezione 12, regola 14); i villici vincono quando muore l'ultimo lupo, anche di notte (regola 15); giuda, illusionista e dorky fuori dal branco contano tra gli altri (regole 14 e 16); il giullare vince solo se votato e giustiziato (regola 12); il pareggio al secondo ballottaggio non da' piu' la vittoria ai lupi (regola 13).

---

## 8. Comandi del master

Gestiti da `GSURR` (`switch` a `72-112`). Ogni comando con successo chiama `notifyUpdate` (`GSURR:115-116`).

### 8.1 Fine partita (`endGame`, `GSURR:84-91`, `138-146`)
- Consentito solo se la partita non e' finita (`GSURR:140`).
- Imposta `who_win = DRAW` (10), con la fase e il round attuali (`GSURR:144`).
- Non controlla la fase.

### 8.2 Round precedente (`previousRound`, `GSURR:94-102`, `156-172`)
- Non consentito se la fase e' fuori range o se siamo nel round 1 notte (`GSURR:160`).
- Notte N -> giorno N-1; giorno N -> notte N (`GSURR:163-168`).
- Cancella le azioni del round e delle fasi successive, e annulla le morti di quelle fasi (`dao/ResetGameToDAO:23`, `30`). Vedi D8, e B1 (bug SQL).
- Non controlla se la partita e' finita (`GSURR:156-172`). Il messaggio "Game already ended or just started" esiste in `GSURR:98`, ma il controllo non c'e'. Vedi B12.

### 8.3 Salta giorno (`skipDay`, `GSURR:72-81`, `119-129`)
- Consentito solo nel giorno del round 1 (`GSURR:124`): cioe' la prima notte e' gia' passata e il giorno 1 viene saltato.
- Imposta notte, round 2 (`GSURR:127`). Nessuna morte o azione viene creata.
- Il messaggio di errore dice "Game is not in the first night" (`GSURR:77-78`), ma la condizione e' "giorno del round 1". Vedi B24.
- Non controlla se la partita e' finita. Vedi B12.

---

## 9. Differenze tra codice e PDF

Colonna "Proposta": `vecchio codice` se non e' un bug. Se e' un bug, la colonna dice perche'. Le decisioni aperte sono in sezione 12.

La colonna "Proposta" e' quella iniziale: dove differisce, vale la decisione della sezione 12.

| Punto | Vecchio codice (file:riga) | PDF (pagina) | Proposta |
|---|---|---|---|
| Voto: sospettati | Il primo, il secondo e tutti i pari al secondo (`GAPRR:486-509`): anche 3 o piu' | Due sospettati; in caso di parita' vince il piu' vicino al primo morto (p. 3) | vecchio codice |
| Ballottaggi | Due ballottaggi, poi pareggio (`GAPRR:268-295`) | Un solo ballottaggio, poi "the day is over" (p. 3) | vecchio codice |
| Pareggio al ballottaggio finale | Vittoria dei lupi (`GAPRR:291-292`, `1651`) | Non previsto (p. 3) | vecchio codice |
| Ordine dei voti (M5) | Ordinamento per nome, nessun controllo di ordine, anche nei ballottaggi (`GAPRR:600-607`) | Voto: dal vicino sinistro del primo morto, in senso orario; ballottaggi: in senso antiorario, a partire dal vivo non indicato che ha votato per ultimo prima (p. 3) | vecchio codice |
| Vittoria villici | Vale anche quando l'ultimo lupo muore di notte (`GAPRR:192`, `1648`) | "lynch all the werewolves" (p. 3): linciaggio | vecchio codice |
| Pari dei lupi | Conta anche criceto e giullare come non-lupi (`GAPRR:1636-1652`) | "villagers" (p. 3): solo i villici | vecchio codice |
| Giuda | Non conta come lupo nel rapporto (`GAPRR:1629-1630`, `1645-1651`) | Lupo (p. 4) | vecchio codice; nuovo motore: conta tra gli altri (regola 14) |
| Illusionista | Fazione lupi (`NRole:133-137`, `SEED:21`), esclusa dal rapporto (`GAPRR:1631-1632`) | Villico (p. 4) | D9 (fazione); l'esclusione dal rapporto: vecchio codice; nuovo motore: conta tra gli altri (regola 14) |
| Untore | Neutrale, fazione contadini (`SEED:22`, `NRole:138-145`) | Villico (p. 4) | neutrale (sezione 2) |
| Untore: vicini | Nessun controllo dei vicini; bersagli = tutti i vivi (`PGA:215-227`) | I due vicini subiscono lo stesso effetto (p. 4) | vecchio codice |
| Untore: azione del giorno | Facoltativa: nessuna azione = nessuna morte (`GAPRR:298-356`) | Chi risponde muore (p. 4) | vecchio codice |
| Sceriffo su criceto/giullare | Muore il bersaglio se EVIL o VICTORY_STEALER (`GAPRR:1026`) | "if it's not a wolf it will die" (p. 4) | vecchio codice. PDF p. 4 ambiguo ("it"); `SEED:12`: lupi e vittoria-rubata muoiono, se e' un villico muore lo sceriffo; il codice tratta anche i neutrali (illusionista, untore) come non-lupo (muore lo sceriffo) |
| Criceto: morte | Anche per sceriffo (`GAPRR:1026`) | Muore solo se sondato o protetto (p. 4) | vecchio codice |
| Medium: bersagli | Qualunque morto (`PGA:333-334`) | "the player burned" (p. 4): solo i giustiziati | vecchio codice |
| Medium: effetto | Mai registrato (`GAPRR:910`, `1105-1113`) | Risponde se il giustiziato e' lupo (p. 4) | bug, vedi B2 |
| Berserker: una volta | Nessun limite (`PGA:296-301`); con un solo bersaglio sopravvive (`GAPRR:1095-1097`) | "One night can kill two players but then dies (can by pass the protection of the knight)" (p. 4) | bug per la descrizione (`NRole:83-84`, `SEED:13`: "one time"): il limite non si applica quando si sceglie un solo bersaglio. Vedi B6 |
| Esploratore: "ignoring other effects" | Ignora cavaliere e hobbit, non il criceto (`GAPRR:914-923`) | "ignoring other effects" (p. 4). Il PDF non dice se 'other effects' include l'immunita' del criceto | vecchio codice (sezione 12) |
| Dorky: ultimo lupo | Diventa lupo se non ci sono lupi vivi (`IsDorkyAWolfDAO:95-106`; `SEED:14`) | Non previsto (p. 4) | vecchio codice |
| Cucciolo: prima notte da solo | Nessun controllo (`dao/IsPuppyAWolfDAO`) | Non previsto (p. 4); seed dice "cannot be mauled" (`SEED:17`) | vecchio codice (regola del seed non implementata, sezione 12) |
| Mason | Presente nel codice e nel seed (`NRole:45-50`, `SEED:8`) | Non nella tabella (p. 4) | vecchio codice (sezione 12) |
| Vittoria giullare | Controllata solo dopo il giorno (`GAPRR:192`, `1642`); la condizione richiede un voto (`IsJesterVotedOutDAO`). Scarto reale: la query considera anche la morte per peste (B5) | Il master dichiara la vittoria in ogni momento (p. 3) | vecchio codice (vedi M7) |
| Morti che chiamano | I morti non agiscono, non sono richiesti (`GAPRR:1335`, `1466`) | Il master chiama anche i ruoli morti (p. 2) | vecchio codice (la chiamata e' un fatto di UI) |
| Attaccante del branco | Qualunque lupo vivo puo' essere l'attaccante (`PGA:293-294`, `418`) | I lupi scelgono chi va (p. 2) | vecchio codice in NIGHT; in MASTER_FREE vedi sezione 12 |
| M1 Minimo giocatori | 5 esclusi il master (`GCRR:129`, `160-162`) | 5 inclusi il master (p. 3) | 5 giocatori + master; in MASTER_FREE il master e' uno dei 5 (sezione 12, regola 1) |
| M2 Hobbit contro esploratore/berserker | Il hobbit viene ucciso (`GAPRR:914-923`, `1083-1099`) | "Can't die from wolves" (p. 4); berserker ed esploratore sono lupi (p. 4) | vecchio codice |
| M3 Kamikaze disinnescabile | Nessun disinnesco (`GAPRR:1045-1067`) | "wolf bombarder can defuse the bomb" (p. 4) | vecchio codice |
| M4 Discussione: tre minuti | Nessun limite; si collega al timer (sezione 2) | "After a maximum of three minutes of discussion" (p. 3) | timer regolabile per sottofase, sostituisce i tre minuti (sezione 12, regola 4) |
| M6 Informazioni | Regole di visibilita' non verificate nel codice | Giuda "knows only one wolf" (p. 4; `SEED:16`); dorky "does not know the other members" (`SEED:14`) | vecchio codice |
| M7 Giullare e peste | Vince anche per morte per peste (B5) | Vince "if it's burned" (p. 3-4) | bug, vedi B5 |
| M8 Carpentiere | Automatico (`GAPRR:530-541`) | "can refuse" (p. 4) | automatico (sezione 12, regola 6) |

---

## 10. Possibili bug del vecchio codice

Separati dalle differenze col PDF. Ordinati per gravita' (alta, media, bassa). `[confermato]` = letto nel codice e verificato dai revisori; `[regola da decidere]` = comportamento voluto dal codice, da confermare (sezione 12).

**Alta**

- **[confermato] B1 - SQL con precedenza errata (`dao/ResetGameToDAO:23`, `30`).** `WHERE game_id = ? AND (round > ?) OR (round = ? AND phase >= ?)`: l'`OR` non e' racchiuso. Il secondo ramo vale per tutte le partite. Scenario: "round precedente" sulla partita A cancella azioni e annulla morti della partita B con lo stesso round e fase >=. Stessa cosa per `plays_as_in`. Fix: parentesi attorno al primo blocco.
- **[confermato] B2 - Il medium non registra mai il suo effetto (`GAPRR:910`, `1105-1113`).** Il blocco che registra `look` e' dentro `if (!deadPlayers.get(target))`, ma il medium sceglie solo morti (`PGA:333-334`). Quindi non c'e' mai `look`.
- **[confermato] B3 - Azioni bloccate contate come azioni valide (`GAPRR:889-891`, `dao/IsDorkyAWolfDAO:74-92`, `dao/IsExplorerAWolfDAO:22`, `59`, `dao/LastPlayerProtectedByKnightDAO:22`, `61`, `dao/PlayerWithPlagueInGameDAO:19`, `59-60`).** Le righe bloccate (`blocked = true`) hanno lo stesso tipo di una azione normale, e le query non filtrano `blocked`. Effetti:
  - un dorky bloccato che punta un lupo diventa lupo;
  - un esploratore bloccato non puo' piu' usare il suo potere;
  - un cavaliere bloccato: il bersaglio della sua protezione bloccata resta vietato per la notte dopo (`dao/LastPlayerProtectedByKnightDAO:22`, `61`);
  - un untore bloccato unge lo stesso il bersaglio del segnaposto (vedi sezione 4.20).
- **[confermato] B4 - L'illusionista cancella la chiave sbagliata (`GAPRR:882-888`, `887-888`).** Per dorky-lupo ed esploratore-lupo cancella `point` o `explore`, non `maul`. Il branco attacca lo stesso. Per un lupo, cerca solo un'azione con ruolo `wolf` (`GAPRR:882`): se il designato e' dorky o esploratore, il blocco non ha effetto.
- **[confermato] B5 - Il giullare: query non legate alla sua morte (`dao/IsJesterVotedOutDAO:29-31`, `37-39`, `84-107`).** Le query guardano le azioni della partita, non quelle del giorno della morte del giullare:
  - se esiste una vendetta di Sam (`revenge`), la query guarda solo la prima riga, di qualunque round; se la prima vittima non e' il giullare, il giullare vince anche se e' morto per peste;
  - se non esiste, la query guarda tutte le azioni `plague` della partita, comprese le unzioni notturne di giocatori ancora vivi: un giullare unto di notte non vince anche se viene votato.

**Media**

- **[confermato] B6 - Berserker: nessun limite di uso (`PGA:296-301`, `GAPRR:1081-1101`).** Con un solo bersaglio il berserker sopravvive e puo' ripetere la furia ogni notte. La descrizione dice "one time" (`NRole:83-84`; `SEED:13`).
- **[confermato] B7 - Kamikaze colpito dal berserker (`GAPRR:1051-1059`, `1063-1065`).** Il berserker manca nel ciclo di `GAPRR:1051-1059`: `wolf = ""`, e l'azione ha target `""`, che viola il NOT NULL di `action.target_id` (`SCHEMA:175`). Probabile errore 500.
- **[confermato] B8 - Berserker: rage su criceto (`GAPRR:1083-1097`).** Il primo bersaglio criceto non incrementa il contatore. Con un secondo bersaglio valido, il contatore vale 1: il berserker sopravvive dopo due furie.
- **[confermato] B9 - Chiave primaria dell'azione (`SCHEMA:177`).** La PK e' `(game_id, player_id, round, phase, subphase, target_id)`. Violata solo se il payload contiene duplicati (lo stesso berserker due volte sullo stesso bersaglio, o due azioni identiche dell'untore): errore 500.
- **[confermato] B10 - Branco: un'azione sola non e' verificata per tutti i ruoli (`GAPRR:1245-1264`, `1294-1304`).** Solo `wolf`, `explorer` e `berserker` contano come azione del branco. Il cucciolo-lupo e il dorky-lupo (che inviano `puppy` o `dorky`) non contano. Inoltre la validazione dipende dall'ordine: `[furia, lupo]` passa, `[lupo, furia]` viene rifiutata (`GAPRR:1245-1292`, `1251`). Un client modificato puo' quindi mandare due attacchi con l'ordine giusto.
- **[deciso: regole 2 e 7] B11 - Hobbit e cavaliere (`GAPRR:968-983`).** Se il cavaliere protegge un hobbit e i lupi vivi sono 1 o meno, la protezione non vale: l'hobbit muore lo stesso. Il codice la ignora di proposito; il PDF non dice nulla sulla protezione. Decisione in sezione 12.
- **[confermato] B12 - Comandi su partita finita (`GSURR:72-81`, `119-129`, `156-172`).** `skipDay` e `previousRound` non controllano `who_win`. Su una partita finita, `UpdateGameDAO` con `who_wins = -1` (`dao/UpdateGameDAO:24`) non azzera `who_win`: la partita risulta finita ma con fase e round cambiati. Il messaggio di errore dice "Game already ended" (`GSURR:98`), ma il controllo non c'e'.
- **[confermato] B13 - Validazione delle azioni extra con indici fissi (`PGA:436-443`).** Per Sam usa `size() - 2`, per l'untore `size() - 1`. L'indice e' giusto solo se le voci di Sam e dell'untore esistono. La voce che manca e' quella dell'untore morto (`PGA:219-220`), non quella di Sam. Conseguenze:
  - untore morto e Sam vivo: `size() - 2` punta all'ultimo votante (`PGA:188-190`), quindi il bersaglio dell'azione di Sam e' validato con una lista sbagliata (che puo' includere Sam stesso);
  - untore morto: un'azione extra dell'untore morto puo' passare la validazione (`PGA:440-442`), perche' il controllo del ruolo guarda solo il nome (`GAPRR:748`, `319`).
- **[confermato] B14 - Voti non salvati con pareggio (`GAPRR:291-292`, `371-377`).** Il `return true` prima del salvataggio lascia fuori i voti del giorno. Con la regola attuale la partita finisce con i lupi, quindi l'effetto e' limitato, ma se la regola cambia la perdita dei voti diventa grave.

**Bassa**

- **[confermato] B15 - Ballottaggio senza votanti (`GAPRR:481-484`, `1558-1566`).** Se tutti i vivi sono candidati, nessuno vota. Esempio: 3 vivi (1 lupo, 2 villici), pareggio a tre al primo voto, nessun votante al ballottaggio. Tutti i conteggi sono 0, e `votesResult` restituisce il primo della `HashMap`: eliminazione arbitraria. (Con 2 giocatori il caso e' gia' una vittoria.)
- **[confermato] B16 - Mappa dei voti (`GAPRR:1542-1550`, `422`).** `getVotesMap` usa come chiavi i votanti. Se un bersaglio non ha votato, `votesMap.get(target)` ritorna null e `+1` lancia NullPointerException (500).
- **[confermato] B17 - Controllo voti per prefisso (`GAPRR:590-623`, `657-706`).** Il controllo accetta un prefisso della lista attesa: un voto mancante non viene rilevato. Un voto in piu' fa uscire dall'array (`GAPRR:613`, `681-685`) con `IndexOutOfBoundsException` (500).
- **[confermato] B18 - Confronto di `Integer` con `==` (`GAPRR:493`, `503`).** Funziona solo nel range cache (-128..127). Usare `equals`.
- **[confermato] B19 - `votesResult` con un solo elemento (`GAPRR:481`).** `get(1)` lancia eccezione se la mappa ha un solo elemento (un solo votante).
- **[confermato] B20 - Stato statico condiviso (`PGA:60`, `66`).** Solo le mappe statiche `playerRole` (`PGA:60`) e `deadPlayers` (`PGA:66`) sono pericolose: partite diverse in parallelo si sovrascrivono. `nightAction` (`GAPRR:34`) e' costante; `deadPlayers` di `GAPRR` e' per istanza.
- **[confermato] B21 - Coincidenza di codici (`GAPRR:1651`, `RT:25`, `WF:26`).** `RoleType.EVIL` (1) e `WinFaction.WOLVES` (1) hanno lo stesso valore. Il codice li usa come la stessa chiave.
- **[confermato] B22 - Creazione: `NullPointerException` (`GCRR:332-333`, `type.get(...)`).** Se non ci sono ruoli buoni o cattivi selezionati, `type.get(RoleType.GOOD.getType())` e' null e il confronto con int lancia NullPointerException. E' fuori dal motore, ma e' nello stesso flusso. Gia' corretto nel nuovo backend (`GameService.unbalanced` conta 0).
- **[confermato] B23 - Cavaliere su se stesso (`PGA:345-346`, `PGA:349-350`).** Il `return` del ramo del cavaliere salta il controllo "non se stesso". La descrizione del ruolo lo vieta (`NRole:42-44`; `SEED:7`).
- **[confermato] B24 - Messaggio di `skipDay` (`GSURR:77-78`).** Dice "first night", la condizione e' "giorno del round 1" (`GSURR:124`). Il messaggio o la condizione sono sbagliati.

---

## 11. Domande aperte

Le altre domande del primo draft sono chiuse: la risposta e' integrata nelle sezioni 4-7, i duplicati rimandano a sezione 9 o 10, le decisioni sono in sezione 12.

- **Q41 - Frontend: `votes_1` mancante.** Il backend legge `votes_1` sempre (`GAPRR:173`) e il parser lancia EOF se manca (`res/GameAction.java:128-131`). `GL:335-337` non invia `votes_i` se la sezione non esiste, quindi senza ballottaggio `votes_1` manca. Verificare: se e' cosi', ogni giorno senza ballottaggio darebbe 500. Il vecchio `.http` lo invia sempre (`RestApiTest/GameSection/CompleteGameTest.http:52`).
- **Q42 - Untore, vicini di posto.** Si saltano i morti (vicino vivo piu' prossimo) oppure si contano i posti fissi, morti compresi? (sezione 12, regola 10; ordine dei posti: `dao/GetPlayersByGameDAO:25-26`).

---

## 12. Decisioni prese (regole del nuovo motore)

Decisioni per il nuovo motore. Dove cambiano il comportamento descritto nelle sezioni 4, 6 e 7 (vecchio codice), c'e' una nota **Nuovo motore:** a fine ruolo o sezione.

Regole:
- **1. Minimo giocatori:** 5 giocatori piu' il master (il PDF, p. 3, conta il master nei cinque; il vecchio codice contava 5 esclusi il master, `GCRR:129`). In MASTER_FREE il master e' uno dei 5.
- **2. Hobbit:** immune al branco quando ci sono piu' lupi vivi, anche a esploratore e berserker (il vecchio codice lo uccide: `GAPRR:914-923`, `1083-1099`). Con un solo lupo vivo puo' essere sbranato, ma il cavaliere lo protegge (regola 7).
- **3. Kamikaze:** se muore di notte, per qualunque causa, esplode e uccide **tutti quelli che quella notte sono andati a casa sua** (vedi "visita" in `new-roles.md`): l'attaccante del branco, il cavaliere che lo proteggeva, l'untore, il veggente, lo sceriffo (anche se e' lui ad averlo ucciso), ... Conta anche chi e' stato bloccato dall'illusionista: e' uscito, solo il suo potere non ha avuto effetto Il vecchio codice uccideva solo l'attaccante (`GAPRR:1043-1067`). Si disinnesca solo con il nuovo ruolo "lupo artificiere" (`new-roles.md`); finche' quel ruolo non c'e', nessun disinnesco.
- **4. Timer:** impostazione della partita con durata regolabile, 1-30 minuti alla creazione, `null` = nessun timer. Riparte da capo a ogni sottofase (NIGHT, VOTE, BALLOT_1, BALLOT_2), non in EXTRA. Il master puo' prorogarlo di 1-10 minuti, anche dopo la scadenza (la proroga parte da adesso), o farlo scadere. Vale anche con il master. In una partita con master il backend non fa scadere nulla: tiene solo la scadenza e il frontend fa il conto alla rovescia. Sostituisce i "3 minuti di discussione" del PDF (p. 3, sezione 9, M4).
- **5. Ordine dei voti:** nessun controllo (il vecchio codice controlla l'ordine alfabetico, `GAPRR:590-623`); ogni voto si salva quando arriva.
- **6. Carpentiere:** automatico, come nel vecchio codice (`GAPRR:530-541`).
- **7. Cavaliere:** protegge anche l'hobbit, e puo' proteggere anche se stesso (stesso divieto delle due notti di fila).
- **8. Berserker:** con un bersaglio e' un attacco normale del branco: non muore e non consuma la furia. Con due bersagli e' la furia: una volta per partita, uccide entrambi superando la protezione del cavaliere, e quella notte il berserker muore.
- **9. Sam:** agisce solo se votato (PDF p. 4; vecchio codice `GAPRR:311`). La descrizione del ruolo ("per qualunque motivo", `NRole:62-63`) non si segue.
- **10. Untore:** all'alba e' unto solo il bersaglio della notte. L'unto che parla e dice "si'" o "no" muore (in qualunque sottofase del giorno: VOTE, BALLOT_1, BALLOT_2, EXTRA) e passa l'unzione al vivo piu' vicino a destra e a sinistra (il tavolo e' circolare, i morti si saltano). Il carpentiere salvato dal rogo puo' morire di peste in EXTRA: sono due morti diverse (il vecchio codice impediva il contrario). Un candidato morto di peste esce dal ballottaggio: se ne resta uno va al rogo senza voto, se non ne resta nessuno non c'e' rogo e si passa alla notte.
- **11. Medium:** puo' guardare qualunque morto, morto in qualunque fase (notte o giorno). Non agisce la prima notte (`GAPRR:1106`, `1368`).
- **12. Giullare:** vince solo se votato e giustiziato; non vince per la peste (bug B5, M7).
- **13. Pareggio al secondo ballottaggio:** niente stallo e niente vittoria dei lupi (`GAPRR:291-292`): muore uno a caso tra i pari. Il sorteggio lo fa il backend; il frontend avvisa prima della conferma.
  Con l'impostazione `TIE_WOLVES_WIN` invece la partita finisce e vincono i lupi (la regola del vecchio codice). Il sorteggio c'è solo in `BALLOT_2`: in `VOTE` e `BALLOT_1` il pareggio porta al ballottaggio successivo.
- **14. Vittoria dei lupi:** il **branco** e' lupo, berserker, esploratore, piu' cucciolo e dorky quando sono diventati lupi. Gli **altri** sono tutti i vivi fuori dal branco, compresi giuda, illusionista e dorky non ancora nel branco (non conoscono il branco, o ne conoscono un solo lupo: possono votare contro). Vincono i lupi se branco > altri, oppure branco = altri e nessuno degli altri puo' piu' uccidere un lupo (sceriffo, kamikaze, Sam, untore vivi e con il potere ancora disponibile).
- **15. Vittoria dei villici:** quando muore l'ultimo lupo, anche di notte (il vecchio codice lo fa gia': `GAPRR:192`).
- **16. Giuda:** nel conteggio della vittoria conta tra gli altri (regola 14). Conosce un lupo del branco iniziale, scelto con `hash(id della partita) mod numero di lupi` sui lupi ordinati per posto, e ne vede il ruolo esatto. Se quel lupo muore non ne scopre un altro.
- **17. Massone:** resta nel gioco, senza effetti (`NRole:45-50`).
- **18. Cucciolo:** la prima notte in cui e' l'ultimo lupo non puo' sbranare.
- **19. Dorky:** diventa lupo se non ci sono piu' lupi vivi, oltre alla regola "indica un lupo" (`dao/IsDorkyAWolfDAO:95-106`).
- **20. Sceriffo che spara a un neutrale:** muore lo sceriffo (`GAPRR:1018-1041`).
- **21. Esploratore contro criceto:** il criceto e' immune (`GAPRR:915`).

- **22. Sceriffo contro criceto e giullare:** muore il bersaglio (come il vecchio codice, `GAPRR:1026`; `SEED:12`).
- **23. Illusionista:** con l'impostazione `ILLUSIONIST_BLOCK` il bloccato non sa di essere stato bloccato (riceve "nessuna risposta" come se nulla fosse); senza, al mattino gli viene detto che e' stato bloccato.
- **24. Dorky:** non conosce il branco finche' non ci entra: fuori dal branco non vede nessuno e nessuno lo vede (in `RoleVisibility` il dorky fuori dal branco non e' lupo-aware; non c'e' piu' lo shortcut `dorkyIsWolf`).
- **25. Ballottaggio senza votanti (B15):** se tutti i vivi sono candidati nessuno vota; il ballottaggio finisce in parita' (0 a tutti) e al secondo ballottaggio il backend sorteggia (regola 13).
- **26. Furia del berserker:** due `RAGE` (uccidono entrambi superando il cavaliere) al posto del `MAUL` del branco, anche la prima notte; una sola volta per partita.
- **27. Esplorazione e furia bloccate:** l'esplorazione non si puo' bloccare: se l'illusionista blocca l'esploratore che esplora, il blocco non ha effetto, l'esplorazione riesce e l'esploratore non viene avvisato (il suo morso invece si blocca). La furia bloccata e' consumata senza effetto (conta nello storico anche bloccata); il berserker bloccato non muore.
- **28. Dorky che indica un lupo:** entra nel branco anche se la mossa e' bloccata dall'illusionista. Indicare un berserker, un esploratore o un cucciolo conta allo stesso modo.
- **29. Esplosione del kamikaze:** se il kamikaze muore di notte, uccide anche i visitatori della notte (attaccante, cavaliere, illusionista che lo ha bloccato), anche se protetto. Un solo livello.
- **30. Dorky senza lupi:** entra nel branco se non ci sono lupi vivi contando il cucciolo (come la regola 19).
- **31. Cucciolo e branco:** il cucciolo e' sempre nel branco (il branco e' l'insieme dei lupi che si conoscono tra loro, regola 40), ma attacca solo quando non c'e' nessun altro membro vivo, dorky entrato compreso (e non la prima notte da solo, regola 18).
- **32. Veggente e cucciolo:** il cucciolo e' lupo solo quando e' nel branco e puo' attaccare (regola 18); la prima notte da solo e' "buono".
- **33. Veggente e dorky:** il dorky e' lupo se e' nel branco; fuori dal branco e' lupo solo con l'impostazione `DORKY_SEEN_AS_WOLF`.
- **34. Vittoria e cucciolo fuori dal branco:** il cucciolo vivo conta per i lupi anche se fuori dal branco (sa di essere un lupo).
- **35. Impostazione `WOLVES_KNOW_DORKY` (in un verso solo):** con l'impostazione, chi e' lupo-aware (nel branco o cucciolo) vede il ruolo del dorky anche se questi e' fuori dal branco. Il dorky invece non vede i lupi finche' non entra: il verso e' uno solo.
- **36. Fine partita (`END_GAME`):** pareggio (`DRAW`), subito, in qualunque sottofase. Ferma il timer.
- **37. Salta giorno (`SKIP_DAY`):** solo nel giorno del round 1 e solo prima di ogni voto: se in quel voto non e' registrato nulla (ne' voto, ne' morte). Va al round 2, notte (sezione 8.3).
- **38. Riavvolgere (`PREVIOUS_PHASE`, `PREVIOUS_SUBPHASE`):** il bersaglio e' l'ultimo punto (round, sottofase) non dopo quello attuale che ha qualcosa registrato (un'azione o una morte), oppure l'inizio di una fase gia' passata (ogni notte e ogni voto dei round precedenti): cosi' anche un giorno saltato con `SKIP_DAY`, che non registra nulla, e' un bersaglio. EXTRA non e' mai un bersaglio: il votato puo' venire dal sorteggio di BALLOT_2, che non si rigioca, quindi si rifa' il voto. `PREVIOUS_PHASE` va all'inizio della fase trovata (notte o voto). Senza bersaglio: 400. Cancella le azioni e le morti dal bersaglio in poi, e riapre anche una partita finita (vincitore e fine tolti).

- **39. Cavaliere, ripetizione:** conta solo la notte precedente, bloccata o no. Protezione su X la notte N (anche bloccata) = X vietato la notte N+1. X, poi Y (anche bloccata), poi X: ammesso.
- **40. Branco e hobbit:** il branco e' l'insieme dei lupi che si vedono a vicenda (lupo, berserker, esploratore, dorky entrato, e il **cucciolo sempre**, anche quando non puo' attaccare). L'hobbit puo' essere ucciso (branco, esplorazione, furia) solo se il branco vivo a inizio notte ha **un solo** membro. Es.: lupo + cucciolo vivi = 2, hobbit immune.
- **41. Kamikaze protetto:** contro il `MAUL` il cavaliere lo salva e non esplode nulla. Contro `EXPLORE` o `RAGE` muore anche se protetto, ed esplode: muoiono tutti i visitatori della notte, anche quelli protetti dal cavaliere (es. il veggente protetto che lo ha sondato muore).
- **42. Furia su un bersaglio immune** (criceto, hobbit con branco > 1): il bersaglio non muore, il berserker muore lo stesso (se non bloccato).
- **43. Blocco del branco:** il blocco dell'illusionista ferma l'attacco solo se colpisce il lupo che attacca (tranne l'esplorazione, regola 27); bloccare un altro lupo del branco non ha effetto (e quel lupo non visita nessuno). **Attacco collettivo:** se il mazzo (il mazzo pubblico, non chi e' vivo o distribuito) non ha illusionista ne' kamikaze, il lupo designato non serve (il mazzo non ha nemmeno sorvegliante, pedinatore e oste, regola 60-65): il branco vivo attacca insieme e conta solo la vittima: tutti i lupi vivi confermano la stessa vittima. Se invece puo' attaccare un solo lupo, o c'e' un esploratore o un berserker, decide il lupo che attacca e solo lui conferma (MASTER_FREE B). L'attaccante salvato in quel caso e' tecnico (il primo lupo vivo per posto che puo' attaccare) e il log mostra tutto il branco di quella notte.
- **44. Medium su cucciolo e dorky morti:** li vede sempre lupi.
- **45. Dorky che indica un lupo:** e' nel branco da subito, gia' per il controllo della vittoria di quel mattino.
- **46. Cucciolo unico lupo dall'inizio** (mazzo senza altri lupi): la prima notte non sbrana, dalla seconda si' (regola 18).
- **47. Unzione dell'untore morto:** l'untore ucciso nella stessa notte ha unto lo stesso; la catena di peste del giorno continua anche se l'untore e' morto.
- **48. Candidato morto di peste dopo il voto:** esce dai candidati senza ricalcolo (A 3, B 2, C 1, D 1: candidati A e B; se B muore, A va al rogo da solo).
- **49. Medium obbligato:** se c'e' almeno un morto (e non e' la prima notte) il medium guarda per forza.
- **50. Visibilita' dei morti:** un giocatore morto vede solo quello che vedrebbe da vivo.
- **51. Morte per peste istantanea:** la morte per unzione avviene subito, in qualunque sottofase del giorno (VOTE, BALLOT_1, BALLOT_2, EXTRA), e la vittoria si controlla subito dopo: se scatta, la partita finisce li'. Es.: un solo lupo, unto, siamo in VOTE: dice si', muore, vincono i villici, senza finire il voto. Allo stesso modo il rogo controlla la vittoria appena avviene: il giullare giustiziato vince subito, e una peste successiva non c'e' piu'. Il rogo avviene nella richiesta che decide il votato; in EXTRA la sola PLAGUE e' istantanea, la richiesta con la vendetta (o vuota) chiude il giorno. Con il master, se dopo il rogo non è possibile nessuna azione (il votato non è Sam, nessun unto vivo da segnalare) `EXTRA` si salta: si passa subito alla notte successiva.
- **52. Master fuori dal tavolo:** senza MASTER_FREE il master non e' un giocatore (e' solo il master della partita): se compare nella lista dei giocatori la creazione e' rifiutata.
- **53. Bloccato senza azione:** chi e' bloccato dall'illusionista viene avvisato al mattino anche se non aveva azioni (senza `ILLUSIONIST_BLOCK`). Eccezione: l'esploratore che ha esplorato (regola 27).
- **54. Vendetta di Sam facoltativa:** per non vendicarsi non si manda l'azione; un `REVENGE` senza bersaglio e' un errore.
- **55. `LARGER_ROLE_NUMBER`:** richiede piu' carte che giocatori (carte > giocatori); con carte = giocatori la creazione e' rifiutata.
- **56. Log della partita (`GET /game/logs`):** pubblico. Il master (con master) e, a partita finita, chiunque vede tutto, anche blocchi e risposte: serve al replay. In corso gli altri vedono il giorno (la peste di giorno senza l'untore) e, di notte, le proprie azioni e quelle del branco. A notte chiusa l'unzione (non bloccata) è pubblica, senza lo spargitore: chi è unto si sa, chi unge no.
- **57. Branco nel log:** conta il branco attuale, morti compresi: il dorky appena entrato vede le azioni passate del branco, il branco vede quelle di un compagno morto, un lupo morto continua a vedere quelle nuove (regola 50).
- **58. Morte nel replay:** basta giorno o notte; chi va al rogo ha `deathSubphase` = `EXTRA` anche se e' stato deciso a un ballottaggio. La causa si deduce dalle azioni.
- **59. Storico e statistiche utente:** pubblici, solo partite finite (una in corso rivelerebbe il ruolo). Le partite fatte da master non sono nello storico ma si contano in `mastered`; in MASTER_FREE il master gioca e conta come giocatore.
- **60. Sorvegliante (`WATCHMAN`, buono, vince con i villici):** ogni notte guarda 1 vivo (non se stesso). Al mattino riceve i nomi di chi e' andato a casa sua quella notte, lui escluso, anche se bloccati. Mai i ruoli. Non dipende dalla casa (`NOBODY_HOME` non lo tocca). Se il sorvegliante e' bloccato o invitato, non riceve nulla.
- **61. Pedinatore (`TRACKER`, buono, vince con i villici):** ogni notte segue 1 vivo (non se stesso). Al mattino riceve dove e' andato il pedinato: 0, 1 o 2 nomi. Un lupo che non attacca e' rimasto a casa (lista vuota). Se il pedinato e' invitato dall'oste, la lista e' vuota: non risulta andato da nessuna parte.
- **62. Cortigiana (`HARLOT`, buono, vince con i villici):** ogni notte puo' uscire a trovare 1 vivo (non se stessa, non lo stesso di ieri). Puo' anche restare a casa, con bersaglio `null`. Se il bersaglio e' fuori casa, l'azione fallisce con esito `NOBODY_HOME`. Se esce e attaccano lei, non muore. Se un attacco del branco uccide il padrone di casa, muore anche lei; se il padrone e' protetto o immune si salvano entrambi [default]. Se va da un membro del branco, muore [default]. Se e' bloccata o invitata non esce: bloccata resta a casa e li' puo' morire.
- **63. Lupo artificiere (`WOLF_BOMBER`, lupo, vince con i lupi):** e' nel branco e il veggente lo vede lupo. Attacca come il lupo (`MAUL` con il branco). Se il `MAUL` che uccide il kamikaze e' suo, nessuna esplosione.
- **64. Traghettatore (`FERRYMAN`, neutrale, vince con i villici):** ogni notte sceglie **2 bersagli diversi**, vivi, anche se stesso. Chi sceglie A finisce su B e viceversa. Lo scambio vale per tutte le azioni tranne `BLOCK`, `SWAP`, `POINT`, `LOOK`, `WATCH`, `TRACK` [default]. La visita va al bersaglio reale. Se il branco finisce su un proprio membro, quello muore [default]. Chi ha agito non viene avvisato: la risposta gli arriva a nome del bersaglio che aveva scelto. I divieti "non lo stesso di ieri" guardano il bersaglio scelto. Se per lo scambio l'oste o la cortigiana finiscono su se stessi, l'azione non ha effetto.
- **65. Oste (`INNKEEPER`, neutrale, vince con i villici):** ogni notte invita 1 vivo (non se stesso, non lo stesso di ieri). L'azione dell'invitato non ha effetto (esito `INVITED`) e non e' una visita: risulta andato dall'oste. Fanno eccezione `BLOCK` e `SWAP`, che avvengono prima dell'invito. L'oste resta a casa. L'invitato lo sa al mattino. Se un attacco del branco uccide l'oste, muore anche l'invitato [default].
- **66. Falsario (`FORGER`, neutrale, vince con i lupi):** ogni notte trucca 1 vivo (anche se stesso, non lo stesso di ieri). La risposta del veggente sul truccato e' invertita. Solo il veggente, non il medium. Il criceto sondato muore lo stesso.
- **67. Avvoltoio (`VULTURE`, ruba vittoria, vince con l'avvoltoio):** ogni notte sceglie 1 vivo (non se stesso). Un punto se il bersaglio muore quella notte, per qualunque causa, e l'avvoltoio e' vivo e non bloccato o invitato. Vince al mattino con 2 punti (fino a 8 giocatori) o 3 (da 9) [default].
- **68. Boia (`HANGMAN`, ruba vittoria, vince con il boia):** nessuna azione. Il bersaglio e' un buono scelto dal gioco all'inizio (hash dell'id della partita, come il lupo del giuda). Vince se il bersaglio muore al rogo mentre lui e' vivo. Se il bersaglio muore in altro modo, il boia vince se finisce lui al rogo [default].
- **69. Pifferaio (`PIPER`, ruba vittoria, vince con il pifferaio):** ogni notte incanta 1 vivo, 2 se i giocatori sono almeno 8 [default] (meno se ne restano meno). Non incanta chi e' gia' incantato, ne' se stesso. Vince quando e' vivo e tutti gli altri vivi sono incantati, controllato dopo ogni morte e ogni notte. L'incantato lo sa, ma non sa da chi [default].
- **70. Scommettitore (`GAMBLER`, ruba vittoria, vince con lo scommettitore):** ogni notte scommette su 1 vivo (non se stesso) finche' non ha una scommessa valida. Se la scommessa e' bloccata o invitata, la rifa' la notte dopo; se il giocatore puntato muore, ha perso. Quando vincerebbero villici o lupi, se il puntato e' vivo vince lui, anche da morto [default]. Non batte gli altri ruba vittoria ne' il pareggio.
- **71. Visite:** ogni azione con bersaglio e' una visita alla casa reale, anche se bloccata o se la casa e' vuota. Eccezioni: `INVITE` (e' l'invitato ad andare dall'oste), le azioni `INVITED` e la cortigiana bloccata (resta a casa). Quindi anche sorvegliante, pedinatore, avvoltoio e gli altri muoiono se visitano un kamikaze che esplode.
- **72. Casa vuota:** ogni azione che finisce su un invitato dell'oste o su una cortigiana uscita fallisce con esito `NOBODY_HOME`, anche `EXPLORE`, `RAGE` e `SHOT` (lo sceriffo non muore); il veggente non riceve risposta. Non dipendono dalla casa: `BLOCK`, `SWAP`, `INVITE`, `POINT`, `LOOK`, `WATCH`, `TRACK`, `BET`, `SCAVENGE`.
- **73. Precedenza delle vittorie:** giullare e boia (al rogo), avvoltoio, pifferaio, criceto, scommettitore, poi lupi o villici. Il Ladro non e' incluso: le sue regole sono ancora aperte.

**MASTER_FREE**
- **A.** Le risposte di veggente, medium e dorky le da' l'app, in privato, **al mattino** (alla risoluzione della notte), cosi' il blocco dell'illusionista e' gia' noto.
- **B.** Il lupo che attacca conferma da solo attaccante e bersaglio; gli altri lupi vivi suggeriscono in diretta e non confermano. Chi attacca conta anche se e' morto o non distribuito (il mazzo decide, non i ruoli vivi). Se il branco attacca insieme (regola 43: mazzo senza illusionista, kamikaze, sorvegliante, pedinatore ne' oste), tutti i lupi vivi confermano la stessa vittima, e l'attaccante non si sceglie. Con un timer scaduto: una conferma dell'attaccante vale, altrimenti non si attacca.
- **C.** Timer scaduto: di giorno chi non ha votato vota a caso tra i bersagli validi; di notte chi non ha agito non fa nulla.
- **D.** L'unto muore se, parlando, dice "si'" o "no": in MASTER_FREE un giocatore vivo lo segnala e la morte vale se la maggioranza dei vivi conferma. Con il master lo segna il master (sottofase EXTRA).
- **E.** Peste in EXTRA: se il votato e' un Sam morto, finche' Sam aspetta i vivi possono segnalare l'unto come in VOTE; con la maggioranza muore subito, la vittoria si controlla e la sottofase resta EXTRA. La vendetta di Sam o la richiesta vuota chiudono sempre il giorno; segnalazione e vendetta nella stessa richiesta sono un 400.
- **D-bis.** Se l'unto muore durante un voto o un ballottaggio, chi lo aveva votato in quella sottofase deve votare di nuovo; gli altri voti restano. Se era l'ultimo votante mancante di un ballottaggio, i voti si contano subito.
- **F.** L'unto non puo' segnalare se stesso (400). La maggioranza resta "piu' della meta' dei vivi": l'unto conta tra i vivi, ma non segnala.
- **G.** Le risposte private (veggente, medium, dorky, blocchi) si leggono solo da chi le ha ricevute, anche a partita finita. Il master di una partita con master le vede tutte; spettatori, anonimi e gli altri giocatori ricevono una lista vuota. I ruoli a fine partita restano visibili a tutti in `GET /game/players`: questa regola riguarda solo le risposte. `GET /game/insights` resta privato anche a fine partita, ma le risposte compaiono nel log pubblico finale (regola 56).
- **H.** In MASTER_FREE ogni giocatore vivo conferma ogni notte, anche senza poteri (`SLEEP`): contro il meta gaming, e cosi' una notte senza azioni si chiude. Un membro vivo del branco che non può attaccare stanotte (il cucciolo da solo la prima notte) conferma anche lui con `SLEEP`; se il branco può attaccare, i suoi membri confermano l'attacco e non dormono.
- **I.** In MASTER_FREE i voti di giorno confermati sono pubblici in diretta: tutti (anche i passanti) li vedono sul WebSocket appena confermati, come la bozza del master nelle partite col master.
