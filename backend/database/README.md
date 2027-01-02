# `backend/database/` — partite storiche per il nuovo backend

`03_ourGames.sql` contiene le partite storiche del vecchio database (stesso file, ora riscritto)
convertite nel nuovo schema: 12 giocatori, 53 amicizie, 5 partite, 40 posti (`game_player`),
119 azioni (`game_action`), 36 righe di mazzo (`game_role`). Le password sono ri-hashate con bcrypt
tramite `pgcrypto`; `uuidv7()` richiede PostgreSQL 18 (il container di `backend/compose.yaml` lo è).

- Le date di inizio sono convertite da `timestamp` locale a `timestamptz` con fuso `Europe/Rome`.
- Le sottofasi del vecchio schema (numeri) diventano stringhe: per le partite 0 = `VOTE`, 1 = `BALLOT_1`,
  2 = `BALLOT_2`, il resto = `EXTRA`; per le azioni di voto lo stesso mapping (senza `EXTRA`).

## Come si lancia

Una volta sola, su un database vuoto, dopo il primo avvio del backend (che crea le tabelle):

```
docker exec -i backend-db-1 psql -U lupus -d lupus -v ON_ERROR_STOP=1 < database/03_ourGames.sql
```

Lo script non è idempotente: va lanciato una volta sola. Va in una transazione (`BEGIN`/`COMMIT`),
quindi un errore non lascia dati a metà.

## Schema

Lo schema non viene da SQL ma da Hibernate (`spring.jpa.hibernate.ddl-auto=update`): all'avvio crea le
tabelle mancanti e aggiunge tabelle e colonne, ma non rinomina né elimina nulla. Modifiche distruttive
(rename, drop, vincoli da cambiare) si fanno a mano con `ALTER` prima del deploy.

I test usano il database `lupus_test` con `ddl-auto=create-drop` (configurato in `pom.xml`, surefire):
lo schema viene ricreato a ogni esecuzione e non caricano queste partite.

Lanciare il comando dalla cartella `backend/`.

## `04_newRoles.sql`: nuovi ruoli su database già esistenti

Aggiunge i valori nuovi degli enum (11 ruoli, `WinFaction` `VULTURE`/`HANGMAN`/`PIPER`/`GAMBLER`,
9 tipi di azione) ai vincoli `CHECK` esistenti: `game.winner`, `game_action.type`, `pending_action.type`,
`game_player.role`, `game_role.role`. Hibernate (`ddl-auto=update`) aggiunge colonne e tabelle, ma non
riscrive i `CHECK` già creati: senza questo script, inserire un ruolo nuovo fallisce con una violazione di
vincolo. Va lanciato **una volta sola** sui database esistenti, dopo il primo avvio con gli enum nuovi.
Su un database vuoto non serve (lo schema nasce già giusto).

Tutto in una transazione (`BEGIN`/`COMMIT`): per ogni vincolo `DROP CONSTRAINT IF EXISTS` e poi `ADD CONSTRAINT`
con lo stesso nome e tutti i valori. `game.winner` resta nullable (`winner IS NULL OR winner IN (...)`).

Dalla cartella `backend/`:

```
docker exec -i backend-db-1 psql -U lupus -d lupus -v ON_ERROR_STOP=1 < database/04_newRoles.sql
```
