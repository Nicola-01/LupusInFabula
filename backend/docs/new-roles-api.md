# Ruoli nuovi: regole scelte e contratto API

Contratto tra backend e frontend per 11 ruoli nuovi (idee e dubbi originali: `new-roles.md`). Le regole segnate **[default]**
le ha scelte Claude per poter partire: l'utente può cambiarle. Il **Ladro non è incluso**: le sue regole sono ancora aperte.

## 1. Ruoli

| `Role` | Nome it | `RoleType` | Vince con (`WinFaction`) | Azione di notte | Bersagli |
|---|---|---|---|---|---|
| `WATCHMAN` | Sorvegliante | GOOD | FARMERS | `WATCH` | 1, vivo, non se stesso |
| `TRACKER` | Pedinatore | GOOD | FARMERS | `TRACK` | 1, vivo, non se stesso |
| `HARLOT` | Cortigiana | GOOD | FARMERS | `VISIT` (facoltativa) | 1, vivo, non se stessa, non lo stesso di ieri |
| `WOLF_BOMBER` | Lupo artificiere | EVIL | WOLVES | `MAUL` con il branco | come il lupo |
| `FERRYMAN` | Traghettatore | NEUTRAL | FARMERS | `SWAP` | **2 diversi**, vivi, anche se stesso |
| `INNKEEPER` | Oste | NEUTRAL | FARMERS | `INVITE` | 1, vivo, non se stesso, non lo stesso di ieri |
| `FORGER` | Falsario | NEUTRAL | WOLVES | `DISGUISE` | 1, vivo, anche se stesso, non lo stesso di ieri |
| `VULTURE` | Avvoltoio | VICTORY_STEALER | VULTURE | `SCAVENGE` | 1, vivo, non se stesso |
| `HANGMAN` | Boia | VICTORY_STEALER | HANGMAN | nessuna | - |
| `PIPER` | Pifferaio | VICTORY_STEALER | PIPER | `CHARM` | 1 o **2**, vivi, non incantati, non se stesso |
| `GAMBLER` | Scommettitore | VICTORY_STEALER | GAMBLER | `BET` finché non ha una scommessa valida | 1, vivo, non se stesso |

Tutti `maxNumber` 1. Tutti agiscono dalla prima notte. Un'azione con più bersagli sono **più righe** con lo stesso `actor` e
`type` e `target` diversi, come già le due `RAGE` del berserker.

## 2. Regole

Ordine della notte: `BLOCK`, `SWAP`, `INVITE`, `VISIT`, `DISGUISE`, `PROTECT`, `MAUL`, `EXPLORE`, `RAGE`, `INVESTIGATE`, `SHOT`,
`PLAGUE`, `CHARM`, `BET`, `LOOK`, `POINT`, poi le morti, poi `SCAVENGE`, `WATCH`, `TRACK` (leggono il risultato).

- **Traghettatore.** Chi sceglie A finisce su B e viceversa. Lo scambio vale per tutte le azioni tranne `BLOCK`, `SWAP`,
  `POINT`, `LOOK`, `WATCH`, `TRACK` **[default]**. La visita va al bersaglio **reale**. Se il branco finisce su un proprio membro,
  quello muore **[default]**. Chi ha agito non viene avvisato: la risposta gli arriva a nome del bersaglio che aveva scelto.
  I divieti "non lo stesso di ieri" guardano il bersaglio **scelto**.
- **Fuori casa.** Un invitato dell'oste e una cortigiana uscita non sono a casa. Ogni azione che finisce su di loro fallisce con
  esito `NOBODY_HOME`, anche `EXPLORE`, `RAGE` e `SHOT` (lo sceriffo non muore); il veggente non riceve risposta. Non dipendono
  dalla casa: `BLOCK`, `SWAP`, `INVITE`, `POINT`, `LOOK`, `WATCH`, `TRACK`, `BET`, `SCAVENGE`.
- **Oste.** L'azione dell'invitato non ha effetto (esito `INVITED`) e non è una visita: risulta andato dall'oste. Fanno eccezione
  `BLOCK` e `SWAP`, che avvengono prima dell'invito. L'oste resta a casa: `INVITE` non è una sua visita. L'invitato lo sa
  al mattino. Se un attacco del branco uccide l'oste, muore anche l'invitato **[default]**.
- **Cortigiana.** Se esce e attaccano lei, non muore. Se un attacco del branco uccide il padrone di casa, muore anche lei; se
  il padrone è protetto o immune si salvano entrambi **[default]**. Se va da un membro del branco muore **[default]**. Se è
  bloccata o invitata non esce a trovare nessuno; bloccata resta a casa e lì può morire. Bersaglio `null` = resta a casa.
- **Falsario.** La risposta del veggente sul truccato è invertita. Solo il veggente, non il medium. Il criceto sondato muore lo stesso.
- **Sorvegliante.** Al mattino riceve i nomi di chi è andato dal sorvegliato (lui escluso), anche bloccati. Mai i ruoli.
- **Pedinatore.** Al mattino riceve da chi è andato il pedinato (0, 1 o 2 nomi). Un lupo che non attacca è rimasto a casa.
- **Visite.** Ogni azione con bersaglio è una visita alla casa reale, anche se bloccata o se la casa è vuota. Eccezioni: `INVITE` (è
  l'invitato ad andare dall'oste), le azioni `INVITED` e la cortigiana bloccata (resta a casa). Quindi anche sorvegliante,
  pedinatore, avvoltoio e gli altri muoiono se visitano un kamikaze che esplode.
