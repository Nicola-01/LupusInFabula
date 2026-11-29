Lavoriamo sul backend riscritto di Lupus in Fabula, in `backend/`, branch `feat/remake`. Lo
stack è Spring Boot 4.2, Spring Security 7.2, Hibernate 7, Java 21, `./mvnw`, package
`dev.busato.lupus`. Oggi ci sono **288 test, tutti verdi**. Lo scopo di questa chat è uno solo:
**aumentare molto i test**, soprattutto sui casi particolari delle regole di gioco, e trovare i
bug.

## Come lavoriamo

- Mi spieghi le scelte in italiano.
- **Tutto il codice lo scrivono subagent con `model: haiku`.** Tu progetti, scrivi una specifica
  precisa (i file, i casi da testare con i valori attesi, i comandi di verifica), poi rivedi il
  risultato e rilanci i test.
- Usa più subagent in parallelo **solo se lavorano su file di test diversi**. Lanciano tutti
  `./mvnw` sulla stessa cartella `target/`, quindi al massimo 2 o 3 alla volta. Se i test
  falliscono per conflitti di build, rilanciali uno alla volta.
- Fammi le domande come elenco numerato nel messaggio, non con i popup: vado spesso AFK.
- **Non modificare mai il codice di produzione** (`src/main`), neanche per un bug evidente: in
  questa chat i bug si **segnalano soltanto**, non si correggono. Se un test trova un bug:
  - il subagent lascia il test, marcato `@Disabled("BUG: ...")` con la descrizione;
  - tu lo aggiungi a `docs/test-bugs.md` (scenario, regola di `rules.md`, risultato atteso,
    risultato ottenuto, test che lo dimostra) e me lo riporti;
  - la correzione la facciamo in un'altra chat.
- Se una regola non è chiara, **chiedi a me prima di scrivere il test**. Non indovinare il
  risultato atteso guardando cosa fa il codice: si finirebbe per testare il bug invece della
  regola.
- Il valore atteso di ogni test deve venire da `docs/rules.md`, sezione 12 "Decisioni prese".
  Le sezioni precedenti descrivono il vecchio codice e valgono solo dove la sezione 12 non dice
  niente.
- Non fare commit né push finché non te lo chiedo.

## Contesto da leggere prima di tutto

1. `../CLAUDE.md`, la sezione "New backend": convenzioni e comandi.
2. `docs/rules.md`: tutte le regole del gioco. La **sezione 12** contiene le decisioni del nuovo
   motore (regole 1–38, più MASTER_FREE A–D) e vince su tutto il resto. La sezione 10 elenca i
   bug B1–B24 del vecchio codice: ognuno merita un test che dimostri che nel nuovo non c'è più.
3. `docs/new-roles.md`: ruoli futuri. **Non vanno testati**, servono solo a capire il concetto
   di "visita" usato dal kamikaze.
4. `TODO.md`: cosa è fatto e cosa no. Non testare cose non ancora fatte: MASTER_FREE lato
   giocatore (5c), WebSocket, statistiche.
5. I README dei package, che spiegano le scelte:
   - `src/main/java/dev/busato/lupus/engine/README.md` (il motore);
   - `service/README.md`, `controller/README.md`, `security/README.md`, `model/README.md`.
6. I test esistenti, per stile e helper:
   - `src/test/java/dev/busato/lupus/engine/*Test.java` (unit test puri, costruiscono una `Table`
     a mano);
   - `controller/GamePlayFlowTest.java` e `GameCommandFlowTest.java` (MockMvc con sessione,
     creazione partita, giocatori per ruolo).

## Architettura in breve

- **`engine/`** è puro: niente Spring e niente database.
  - `Table` è la partita vista dal motore: posti, storico delle azioni, impostazioni. Il branco è
    calcolato (`inPack`).
  - Ogni ruolo è un `RoleBehavior` in `engine/roles`. `targets()` è l'unica fonte delle regole
    sui bersagli.
  - `NightResolver.resolve`, `DayResolver` (voto, ballottaggi, peste a catena, `EXTRA`),
    `VictoryChecker`, `ActionOptions` (la lista delle azioni possibili per il frontend).
  - Lo stato dei poteri si ricava dal log (D10): dorky entrato nel branco, unzione, furia ed
    esplorazione usate, carpentiere, ultimo protetto.
- **`service/`**:
  - `GamePlayService`: `POST /game/actions/{id}` per giocare la sottofase, `GET` per le opzioni;
  - `GameCommandService`: `POST /game/status/{id}` con `END_GAME`, `PREVIOUS_PHASE`,
    `PREVIOUS_SUBPHASE`, `SKIP_DAY`, `TIMER_EXTEND`, `TIMER_EXPIRE`;
  - `GameViewService` + `RoleVisibility`: chi vede quali ruoli;
  - `GameService`: creazione partita, mazzo, equilibrio;
  - `GameTables`, `GameTimer`.
- **I test usano il postgres di sviluppo** (docker, porta 5434). Se falliscono per la
  connessione, lancia `docker compose up -d` da `backend/`.
