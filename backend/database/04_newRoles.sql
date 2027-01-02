-- Run ONCE by hand, on the existing databases only (not needed on an empty DB), after starting the
-- backend with the new enums: Hibernate (ddl-auto=update) does not update CHECK constraints.
-- Command (from backend/): docker exec -i backend-db-1 psql -U lupus -d lupus -v ON_ERROR_STOP=1 < database/04_newRoles.sql
BEGIN;

ALTER TABLE game DROP CONSTRAINT IF EXISTS game_winner_check;
ALTER TABLE game ADD CONSTRAINT game_winner_check CHECK (winner IS NULL OR winner IN (
  'FARMERS', 'WOLVES', 'HAMSTER', 'JESTER', 'VULTURE', 'HANGMAN', 'PIPER', 'GAMBLER', 'DRAW'));

ALTER TABLE game_action DROP CONSTRAINT IF EXISTS game_action_type_check;
ALTER TABLE game_action ADD CONSTRAINT game_action_type_check CHECK (type IN (
  'VOTE', 'MAUL', 'INVESTIGATE', 'PROTECT', 'SHOT', 'RAGE', 'POINT', 'EXPLORE', 'BLOCK', 'PLAGUE',
  'LOOK', 'REVENGE', 'LAST_CHANCE', 'BLOWUP', 'WATCH', 'TRACK', 'VISIT', 'SWAP', 'INVITE', 'DISGUISE',
  'SCAVENGE', 'CHARM', 'BET', 'SLEEP'));

ALTER TABLE pending_action DROP CONSTRAINT IF EXISTS pending_action_type_check;
ALTER TABLE pending_action ADD CONSTRAINT pending_action_type_check CHECK (type IN (
  'VOTE', 'MAUL', 'INVESTIGATE', 'PROTECT', 'SHOT', 'RAGE', 'POINT', 'EXPLORE', 'BLOCK', 'PLAGUE',
  'LOOK', 'REVENGE', 'LAST_CHANCE', 'BLOWUP', 'WATCH', 'TRACK', 'VISIT', 'SWAP', 'INVITE', 'DISGUISE',
  'SCAVENGE', 'CHARM', 'BET', 'SLEEP'));

ALTER TABLE game_player DROP CONSTRAINT IF EXISTS game_player_role_check;
ALTER TABLE game_player ADD CONSTRAINT game_player_role_check CHECK (role IN (
  'CARPENTER', 'FARMER', 'HOBBIT', 'KAMIKAZE', 'KNIGHT', 'MASON', 'MEDIUM', 'SAM', 'SEER', 'SHERIFF',
  'WATCHMAN', 'TRACKER', 'HARLOT', 'BERSERKER', 'DORKY', 'EXPLORER', 'GIUDA', 'PUPPY', 'WOLF',
  'WOLF_BOMBER', 'HAMSTER', 'JESTER', 'VULTURE', 'HANGMAN', 'PIPER', 'GAMBLER', 'ILLUSIONIST',
  'PLAGUE_SPREADER', 'FERRYMAN', 'INNKEEPER', 'FORGER'));

ALTER TABLE game_role DROP CONSTRAINT IF EXISTS game_role_role_check;
ALTER TABLE game_role ADD CONSTRAINT game_role_role_check CHECK (role IN (
  'CARPENTER', 'FARMER', 'HOBBIT', 'KAMIKAZE', 'KNIGHT', 'MASON', 'MEDIUM', 'SAM', 'SEER', 'SHERIFF',
  'WATCHMAN', 'TRACKER', 'HARLOT', 'BERSERKER', 'DORKY', 'EXPLORER', 'GIUDA', 'PUPPY', 'WOLF',
  'WOLF_BOMBER', 'HAMSTER', 'JESTER', 'VULTURE', 'HANGMAN', 'PIPER', 'GAMBLER', 'ILLUSIONIST',
  'PLAGUE_SPREADER', 'FERRYMAN', 'INNKEEPER', 'FORGER'));

COMMIT;
