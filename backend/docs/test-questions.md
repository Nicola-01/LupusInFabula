# Domande aperte dalla campagna di test (da fare all'utente)

Per ognuna: cosa fa oggi il codice e cosa ho testato nel frattempo.

Tutte risposte il 2026-11-29: decisioni nelle regole 31 e 52–55 di `docs/rules.md`; il punto 5 è il bug T4; B18, B20 e B21 restano fuori.

## Sezione 1 di `expected-behavior.md` (lettura senza account)

Risposta (2026-11-29): 403 va bene, il filtro CSRF viene prima del controllo del login. Il test è diventato `AnonymousViewFlowTest.anonymousPostWithoutCsrfIs403` ed è attivo.

## Sezioni 3 e 4 di `expected-behavior.md` (MASTER_FREE, risposte private)

Note di implementazione che mi sembrano in contrasto con `rules.md` o con la sezione stessa:

1. **Peste in EXTRA in MASTER_FREE.** Secondo la nota, in MASTER_FREE le segnalazioni di peste
   valgono solo in VOTE, BALLOT_1 e BALLOT_2. Ma la regola 10 dice che l'unto muore "in qualunque
   sottofase del giorno, EXTRA compresa", e in MASTER_FREE l'EXTRA esiste quando il votato è Sam.
   Un unto che parla mentre Sam sceglie la vendetta può morire? Per ora non è testato.
2. **Notte senza conferme e senza timer.** Secondo la nota, una notte in cui nessuno deve
   confermare (es. il branco non può attaccare e gli altri sono tutti contadini) si chiude solo con
   `TIMEOUT`. Senza timer però `TIMEOUT` dà 400, quindi la partita resta bloccata per sempre. La
   notte deve risolversi da sola quando non c'è nessuna conferma richiesta?
3. **Risposte a partita finita, da anonimo.** La sezione 4 dice che `GET /game/insights` richiede il
   login, la nota dice che a partita finita le risposte sono di tutti "anche per uno spettatore o un
   anonimo". Un anonimo su una partita finita riceve 401 o le risposte? Per ora è testato solo lo
   spettatore loggato.
4. **L'unto che segnala se stesso.** Le segnalazioni possono venire da qualunque vivo, unto
   compreso: l'unto può contribuire alla propria maggioranza. Va bene? Per ora non è testato.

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