- **Scambio su se stessi.** Se per lo scambio l'oste o la cortigiana finiscono su se stessi, l'azione non ha effetto.
- **Lupo artificiere.** È nel branco e il veggente lo vede lupo. Se il `MAUL` che uccide il kamikaze è suo, nessuna esplosione.
- **Avvoltoio.** Un punto se il bersaglio muore quella notte, per qualunque causa, e l'avvoltoio è vivo e non bloccato o invitato.
  Vince al mattino con 2 punti (fino a 8 giocatori) o 3 (da 9) **[default]**.
- **Boia.** Il bersaglio è un `GOOD` scelto dal gioco all'inizio (hash dell'id, come il lupo del giuda). Vince se il bersaglio
  muore al rogo mentre lui è vivo. Se il bersaglio muore in altro modo, il boia vince se finisce lui al rogo **[default]**.
- **Pifferaio.** Incanta 1 giocatore a notte, 2 se i giocatori sono almeno 8 **[default]** (meno se ne restano meno). Vince quando è
  vivo e tutti gli altri vivi sono incantati, controllato dopo ogni morte e ogni notte. L'incantato lo sa, ma non sa da chi **[default]**.
- **Scommettitore.** Se la scommessa è bloccata o invitata, la rifà la notte dopo; se il giocatore puntato muore, ha perso.
  Quando vincerebbero villici o lupi, se il puntato è vivo vince lui, anche da morto **[default]**. Non batte gli altri ruba vittoria né il pareggio.
- **Precedenza delle vittorie:** giullare e boia (al rogo), avvoltoio, pifferaio, criceto, scommettitore, poi lupi o villici.
- **Lupo designato** (`GameSteps.collectiveMaul`): lo richiedono anche `WATCHMAN`, `TRACKER`, `INNKEEPER`.

## 3. API

### 3.1 `ActionOptionResponse`: campo nuovo `count`

`count: int` = quanti bersagli diversi mandare (una riga per bersaglio). 2 per `RAGE` e `SWAP`, 1 o 2 per `CHARM`, 1 per gli altri.
`VISIT` ha `required: false`; in MASTER_FREE per restare a casa si manda `VISIT` con `target: null`.

### 3.2 `LogEntryResponse`: campi nuovi (tutti nullable)

| Campo | Tipo | Significato | Chi lo vede |
|---|---|---|---|
| `landedOn` | string | bersaglio reale dopo uno scambio; `null` se uguale a `target` | master e fine partita |
| `outcome` | `NOBODY_HOME` \| `INVITED` \| `SCORED` | casa vuota; chi agiva era dall'oste; punto dell'avvoltoio | chi vede l'azione |
| `seen` | string[] | `WATCH`: chi è passato; `TRACK`: dove è andato. `[]` = nessuno; `null` = altra azione, bloccata o invitata | chi vede l'azione |

L'unzione pubblica dell'untore mostra come `target` l'unto **reale**. `blocked` resta solo l'illusionista.

### 3.3 `GET /game/marks/{publicId}` (nuovo)

Lo stato lasciato dai ruoli, da disegnare sui posti (`MarksResponse`):

```json
{ "marks": [{ "type": "CHARMED", "owner": "nick", "target": "anna", "round": 2 }], "pointsNeeded": null }
```

`pointsNeeded: int | null` = i punti con cui vince l'avvoltoio in questa partita, anche quando ne ha 0. Lo vedono l'avvoltoio, il
master e, a fine partita, tutti; per gli altri, e se nessuno ha quel ruolo, è `null`. I punti fatti sono i mark `POINT`.

| `type` | `owner` | `target` | Chi lo vede in corso |
|---|---|---|---|
| `CHARMED` | pifferaio | incantato (reale) | il pifferaio; l'incantato vede solo il suo, con `owner: null` |
| `HUNTED` | boia | bersaglio del boia (`round` 1) | il boia |
| `BET` | scommettitore | puntato (reale) | lo scommettitore |
| `POINT` | avvoltoio | morto che ha dato il punto | l'avvoltoio |
| `INVITED` | oste | invitato di quella notte | l'oste e l'invitato (che vede l'oste) |

Il master (partita con master) e, a fine partita, chiunque vede tutto. Solo notti chiuse, tranne `HUNTED` che c'è dall'inizio della partita. `round` dice da quale notte vale il segno:
il replay mostra a ogni passo i segni con `round` già passato. `CHARMED`, `HUNTED` e `BET` restano, `INVITED` vale solo per quel round.
Il comando per tornare indietro li cancella tutti da solo, perché sono calcolati dal log, tranne `HUNTED`: quello c'è dall'inizio e resta anche dopo un rewind.

### 3.4 Enum

`Role`, `ActionType` e `WinFaction` hanno i valori della sezione 1. Nuovo enum `ActionOutcome`, nuovo enum `MarkType`.
