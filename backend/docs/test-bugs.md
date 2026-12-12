# Bug trovati dalla campagna di test

Ogni bug ha un test `@Disabled("BUG: ...")` che lo dimostra: per verificarlo, togli `@Disabled` e
lancia il test. La correzione si fa in un'altra chat. Le regole citate sono in `docs/rules.md`,
sezione 12.

## T1 — Cavaliere: la protezione bloccata non conta per la notte dopo

**Risolto:** conta solo la `PROTECT` della notte precedente, bloccata o no (`KnightBehavior.lastNightProtection`).

- **Regola:** 39. Conta solo la notte precedente, che la protezione sia stata bloccata o no.
- **Scenario A:** round 1, il cavaliere protegge 4 ed è bloccato. Round 2, protegge di nuovo 4.
  - Atteso: rifiutato (`InvalidActionException`).
  - Ottenuto: accettato.
- **Scenario B:** round 1 protegge 4, round 2 protegge 5 ed è bloccato. Round 3, protegge 4.
  - Atteso: ammesso.
  - Ottenuto: rifiutato ("cannot choose seat 4 for PROTECT").
- **Scenario C:** le opzioni (`ActionOptions`) dello scenario A.
  - Atteso: 4 non è tra i bersagli.
  - Ottenuto: 4 è tra i bersagli.
- **Causa probabile:** `KnightBehavior.lastEffectiveProtection` cerca l'ultima `PROTECT` non
  bloccata di qualunque round, invece della `PROTECT` del round precedente.
- **Test:**
  - `NightBlockKnightTest.knightCannotRepeatAProtectionThatWasBlockedLastNight`
  - `NightBlockKnightTest.knightMayReturnToASeatAfterANightOnAnother`
  - `NightBlockKnightTest.knightOptionsExcludeLastNightsBlockedTarget`
- **Nota:** il test esistente `NightResolverTest.knightCanRepeatProtectionThatWasBlocked` verifica
  il vecchio comportamento e contraddice la regola 39: va cambiato insieme alla correzione.

## T2 — Hobbit: il cucciolo non è contato nel branco

**Risolto:** il cucciolo è sempre nel branco (regola 31); attacca solo se non c'è altro membro vivo.

- **Regola:** 40. Il branco comprende sempre il cucciolo, anche quando non può attaccare. L'hobbit
  muore solo se il branco vivo ha un solo membro.
- **Scenario A:** lupo e cucciolo vivi, il lupo sbrana l'hobbit.
  - Atteso: l'hobbit sopravvive.
  - Ottenuto: muore.
- **Scenario B:** dorky entrato nel branco e cucciolo vivi (lupo morto), il dorky sbrana l'hobbit.
  - Atteso: l'hobbit sopravvive.
  - Ottenuto: muore.
- **Causa probabile:** `NightState.strike` usa `table.aliveInPack()`. `Table.inPack` conta il
  cucciolo solo quando è rimasto senza altri membri vivi. Serve il conteggio "lupo-aware", come
  `RoleVisibility.wolfAware`.
- **Test:**
  - `NightBlockKnightTest.hobbitIsImmuneWhenAWolfAndThePuppyAreAlive`
  - `NightBlockKnightTest.hobbitIsImmuneWithAJoinedDorkyAndThePuppy`

## T3 — Medium: cucciolo e dorky morti non risultano lupi

**Risolto:** `MediumBehavior` vede sempre lupi il cucciolo e il dorky morti (regola 44).

- **Regola:** 44. Il medium vede sempre come lupi il cucciolo e il dorky morti.
- **Scenario A:** cucciolo morto mentre il lupo è vivo, il medium lo guarda.
  - Atteso: `wolf = true`.
  - Ottenuto: `false`.
- **Scenario B:** dorky morto senza essere mai entrato nel branco, senza impostazioni, il medium
  lo guarda.
  - Atteso: `wolf = true`.
  - Ottenuto: `false`.
- **Causa probabile:** `MediumBehavior` usa `SeerBehavior.seenAsWolf`, che guarda lo stato del
  branco di adesso.
- **Test:**
  - `PackDynamicsTest.mediumSeesADeadPuppyAsAWolf`
  - `PackDynamicsTest.mediumSeesADeadDorkyWhoNeverJoinedAsAWolf`

## T4 — `LARGER_ROLE_NUMBER` accetta tante carte quanti giocatori

**Risolto:** `GameService.deal` rifiuta carte <= giocatori con `LARGER_ROLE_NUMBER` (400).

- **Regola:** 55. Servono piu' carte che giocatori.
- **Scenario:** `LARGER_ROLE_NUMBER`, 5 giocatori, 5 carte bilanciate.
  - Atteso: creazione rifiutata (400).
  - Ottenuto: 201.
- **Causa probabile:** con `larger == true`, `GameService.deal` non controlla `deck.size() > seated`.
- **Test:** `GameCreationFlowTest.largerRoleNumberWithSameCountIsInvalid`

## T5 — MASTER_FREE: all'unto viene offerto di segnalare se stesso

**Risolto:** `MasterFreeService.options` toglie il sedile di chi chiede dai bersagli `PLAGUE` (e scarta l'opzione se non ne resta).

- **Regola:** sezione 5.2 di `expected-behavior.md` (l'unto non segnala se stesso). Il README del
  motore stabilisce che le opzioni offerte e la validazione della POST seguono le stesse regole.
- **Scenario:** MASTER_FREE, in `VOTE`; l'unto chiede `GET /game/actions/{id}`.
  - Atteso: nessuna opzione `PLAGUE` che abbia lui stesso tra i bersagli.
  - Ottenuto: un'opzione `PLAGUE` con bersaglio sé stesso, che la POST poi rifiuta con 400.
- **Test:** `MasterFreeFixesFlowTest.anointedOptionsDoNotOfferHimself`. Quando il bug è corretto,
  il test controlla anche l'altra metà del caso: un altro vivo vede l'unto tra i bersagli.
