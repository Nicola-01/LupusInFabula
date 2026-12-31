# Attacco del branco e istruzioni al giocatore: spec

Stato: **approvata il 2026-12-29**. Aggiorna `rules.md` (MASTER_FREE B, regola 43).

## Perché

- Scegliere il lupo che attacca serve solo se un ruolo guarda chi attacca. Negli altri casi è un passo inutile.
- In una partita senza master il giocatore non capisce cosa deve fare: oggi non c'è nessuna istruzione.

**Obiettivi:** un passo in meno quando non serve, accordo del branco visibile, una frase che dice sempre cosa fare.
**Non obiettivi:** cambiare gli effetti dei ruoli, aggiungere una chat del branco, chiudere la notte senza Conferma.
**Da evitare:** che lo schermo riveli il ruolo a carta coperta, o che l'interfaccia riveli chi è morto o quali ruoli sono in gioco.

## 1. Quando serve il lupo designato

Serve se nel **mazzo** (`Game.deck`, pubblico) c'è `ILLUSIONIST` o `KAMIKAZE`. Il primo blocca un lupo preciso, il
secondo uccide chi lo visita. Non si guarda chi è vivo né chi è stato distribuito: lo rivelerebbe ai lupi.

`EXPLORE` e `RAGE` hanno sempre un autore preciso: l'esploratore o il berserker.

## 2. Chi sceglie cosa (MASTER_FREE)

Semplificato il 2026-12-29: il branco decide insieme solo **chi** attacca, il resto lo decide quel lupo.

1. **Lupo che attacca:** lo scelgono tutti insieme, toccandolo; serve l'accordo di tutto il branco vivo. Il passo c'è se i
   lupi che possono attaccare sono più di uno e il mazzo richiede il designato, oppure uno di loro ha un effetto da usare.
2. **Effetto:** solo il lupo scelto decide. L'attacco normale è già selezionato: lui lo cambia solo per usare il suo potere (effetto ancora disponibile). Il passo dell'attacco compare solo se il lupo ha più attacchi e nessuno è quello normale.
3. **Vittima:** solo il lupo scelto decide: una, due diverse per Furia.
4. **Conferma:** solo il lupo scelto. Basta la sua.

- Gli altri **suggeriscono** effetto e vittima: frecce e nomi si vedono in diretta, ma non bloccano e non confermano.
- Prima della conferma, se qualcuno cambia lupo si torna al passo 1. Dopo la conferma il lupo non si cambia più; lui può
  ancora cambiare effetto e vittima e confermare di nuovo, finché la notte è aperta.
- Finché il capobranco non conferma, il pulsante "Cambia lupo" ritira la propria scelta del lupo (come un secondo tocco su di lui) e il branco torna al passo della scelta del lupo.
- Se può attaccare un lupo solo (per esempio lupo e cucciolo), decide e conferma lui, senza passo 1.
- **Attacco di tutto il branco** (nessun lupo da scegliere: solo lupi normali, mazzo senza illusionista e kamikaze): non c'è
  chi decide, quindi tutti toccano la stessa vittima e tutti confermano.
- Le bozze viaggiano con il messaggio WebSocket `pack` e non si salvano sul server; il browser tiene la propria, così
  ricaricare la pagina non la perde.
- Il server accetta l'attacco solo dal lupo che attacca, e da uno solo per notte. Non controlla che il branco lo abbia
  scelto: l'accordo è solo nelle bozze.

**Con il master:** se il designato non serve, il master sceglie solo la vittima. Altrimenti resta com'è oggi.
Furia deve permettere due vittime anche qui.

## 3. Backend

- `ActionOptionResponse` ha un campo in più, `collective`: `true` per `MAUL` se il designato non serve.
- Con `collective` il server ignora l'`actor` ricevuto (che resta obbligatorio nel JSON) e mette il primo lupo per
  posto che può attaccare. Vale per il master e per MASTER_FREE, prima di confrontare le conferme.
- `game_action` tiene **una** riga per attacco, senza cambi di schema. In un attacco collettivo l'`actor` salvato è
  solo tecnico: nessuna regola lo guarda.
- `LogEntryResponse` ha un campo in più, `actors`: in un `MAUL` collettivo tutto il branco vivo all'inizio di quella
  notte, altrimenti il solo `actor`; vuoto se l'attore è nascosto. La visibilità delle righe non cambia.
- `ActionsResponse` ha un campo in più, `pack`: i membri vivi del branco, solo per chi ne fa parte, di notte in
  MASTER_FREE e se il branco può attaccare; altrimenti `[]`. Serve a sapere chi manca all'accordo.
- Messaggio WebSocket `pack`: `draft` è un oggetto `{"attack": "MAUL"|"EXPLORE"|"RAGE"|null, "actor": string|null,
  "targets": [string]}` con al massimo due `targets`. Il server aggiunge `round` e `sender`, come prima.
- `Table.packAt(round)` calcola il branco all'inizio di una notte: lupi e cucciolo sempre; il dorky se ha indicato un
  membro del branco in un round precedente, o se tutti gli altri erano morti prima di quella notte. Nessuna colonna
  su `game_player`: andrebbe corretta a ogni riavvolgimento.
- Le partite già salvate non si toccano: le loro righe si leggono con la stessa regola.

