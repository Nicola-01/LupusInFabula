# Ruoli nuovi (proposte, dopo il motore)

Ruoli che non esistono nel gioco originale (PDF, vecchio codice). Si aggiungono **dopo** il motore
dello step 5, quando le regole di base sono già testate. Per ognuno: cosa fa, come si appoggia al
motore, cosa resta da decidere.

## Concetto comune: la "visita"

Di notte, un giocatore che compie un'azione **con un bersaglio** va a casa del bersaglio: è una
**visita**. Il log delle azioni (`game_action`, una riga per azione con `actor` e `target`) contiene
già tutte le visite, quindi non servono tabelle nuove: "chi è andato da X stanotte?" è una query
sulle azioni della notte con `target = X`.

Regole proposte:
- conta solo un'azione con bersaglio; "nessun bersaglio" = resta a casa;
- per il branco visita solo il **lupo che attacca** (quello scelto da tutti, regola B di
  `MASTER_FREE`), non gli altri lupi;
- un'azione **bloccata** dall'illusionista conta come visita: il giocatore è uscito, solo il suo
  potere non ha avuto effetto (deciso);
- l'illusionista stesso visita il suo bersaglio.

Usata da: Sorvegliante, Pedinatore, e dal Kamikaze modificato (`rules.md`, sezione 12, regola 3).

## Concetto comune: il lupo designato

I lupi devono scegliere **chi** attacca solo se nel mazzo c'è un ruolo per cui conta l'attaccante (`rules.md`, sezione 12,
regola 43; `pack-attack.md`, sezione 1). Oggi: illusionista e kamikaze. Conta il **mazzo**: vale anche se quel ruolo è
morto o non è stato distribuito.

| Ruolo nuovo | Richiede il lupo designato? | Perché |
|---|---|---|
| Sorvegliante | **Sì** | vede chi è andato a casa della vittima |
| Pedinatore | **Sì** | vede se il giocatore seguito è uscito, e da chi |
| Lupo artificiere | No, da solo | conta solo contro il kamikaze, che lo richiede già |
| Ladro | **Da decidere** | sì solo se il furto può toccare l'attacco del lupo derubato quella stessa notte |

Quando si aggiunge un ruolo con "Sì" va messo in `GameSteps.collectiveMaul`, con un test. Se si dimentica, l'attacco resta
collettivo e l'attaccante salvato è solo tecnico (il primo lupo per posto): il ruolo darebbe una risposta falsa.

## Sorvegliante (fazione villici)

Ogni notte sceglie un giocatore e ne sorveglia la casa. Al mattino l'app gli dice **chi** è andato
a casa di quel giocatore (gli username, non i ruoli).

Da decidere:
- può sorvegliare se stesso? lo stesso giocatore due notti di seguito?
- vede anche le visite bloccate?
- da quale notte agisce (dalla prima come il veggente)?

**Lupo designato: sì.** Se sorveglia la vittima dei lupi vede il nome dell'attaccante, quindi i lupi devono averlo scelto.

## Pedinatore (fazione villici)

Ogni notte segue un giocatore. Al mattino l'app gli dice **se è uscito** e, se sì, **da chi** è
andato. È il ruolo "sa se una persona è uscita di casa durante la notte".

Da decidere:
- se il seguito è nel branco ma non è l'attaccante, risulta "rimasto a casa" (coerente con la
  regola delle visite) — va bene, o è troppo forte/debole?
- stesse domande del sorvegliante (se stesso, due notti di seguito, prima notte).

**Lupo designato: sì.** Se segue un lupo, la risposta cambia: l'attaccante è uscito, gli altri sono rimasti a casa.

## Lupo artificiere (branco)

Membro del branco (in `PACK`, vede e viene visto dai lupi). Se è lui il **lupo che attacca** il
kamikaze, la bomba è disinnescata: muore solo il kamikaze, nessun altro visitatore.

Viene dal PDF (p. 4: "wolf bombarder can defuse the bomb"), dove però il ruolo non è descritto.

Da decidere:
- disinnesca solo se attacca lui, o anche se il kamikaze viene ucciso da altri (sceriffo, berserker)
  quella notte?
- il veggente lo vede lupo? (proposta: sì, come il lupo)
- `maxNumber` (proposta: 1).

**Lupo designato: non lo richiede da solo.** Serve sapere se attacca lui solo quando c'è il kamikaze, che nel mazzo lo
richiede già. Senza kamikaze non ha nulla da disinnescare.

## Ladro (neutrale)

Ruba il potere di un altro giocatore, **senza sapere quale sia**: lo scopre solo usandolo (o non lo
scopre mai, se il potere non ha effetti visibili).

Da decidere (più avanti, come gli altri):
- una volta per partita o ogni notte?
- la vittima perde il potere (furto) o lo tengono entrambi (copia)? per sempre o per una notte?
- cosa succede se ruba un ruolo senza poteri (contadino, massone): niente, o lo sa?
- con chi vince: da solo (come il giullare) o con la fazione del ruolo rubato?
- può rubare il potere di un lupo? se sì, entra nel branco o sbrana da solo?
- l'app come gli mostra le azioni possibili senza rivelargli il ruolo (es. "Usa il potere su..."
  con l'effetto spiegato solo dopo)?

**Lupo designato: da decidere, dipende dalle risposte sopra.** Sì se il furto a un lupo ferma o cambia il suo attacco in
quella stessa notte, come il blocco dell'illusionista. No se ha effetto solo dalla notte dopo o se è una copia. Se ruba il
potere di un ruolo che lo richiede (illusionista, sorvegliante, ...), quel ruolo è già nel mazzo: non cambia nulla.

## Impatto sul codice (quando si fanno)

- nuovi valori in `Role` (tipo, fazione, `maxNumber`, descrizione) e, se servono, in `ActionType`
  (es. `WATCH`, `TRACK`);
- una classe per ruolo in `engine/roles`, come gli altri;
- le visite calcolate da `NightState` alla risoluzione, una volta sola per notte, e usate da
  sorvegliante, pedinatore e kamikaze;
- i ruoli nuovi entrano anche nell'equilibrio buoni/cattivi (`GameService.unbalanced`) tramite il
  loro `RoleType`.
- i ruoli che richiedono il lupo designato (tabella sopra) vanno aggiunti a `GameSteps.collectiveMaul`; il frontend non
  cambia, perché legge `collective` dal server.
