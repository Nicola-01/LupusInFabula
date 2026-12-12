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

## Sorvegliante (fazione villici)

Ogni notte sceglie un giocatore e ne sorveglia la casa. Al mattino l'app gli dice **chi** è andato
a casa di quel giocatore (gli username, non i ruoli).

Da decidere:
- può sorvegliare se stesso? lo stesso giocatore due notti di seguito?
- vede anche le visite bloccate?
- da quale notte agisce (dalla prima come il veggente)?

## Pedinatore (fazione villici)

Ogni notte segue un giocatore. Al mattino l'app gli dice **se è uscito** e, se sì, **da chi** è
andato. È il ruolo "sa se una persona è uscita di casa durante la notte".

Da decidere:
- se il seguito è nel branco ma non è l'attaccante, risulta "rimasto a casa" (coerente con la
  regola delle visite) — va bene, o è troppo forte/debole?
- stesse domande del sorvegliante (se stesso, due notti di seguito, prima notte).

## Lupo artificiere (branco)

Membro del branco (in `PACK`, vede e viene visto dai lupi). Se è lui il **lupo che attacca** il
kamikaze, la bomba è disinnescata: muore solo il kamikaze, nessun altro visitatore.

Viene dal PDF (p. 4: "wolf bombarder can defuse the bomb"), dove però il ruolo non è descritto.

Da decidere:
- disinnesca solo se attacca lui, o anche se il kamikaze viene ucciso da altri (sceriffo, berserker)
  quella notte?
- il veggente lo vede lupo? (proposta: sì, come il lupo)
- `maxNumber` (proposta: 1).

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

## Impatto sul codice (quando si fanno)

- nuovi valori in `Role` (tipo, fazione, `maxNumber`, descrizione) e, se servono, in `ActionType`
  (es. `WATCH`, `TRACK`);
- una classe per ruolo in `engine/roles`, come gli altri;
- le visite calcolate da `NightState` alla risoluzione, una volta sola per notte, e usate da
  sorvegliante, pedinatore e kamikaze;
- i ruoli nuovi entrano anche nell'equilibrio buoni/cattivi (`GameService.unbalanced`) tramite il
  loro `RoleType`.