## 4. Tavolo e log

- Attacco collettivo: una freccia da ogni membro del branco alla vittima, e nel log "Japo, aiorT sbranano Nick".
- Attacco con designato, a notte conclusa (storyline e log): una freccia sola, dal designato.
- **Scelte in corso: la freccia parte sempre da chi ha scelto**, in ogni passo e per ogni attacco (Sbrana, Esplora,
  Furia), mai dal lupo designato. La propria è piena, quelle dei compagni sono sbiadite: così si vede chi ha scelto
  cosa e chi non è d'accordo.
- Passo del designato: la freccia va da chi sceglie al lupo scelto (se sceglie se stesso, la
  freccia esce dal suo posto e rientra). Nel passo della vittima il designato resta evidenziato sul tavolo.

## 5. Cosa deve fare il giocatore

Una frase sempre nello stesso posto, **sopra il tavolo**, sotto il titolo. Testi in inglese e italiano, senza toni
medievali. Annunciata agli screen reader (`aria-live="polite"`).

| Situazione | Testo |
|---|---|
| Notte, carta coperta (uguale per tutti i vivi) | Gira la tua carta per vedere cosa fare. |
| Nessuna azione | Stanotte non hai azioni. Premi Conferma. |
| Veggente, cavaliere, ... | Tocca il giocatore da indagare / proteggere / ..., poi premi Conferma. |
| Sceriffo | Tocca il giocatore a cui sparare, oppure premi Conferma per non sparare. |
| Branco, lupo che attacca | Scegliete insieme quale lupo attacca: toccane uno. |
| Lupo scelto, effetto (solo se non ha l'attacco normale) | Attacchi tu. Scegli: attacco normale o potere speciale. |
| Lupo scelto, vittima | Attacchi tu. Tocca la vittima, poi premi Conferma. |
| Lupo scelto, pronto | Hai scelto Nick. Premi Conferma. |
| Altri lupi | Decide Bubis. Puoi suggerire la vittima: toccala. |
| Altri lupi, dopo la conferma | Bubis ha confermato. Aspetta gli altri giocatori. |
| Tutto il branco, vittima | Scegliete insieme la vittima: toccala. |
| Manca l'accordo (lupo, o vittima di tutto il branco) | Non siete ancora d'accordo. In attesa di: Japo. |
| Tutto il branco, d'accordo | Siete d'accordo su Nick. Premi Conferma. |
| Tutto il branco, già confermato | Hai confermato. In attesa di: aiorT. |
| Notte, già confermato (altri) | Hai confermato. Aspetta gli altri giocatori. |
| Notte, morto | Aspetta la fine della notte. |
| Voto | Tocca il giocatore per cui voti, poi premi Conferma. |
| Voto già confermato | Hai votato. Aspetta gli altri giocatori. |
| Non puoi votare in questo ballottaggio | Non puoi votare in questo ballottaggio. Aspetta il risultato. |

Un morto vede anche l'etichetta "Sei morto" nella barra, accanto alla frase. Di giorno legge le stesse righe dei vivi,
perché in VOTE votano anche i morti.

"In attesa di" nomina solo membri del branco e solo ai membri del branco. Con un solo lupo vivo i testi del branco
passano al singolare ("Tocca la vittima, poi premi Conferma.").

Nelle partite con il master restano i suoi suggerimenti attuali, nello stesso posto.

## 6. Carta coperta

A carta coperta, di notte, lo schermo dei giocatori vivi è identico per tutti:

- niente lampeggio, bersagli e frecce (già fatto), niente scelta dell'attacco, stessa frase;
- Conferma disattivato, quindi tutti devono girare la carta, anche chi non ha azioni. Dopo la conferma dice
  "Confermato" per tutti, anche per il branco che può ancora cambiare idea;
- il pannello "Azioni" non mostra né azioni né il loro numero;
- nella storyline sono nascosti ruoli, frecce e righe delle notti. I voti restano visibili: sono pubblici.

## 7. Strade considerate

| Scelta | Scartata | Perché |
|---|---|---|
| Il mazzo decide se serve il designato | Ruoli vivi o distribuiti | Rivelerebbe morti e ruoli ai lupi |
| Una riga con un `actor` tecnico | Una riga per lupo; `actor` nullo | Sembrerebbero più attacchi; molto codice dà l'attore per presente |
| Ingresso nel branco calcolato | Colonna su `game_player` | Da correggere a ogni riavvolgimento |
| Accordo sui passi nella bozza WebSocket | Una conferma salvata per ogni passo | Più richieste e stati da salvare; la POST finale garantisce già l'accordo |

## 8. Test

- **Motore:** `packAt` con dorky (indica un lupo, lupi tutti morti), cucciolo e lupi morti di notte e di giorno.
- **Servizio:** due lupi con `actor` diversi e la stessa vittima risolvono la notte se l'attacco è collettivo, non la
  risolvono se serve il designato; il mazzo conta anche se il kamikaze è morto o non distribuito; `actors` nel log.
- **WebSocket:** bozza parziale accettata e ricevuta solo dal branco.
- **Frontend:** passo attuale, accordo, chi manca e frase mostrata, come funzioni pure.
- **Nel browser:** due lupi nei due casi, Esplora, Furia, carta coperta.
