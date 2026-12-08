# Lupus in Fabula: nuovo frontend

Frontend React 19 + TypeScript + Vite + Tailwind v4 + shadcn/ui, scritto da zero. Parla con il backend in `../backend` (porta 9090).

## Comandi

- `npm install`: installa le dipendenze.
- `npm run dev`: dev server su http://localhost:5173 (Vite inoltra le API al backend su :9090).
- `npm run build`: type-check (`tsc`) e build di produzione.
- `npm test`: test unitari (Vitest).
- `npm run lint`: oxlint.
- `npm run gen:api`: rigenera `src/api/schema.d.ts` dall'OpenAPI del backend (`../backend/docs/openapi.yaml`). Da lanciare dopo ogni modifica dell'API.
- `scripts/seed.sh`: crea 6 utenti di prova (anna, bob, carl, dan, eve, fred; password `Lupus123!`). Richiede il backend acceso.

## Struttura

- `src/api/`: client HTTP (`client.ts`, con XSRF e `ApiError`), tipi (`types.ts`) e schema generato (`schema.d.ts`, non modificare a mano).
- `src/i18n/`: traduzioni. `en.ts` e `it.ts` compongono i dizionari dai file in `areas/` (uno per area: `auth`, `home`, `rules`, `habitant`, `newGame`, `game`, `shell`, più `common` per il vocabolario condiviso di ruoli, fasi, fazioni, azioni e impostazioni). `plural()` per i numeri.
- `src/lib/`: utilità condivise. `labels.ts` (`useLabels()`: nomi dei ruoli, fasi, esiti, azioni), `useRoles.ts`, `theme.ts`, `utils.ts`.
- `src/components/ui/`: componenti shadcn/ui (generati, si aggiungono con `npx shadcn@latest add <nome>`).
- `src/components/lupus/`: kit grafico "variante F" (pannelli, sigilli, carte, icone dei ruoli, token utente).
- `src/components/`: componenti dell'app, come `Layout.tsx` (header e nav).
- `src/pages/`: una pagina per route (`Home`, `Login`, `NewGame`, `Rules`, ...). Le sottocartelle raggruppano le pagine complesse: `village/` (partita in corso, con tavolo e azioni in `play/`), `replay/`, `habitant/`, `newGame/`, `rules/`.
- `src/session.tsx`: `SessionProvider` e `useSession()`, stato della sessione (`undefined` caricamento, `null` non loggato).

## Regole

- Le regole del gioco le applica il backend. Il frontend mostra solo quello che riceve.
- Ogni stringa passa da `t()` con una chiave nel file della sua area, con la traduzione in `en` e in `it`.
- L'inglese è la lingua di riserva e il default quando la lingua del sistema non è l'italiano.
