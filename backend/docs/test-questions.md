# Domande aperte dalla campagna di test (da fare all'utente)

Per ognuna: cosa fa oggi il codice e cosa ho testato nel frattempo.

Tutte risposte il 2026-11-29: decisioni nelle regole 31 e 52–55 di `docs/rules.md`; il punto 5 è il bug T4; B18, B20 e B21 restano fuori.

## Sezione 1 di `expected-behavior.md` (lettura senza account)

1. **POST anonimo senza token CSRF.** `POST /game/status/{id}` senza sessione e senza CSRF risponde
   403, non 401: il filtro CSRF di Spring rifiuta la richiesta prima del controllo del login. Va
   bene 403, o deve essere 401? Test: `AnonymousViewFlowTest.anonymousPostWithoutCsrfIs401`
   (`@Disabled("QUESTION: ...")`).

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