- Comandi:
  - `./mvnw -q test` per far girare tutto;
  - `./mvnw test 2>&1 | grep "Tests run:" | tail -1` per il totale;
  - `./mvnw -q test -Dtest=NomeTest` per un solo file.

## Dove servono più test (proposta, da discutere con me prima di partire)

**Motore, notte** (`NightResolverTest`, `TableTest`, `ActionOptionsTest`):
- **ordine di risoluzione e blocchi:**
  - l'illusionista blocca il veggente, il cavaliere, lo sceriffo, il berserker in furia,
    l'esploratore, il dorky;
  - l'illusionista bloccato da chi? Verifica la regola;
  - il blocco conta comunque come visita.
- **cavaliere:**
  - protegge lo stesso giocatore due notti di seguito (rifiutato), anche quando la protezione
    precedente era bloccata;
  - protegge l'hobbit;
  - protegge il criceto (il criceto muore).
- **hobbit:** immune con più lupi vivi, anche a furia ed esplorazione; con un solo lupo vivo è
  vulnerabile.
- **criceto:** contro veggente, lupi, esploratore, furia, sceriffo.
- **kamikaze**, tutte le combinazioni di visitatori:
  - attaccante, cavaliere, veggente, untore, illusionista, sceriffo, visitatori bloccati;
  - kamikaze protetto;
  - kamikaze ucciso dalla furia attraverso il cavaliere: muore anche il berserker? Verifica;
  - due kamikaze.
- **branco dinamico:**
  - cucciolo e dorky in tutte le sequenze di morte dei lupi, tra notte e giorno;
  - `puppyMayAttack` per i vari round di morte;
  - il dorky che indica il cucciolo;
  - il dorky che indica un lupo poi morto.
- **sceriffo:** contro ogni tipo di ruolo (regole 20 e 22); azione omessa.
- **medium:** prima notte; nessun morto; morto di giorno o di notte; vede il cucciolo e il dorky.
- **validazione:**
  - azioni duplicate, attore morto, tipo sbagliato per il ruolo;
  - due `MAUL`, `MAUL` + `RAGE`, una sola `RAGE`, `RAGE` sullo stesso bersaglio;
  - `EXPLORE` già usata, furia già usata.

**Motore, giorno** (`DayResolverTest`):
- **voti:**
  - tutti i pareggi possibili al primo voto (2, 3 o più a pari merito);
  - ballottaggio senza votanti (regola 25);
  - pareggio al `BALLOT_2` (sorteggio con un `Random` dal seme fisso);
  - voto per se stessi;
  - votante doppio o mancante;
  - morti che votano al `VOTE` e non al ballottaggio.
- **peste:**
  - la catena con il tavolo circolare in tutte le direzioni;
  - i vicini morti saltati;
  - l'unto che è anche candidato;
  - la catena che arriva all'untore stesso;
  - l'unzione di un round precedente non vale;
  - l'untore bloccato la notte.
- **`EXTRA`:**
  - Sam votato (vendetta valida, doppia, su un morto, su se stesso);
  - Sam non votato;
  - carpentiere, prima e seconda volta;
  - il votato colpito dalla peste (rifiutato).

**Vittoria** (`VictoryCheckerTest`):
- la regola 14 con tutte le combinazioni: giuda, illusionista, dorky fuori dal branco, cucciolo
  fuori dal branco, i quattro ruoli che possono ancora uccidere un lupo;
- il giullare giustiziato, salvato dal carpentiere, morto di peste;
- il criceto vivo all'ultimo lupo;
- il pareggio numerico.

**Service e flow** (MockMvc):
- **creazione partita:**
  - `LARGER_ROLE_NUMBER`, mazzo sbilanciato, `maxNumber` dei ruoli;
  - giocatori duplicati, giocatore in un'altra partita, il master tra i giocatori, MASTER_FREE;
  - `timerMinutes` 0, 31, null.
- **`RoleVisibility`:**
  - matrice ruolo che guarda × ruolo guardato, per master, giocatore, spettatore, partita finita
    e MASTER_FREE;
  - con `WOLVES_KNOW_DORKY` e senza;
  - giuda.
- **comandi:**
  - `PREVIOUS_SUBPHASE` e `PREVIOUS_PHASE` da ogni sottofase;
  - `EXTRA` non è mai la destinazione;
  - partite finite di notte, al rogo e per la peste;
  - carpentiere annullato;
  - `SKIP_DAY` nei vari stati;
  - il timer non riparte con la peste in `VOTE`;
  - proroga e scadenza in `EXTRA` (400).
- **partite intere end-to-end:** almeno una per fazione vincente (villici, lupi, criceto,
  giullare), con molti ruoli insieme.
- **sicurezza:** 401 senza login, 403 per chi non è il master, 404 per una partita inesistente,
  CSRF.
- **bug del vecchio codice B1–B24:** un test per ognuno che dimostri che non c'è più, o che sia
  diventato una regola.

## Prima mossa

Leggi il contesto, poi proponimi un piano:
- come dividi il lavoro tra i subagent (file per file);
- quali regole ti sembrano ambigue, come domande numerate.

Non lanciare nessun subagent finché non ti do l'ok.
