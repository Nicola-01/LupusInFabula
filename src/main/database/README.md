# `src/main/database/` — partite storiche per il nuovo backend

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
docker exec -i backend-db-1 psql -U lupus -d lupus -v ON_ERROR_STOP=1 < src/main/database/03_ourGames.sql
```

Lo script non è idempotente: va lanciato una volta sola. Va in una transazione (`BEGIN`/`COMMIT`),
quindi un errore non lascia dati a metà.

## Schema

Lo schema non viene da SQL ma da Hibernate (`spring.jpa.hibernate.ddl-auto=update`): all'avvio crea le
tabelle mancanti e aggiunge tabelle e colonne, ma non rinomina né elimina nulla. Modifiche distruttive
(rename, drop, vincoli da cambiare) si fanno a mano con `ALTER` prima del deploy.

I test usano il database `lupus_test` con `ddl-auto=create-drop` (configurato in `pom.xml`, surefire):
lo schema viene ricreato a ogni esecuzione e non caricano queste partite.

Gli altri file di questa cartella (`01_`, `02_`, `extra/`, `migrations/`) sono del vecchio backend in `src/`.
Attenzione: il `docker-compose.yml` della radice monta tutta la cartella in `/docker-entrypoint-initdb.d/`,
quindi su un volume nuovo del vecchio stack `03_ourGames.sql` fallisce (le tabelle nuove non esistono).
