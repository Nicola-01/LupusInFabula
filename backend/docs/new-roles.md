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

Usata da: Sorvegliante, Pedinatore, Puttana, Avvoltoio, e dal Kamikaze modificato (`rules.md`, sezione 12, regola 3).

## Concetto comune: il lupo designato

I lupi devono scegliere **chi** attacca solo se nel mazzo c'è un ruolo per cui conta l'attaccante (`rules.md`, sezione 12,
regola 43; `pack-attack.md`, sezione 1). Oggi: illusionista e kamikaze. Conta il **mazzo**: vale anche se quel ruolo è
morto o non è stato distribuito.

| Ruolo nuovo | Richiede il lupo designato? | Perché |
|---|---|---|
| Sorvegliante | **Sì** | vede chi è andato a casa della vittima |
| Pedinatore | **Sì** | vede se il giocatore seguito è uscito, e da chi |
| Puttana | **Da decidere** | no con le regole base (conta solo dove attacca il branco); sì se muore andando dal lupo che attacca |
| Lupo artificiere | No, da solo | conta solo contro il kamikaze, che lo richiede già |
| Ladro | **Da decidere** | sì solo se il furto può toccare l'attacco del lupo derubato quella stessa notte |
| Traghettatore | **Da decidere** | sì se lo scambio può toccare il lupo che attacca (es. chi agisce su di lui finisce su un altro) |
| Oste | **Sì** | se invita il lupo che attacca, l'attacco non ha effetto, come con l'illusionista |
| Falsario | No | cambia solo la risposta del veggente |
| Avvoltoio, Boia, Pifferaio, Scommettitore | No | conta chi muore o chi è vivo, non quale lupo ha attaccato |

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

## Puttana (fazione villici, da confermare)

Da implementare. Ogni notte può andare a casa di un altro giocatore, oppure restare a casa. È una **visita**.

Regole decise:
- se è uscita e i lupi attaccano **lei**, non muore: in casa non c'è nessuno;
- se i lupi attaccano il giocatore da cui è andata, **muoiono entrambi**;
- se resta a casa, i lupi la uccidono normalmente.

Da decidere:
- se va a casa di un lupo, muore? (proposta: sì, altrimenti uscire è quasi sempre conveniente)
- se il cavaliere protegge il padrone di casa, si salvano entrambi? (proposta: sì)
- se il padrone di casa è immune (criceto, hobbit con il branco), lei muore lo stesso?
- esploratore, berserker e sceriffo: se attaccano lei mentre è fuori, falliscono anche loro? (proposta: sì)
- se l'illusionista la blocca, resta a casa e può morire lì? Oggi un'azione bloccata conta comunque come visita: per lei
  serve una regola esplicita.
- può andare dallo stesso giocatore due notti di seguito?

**Lupo designato: da decidere.** Con le regole base no. Sì se andare da un lupo ha un effetto diverso a seconda che sia o
no quello che attacca.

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

## Traghettatore (neutrale, fazione villici)

Da implementare. Ogni notte sceglie due giocatori e li scambia: chi agisce su uno finisce sull'altro.

Da decidere:
- può scegliere se stesso? la stessa coppia due notti di seguito?
- ordine rispetto all'illusionista: chi agisce prima, e il blocco segue lo scambio?
- la visita va al bersaglio scelto o a quello reale? (conta per kamikaze, Sorvegliante, Pedinatore, Avvoltoio)
- se i lupi finiscono su un membro del branco, muore?
- chi ha agito viene avvisato dello scambio? (proposta: no)

**Lupo designato: da decidere, dipende dalle risposte sopra.**

## Oste (neutrale, fazione villici)

Da implementare. Ogni notte invita un giocatore: il potere dell'invitato non ha effetto, e chi va a casa sua non lo trova
e fallisce.

Da decidere:
- può invitare se stesso? lo stesso giocatore due notti di seguito? (proposta: no a entrambe)
- ferma anche esploratore, berserker e sceriffo, che passano la protezione del cavaliere?
- l'unzione dell'untore fallisce? e l'esplosione del kamikaze?
- chi trova la casa vuota lo sa? l'invitato viene avvisato al mattino?
- se i lupi attaccano l'oste, muore anche l'invitato?

**Lupo designato: sì.** Se invita un lupo, il risultato cambia a seconda che sia o no quello che attacca.

## Falsario (neutrale, fazione lupi)

Da implementare. Ogni notte trucca un giocatore: per quella notte il veggente lo vede al contrario (lupo o non lupo).

Da decidere:
- può truccare se stesso? lo stesso giocatore due notti di seguito?
- vale anche per il medium, se il giocatore truccato muore? (proposta: no, solo veggente)
- il criceto truccato e sondato muore lo stesso? (proposta: sì)
- si può mettere nel mazzo senza veggente? (sarebbe inutile)

**Lupo designato: no.** Non tocca l'attacco.

## Avvoltoio (ruba vittoria)

Da implementare. Ogni notte va a casa di un giocatore: se quel giocatore muore quella notte, prende un punto. Con
abbastanza punti vince da solo. La sua azione è una **visita**.

Regole proposte (da confermare):
- agisce dalla prima notte e non può scegliere se stesso;
- vale qualunque morte notturna, non solo quella dei lupi;
- se l'illusionista lo blocca, niente punto;
- se muore quella stessa notte, niente punto né vittoria;
- lo sceriffo lo uccide, come gli altri ruba vittoria; il veggente lo vede "non lupo";
- al punto decisivo la partita finisce al mattino.

Da decidere:
- quanti punti servono: 2 o 3, fissi o in base al numero di giocatori?
- i punti sono segreti o al mattino l'app glieli mostra?

## Boia (ruba vittoria)

Da implementare. All'inizio l'app gli assegna un bersaglio tra i villici. Vince da solo se il bersaglio finisce al rogo
mentre lui è vivo. Nessun potere notturno.

Da decidere:
- se il bersaglio muore in altro modo: diventa giullare (proposta), riceve un nuovo bersaglio o non può più vincere?
- il bersaglio può essere il carpentiere, che la prima volta rifiuta il rogo?
- vince anche se il bersaglio muore per la vendetta di Sam? (proposta: no, conta solo il rogo)

## Pifferaio (ruba vittoria)

Da implementare. Ogni notte incanta un giocatore. Vince da solo quando tutti gli altri giocatori vivi sono incantati.

Da decidere:
- quanti ne incanta a notte: uno, o di più nelle partite grandi?
- gli incantati lo sanno? si conoscono tra loro?
- la vittoria si controlla solo al mattino o anche dopo una morte di giorno?
- se muore, l'incanto sparisce? (proposta: sì, non può più vincere)

## Scommettitore (ruba vittoria)

Da implementare. La prima notte punta in segreto su un altro giocatore. Vince se quel giocatore è vivo a fine partita,
anche se lo scommettitore è morto.

Da decidere:
- ruba la vittoria o la condivide con la fazione che ha vinto?
- se la puntata muore, ha perso o può puntare di nuovo?
- la puntata bloccata dall'illusionista si ripete la notte dopo?
- cosa succede se un altro ruba vittoria chiude la partita?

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
- ogni ruba vittoria richiede anche un nuovo valore in `WinFaction` e il suo controllo di vittoria.
