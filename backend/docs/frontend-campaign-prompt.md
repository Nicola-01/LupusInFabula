Lavoriamo su Lupus in Fabula, un'app web che aiuta a giocare a Lupus in Fabula (Werewolf). Il backend è stato
riscritto da zero in `backend/` (Spring Boot, branch `feat/remake`) ed è completo. Lo scopo di questa chat è
**un frontend nuovo, da zero**, in una cartella nuova `frontend/` alla radice del repository.

Per ora servono **pagine base base**: brutte va benissimo, l'importante è poter provare tutto il backend
dal browser. L'aspetto lo cambierò io pian piano, dopo.

## Come lavoriamo

- Mi spieghi le scelte in italiano.
- **Tutto il codice lo scrivono subagent con `model: haiku`.** Tu progetti, scrivi una specifica precisa
  (file, contenuto, comandi di verifica), poi rivedi il risultato e lo provi.
- Più subagent in parallelo solo se lavorano su file diversi.
- Fammi le domande come elenco numerato nel messaggio, non con i popup: vado spesso AFK.
- **Non guardare e non riusare il vecchio frontend** (`frontend/`) né il vecchio backend (`src/`): sono di
  un'altra API. La fonte è solo la documentazione qui sotto.
- **Non modificare mai `backend/`.** Se l'API sembra sbagliata, manca qualcosa o la documentazione non
  torna, scrivilo in `backend/docs/frontend-issues.md` (cosa hai chiamato, cosa ti aspettavi, cosa è
  arrivato) e dimmelo: la correzione la fa un'altra chat.
- Le regole di gioco le applica il backend. Il frontend **non ricalcola regole** (bersagli validi, chi vede
  cosa): mostra quello che riceve. Se ti trovi a scrivere logica di gioco, fermati e chiedi.
- Non fare commit né push finché non te lo chiedo.

## Da leggere prima di tutto

1. `backend/docs/frontend-guide.md`: come funziona l'API (login e CSRF, errori, flusso di una partita,
   MASTER_FREE, WebSocket, chi vede cosa, replay).
2. `backend/docs/openapi.yaml`: il contratto preciso (URL, corpi, risposte). Con il backend avviato c'è
   anche http://localhost:9090/swagger-ui.html.
3. `backend/docs/rules.md`, sezione 12: le regole del gioco, solo se ti serve capire cosa significa
   un'azione.

## Stack (proposta, discutila con me)

- React + Vite + TypeScript, `react-router`. Niente libreria di componenti per ora: HTML semplice.
- Tipi generati dall'OpenAPI con `openapi-typescript` (via npx, script gen:api), così le risposte sono tipizzate e
  quando l'API cambia basta rigenerare.
- Un solo modulo `api` con `fetch`, l'header `X-XSRF-TOKEN` letto dal cookie e gli errori ProblemDetail.
- Dev server Vite con il proxy verso `localhost:9090` descritto nella guida (sezione 2), WebSocket compreso.

## Avviare il backend

Da `backend/`: `docker compose up -d` (postgres), poi `./mvnw spring-boot:run` (porta 9090). Il DB parte
vuoto: si crea qualche account con la registrazione (servono almeno 5 giocatori per una partita).

## Pagine base

1. **Login / registrazione / logout**, e in alto chi è loggato.
2. **Home**: partite in corso (`/game/live`), le mie partite (`/game/list`), link a "nuova partita".
3. **Profilo**: i miei dati (modifica, cancellazione account), amici (aggiungi/togli), ricerca utenti; profilo
   di un altro con storico e statistiche; mazzi salvati.
4. **Regole**: l'elenco dei ruoli.
5. **Nuova partita**: giocatori in ordine di posto, numero di carte per ruolo, impostazioni, timer; carica o
   salva un mazzo.
6. **Partita** (`/village/{publicId}`), una pagina sola che si adatta a chi guarda:
   - stato (round, fase, sottofase, timer con conto alla rovescia, vincitore), giocatori (ruolo se visibile,
     morti), log, mazzo;
   - se puoi giocare (master, o giocatore in MASTER_FREE): un form **generato da `GET /game/actions`**
     (per ogni voce scegli actor e bersaglio; per `VOTE` un bersaglio per votante), invio con
     `POST /game/actions`, risposta mostrata;
   - le mie risposte private (`/game/insights`);
   - comandi del master (`POST /game/status`): fine partita, indietro di sottofase/fase, salta giorno,
     timer +minuti / scaduto; in MASTER_FREE `TIMEOUT` quando il timer è scaduto;
   - WebSocket: a ogni `update` ricarica tutto; mostra i voti in diretta; il master manda la bozza dei voti
     mentre compila il form.
7. **Replay** a fine partita: il log passo per passo (round e sottofase), con le morti nel punto giusto.

Ordine suggerito: 1 → 2 → 5 → 6 (prima con il master, poi MASTER_FREE) → 7 → 3 → 4.

## Prima mossa

Leggi la documentazione, poi proponimi:
- la struttura del progetto (cartelle, moduli) e lo stack;
- come dividi il lavoro tra i subagent;
- i dubbi sull'API, come domande numerate.

Non lanciare nessun subagent finché non ti do l'ok.
