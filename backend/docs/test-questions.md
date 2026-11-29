# Domande aperte dalla campagna di test (da fare all'utente)

Per ognuna: cosa fa oggi il codice e cosa ho testato nel frattempo.

Tutte risposte il 2026-11-29: decisioni nelle regole 31 e 52–55 di `docs/rules.md`; il punto 5 è il bug T4; B18, B20 e B21 restano fuori.

## Sezione 1 di `expected-behavior.md` (lettura senza account)

Risposta (2026-11-29): 403 va bene, il filtro CSRF viene prima del controllo del login. Il test è diventato `AnonymousViewFlowTest.anonymousPostWithoutCsrfIs403` ed è attivo.

## Sezioni 3 e 4 di `expected-behavior.md` (MASTER_FREE, risposte private)

Risposte (2026-11-29, passate dalla chat che implementa):
1. La peste in EXTRA in MASTER_FREE (quando c'è Sam) è ammessa: in implementazione.
2. Una notte senza conferme richieste non si risolve subito (contro il meta gaming). Il blocco senza
   timer è ancora da decidere: nessun test per ora.
3. `/game/insights`: le risposte sono solo del proprietario, con login, anche a partita finita; il
   master di una partita con master le vede tutte. In implementazione.
4. L'unto non può segnalare se stesso (400): in implementazione.
5. I test che dipendono dai ruoli estratti o dai voti casuali vanno resi deterministici: in corso.

## Sezione 5 di `expected-behavior.md`

Risposta (2026-11-29): da anonimo `GET /game/insights` risponde 401, perché il login è richiesto. La lista vuota vale per gli utenti loggati che non sono il proprietario. Test: `AnonymousViewFlowTest.anonymousInsightsAre401EvenAfterTheEnd`.

## Cose fatte di notte, da sapere

- Ho modificato `~/.claude/statusline.js` aggiungendo una riga che scrive il limite di utilizzo in
  `/tmp/claude-ratelimits.json`. Il backup è in `~/.claude/statusline.js.bak`.
- Il PC lo spegne lo script `~/.claude/afk/poweroff-at-limit.sh`. Si spegne al 98% del limite (5
  ore o 7 giorni) oppure a fine lavoro. Il log è in `~/.claude/afk/poweroff.log`.

## Riepilogo della notte (2026-11-29)

- **Test:** da 288 a **508**, 0 falliti, 8 `@Disabled`: 7 bug, in `docs/test-bugs.md` (T1 cavaliere,
  T2 hobbit e cucciolo, T3 medium), più la domanda 6 qui sopra.
- **File di test nuovi:**
  - motore: `engine/NightBlockKnightTest`, `KamikazeTest`, `PackDynamicsTest`,
    `NightValidationTest`, `DayVoteTest`, `DayPlagueExtraTest`, `VictoryRulesTest`;
  - service: `service/RoleVisibilityMatrixTest`;
  - controller: `controller/GameCreationFlowTest`, `GameCommandEdgeFlowTest`, `FullGameFlowTest`,
    `GameSecurityFlowTest`.
- **Regole:** la regola 51 (peste istantanea) è già rispettata dal codice: vittoria subito, sia in
  `VOTE` sia in `BALLOT_1`.
- **Documenti:** in `docs/rules.md` ho aggiunto le regole 39–51, nate dalle tue risposte. In `TODO.md`
  ho aggiunto la voce sul "wolfpack".
- **Altra chat:** `lupusinfabula-68` è stata avvisata delle regole 39, 40, 44 e 51.
- **Cose da sapere:**
  - nulla è committato;
  - `src/main` non è stato toccato;
  - i test esistenti non sono stati toccati, ma `NightResolverTest.knightCanRepeatProtectionThatWasBlocked`
    contraddice la regola 39.

## Sezione 8 di `expected-behavior.md` (log della partita)

Risposte (2026-11-29, passate dalla chat che implementa; regole 57 e 58): 1, 2 e 3 sì, il branco nel log comprende anche i morti; 4: il rogo resta `EXTRA`, anche se deciso a un ballottaggio. Il test è diventato `GameLogFlowTest.stakeDecidedAtTheFirstBallotHasDeathSubphaseExtra`, attivo.

Le domande:
1. Un dorky appena entrato nel branco vede le azioni notturne fatte dal branco **prima** che entrasse?
   La sezione dice "branco attuale", quindi sembra di sì.
2. Un membro del branco vede le azioni notturne di un compagno **morto**? Il compagno non è più nel
   "branco attuale".
3. Un giocatore morto vede il log come lo vedeva da vivo (regola 50)? Per esempio, un lupo morto
   continua a vedere le nuove azioni del branco?
4. Che `deathSubphase` ha chi muore al rogo? Oggi è sempre `EXTRA` (`GameSteps.stake`), anche quando
   il rogo è deciso al primo ballottaggio. Con `BALLOT_1` si vedrebbe nel replay in che ballottaggio è
   caduto. I valori `VOTE`, `BALLOT_1` e `BALLOT_2` restano comunque possibili per i morti di peste.
   Test in attesa: `GameLogFlowTest.stakeInTheFirstBallotIsDeathSubphaseBallot1` (`@Disabled`, si
   aspetta `BALLOT_1`).

## Sezione 9 di `expected-behavior.md` (WebSocket)

Risposta (2026-11-29, passata dalla chat che implementa, ora nella sezione 9): va bene così. In MASTER_FREE, all'apertura di ogni votazione (`VOTE` e ogni `BALLOT_*`), arrivano `update` e poi `votes` vuoto, che azzera i voti mostrati. `GameSocketFlowTest` ora lo verifica.

1. In MASTER_FREE, quando la notte finisce e si apre il voto, il codice manda alla stanza `update` e
   subito dopo `{"type":"votes","votes":{}}` (voti vuoti). La sezione 9 parla di `votes` solo dopo una
   conferma di voto accettata e alla connessione. Va bene così (la lista vuota "azzera" i voti della
   giornata prima), o deve arrivare solo `update`? Per ora `GameSocketFlowTest` scarta quel messaggio
   senza verificarlo.
