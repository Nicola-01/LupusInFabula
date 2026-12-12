# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.


## Project

Web app (University of Padova, Web Applications course) that helps the game master run a game of "Lupus in Fabula" (Werewolf). Backend in `backend/` (Spring Boot 4.2), frontend in `frontend/` (React + Vite). The old Servlet/JDBC backend (`src/`) and the old React frontend (`frontend/`) were removed; they are in the git history (branch `feat/remake` before the removal). Game rules: `backend/docs/rules.md` and section 1.1 of `hw1/WebApplication_HW1_LIFGroup.pdf`.

## Backend (`backend/`)

The backend is being rewritten from scratch in `backend/` (Spring Boot 4.2, Java 21, Maven wrapper `./mvnw`, package `dev.busato.lupus`), step by step, as a learning project. The structure and annotation style follow `/home/nicola/Desktop/FinanceWebApp/backend`: packages by layer (`controller/`, `service/`, `repository/`, `model/`, `dto/`, `mappers/`), JPA + Lombok, schema managed by Hibernate (`ddl-auto=update`: adds tables/columns only, renames/drops by hand with ALTER); historical games in `backend/database/03_ourGames.sql` (rewritten for the new schema), run by hand once on an empty DB after the first start; tests use the `lupus_test` database (`create-drop`), DTOs as `record`, `@RequiredArgsConstructor` injection, Mockito unit tests. Own postgres in `backend/compose.yaml` (port 5434, db/user/password `lupus`; reset the dev database with `docker exec backend-db-1 psql -U lupus -d postgres -c "DROP DATABASE lupus WITH (FORCE)"` then `CREATE DATABASE lupus`: Hibernate rebuilds the schema at the next start, then run `backend/database/03_ourGames.sql` by hand from `backend/`), roles are a Java enum (`model/Role`), no seed data. URLs stay the same as the old app, but the JSON may change (camelCase names, enums as strings instead of int codes, e.g. `RoleType`, `WinFaction`): the frontend will be adapted.

- The user is learning Spring: explain every choice (why, alternatives), in Italian.
- **Every code implementation/modification goes through a subagent with `model: haiku`**: the main agent designs the change, gives the subagent a precise spec (files, contents, verification commands), reviews the result, then explains it to the user.
- **Every package has a `README.md`** (and `dev/busato/lupus/README.md` explains beans in general). Keep them up to date: when you add/change a class, annotation or pattern, update the README of that package. When the user asks a question about something in a package (an annotation, a concept, a choice), answer it **and** add the explanation to that package's README (or the root one if it is general). New packages get their own README.
- **Two chats: implementation and tests.** This chat implements; a separate Claude Code chat (opened in `backend/`, its brief is `backend/docs/test-campaign-prompt.md`) writes the tests, through Haiku subagents, and never touches `src/main` (bugs are only reported in `backend/docs/test-bugs.md`, `@Disabled("BUG: ...")`). After every implementation:
  1. add a section to `backend/docs/expected-behavior.md` with the expected behaviour (rules, endpoints, inputs → expected outputs/status codes, edge cases), marked `da testare`;
  2. wake the test chat (ListAgents → SendMessage to the peer session in `backend/`) and ask it to write the tests for that section with Haiku subagents, then mark it `testato`;
  3. bugs it reports are fixed here, then the section is sent again.
- **Frontend chat.** A third chat builds a new frontend from scratch in `frontend/` (brief: `backend/docs/frontend-campaign-prompt.md`), from `backend/docs/frontend-guide.md` and `backend/docs/openapi.yaml` only; it never touches `backend/` and reports API problems in `backend/docs/frontend-issues.md`. When the API changes, update the guide and regenerate `openapi.yaml` (app running: `curl -s localhost:9090/v3/api-docs.yaml -o backend/docs/openapi.yaml`).

## Deploy

Root `Dockerfile` (frontend build → `backend` jar `static/`), `docker-compose.prod.yml` (project `lupus`, app + postgres, volume `lupus_db`), `.github/workflows/deploy.yml` (`release/vX.Y.Z` → GHCR image + tag + merge into `master` → deploy on the self-hosted `prod` runner). Details and one-time setup in README "Deploy". The SPA routes are forwarded to `index.html` by `controller/PageController`: add new frontend routes there too.
