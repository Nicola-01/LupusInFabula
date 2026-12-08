-- Partite storiche del vecchio database convertite nel nuovo schema (backend/). Da lanciare a mano UNA volta, dopo il primo avvio del backend (che crea le tabelle) su un DB vuoto, dalla radice del repo: docker exec -i backend-db-1 psql -U lupus -d lupus -v ON_ERROR_STOP=1 < src/main/database/03_ourGames.sql
-- Le tabelle old_* sono temporanee: contengono i dati del vecchio file, gli id si risolvono per username e public_id.
BEGIN;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TEMP TABLE old_player (username varchar(20), email varchar(100), password varchar(100), registration_date date);
INSERT INTO old_player (username, email, password, registration_date) VALUES
  ('aiorT', 'airot@game.ccc', 'Lupus123!', '2024-05-30'),
  ('Pippo_baudo', 'pippo@game.com', 'Lupus123!', '2024-05-30'),
  ('Matteo', 'matt@game.com', 'Lupus123!', '2024-05-30'),
  ('Hare_Segz', 'here@game.sex', 'Lupus123!', '2024-05-30'),
  ('Rickm', 'rickm@game.com', 'Lupus123!', '2024-05-30'),
  ('Bubis', 'marg@game.com', 'Lupus123!', '2024-05-30'),
  ('Japo', 'sono.proprio.un@clown.popipopi', '1m4C!0wN', '2024-05-30'),
  ('Polterino', 'polterino@game.com', 'Lupus123!', '2024-05-30'),
  ('Sofi', 'sofi@game.com', 'Lupus123!', '2024-05-30'),
  ('Nick', 'nick@game.com', 'Lupus123!', '2024-07-06'),
  ('Kevin', 'Kevin@game.com', 'Lupus123!', '2024-07-06'),
  ('Patagata', 'Patagata@game.com', 'Lupus123!', '2024-07-06');

CREATE TEMP TABLE old_friend (player varchar(20), friend varchar(20), since date);
INSERT INTO old_friend (player, friend, since) VALUES
  ('Hare_Segz', 'Bubis', '2024-05-30'),
  ('Hare_Segz', 'Rickm', '2024-05-30'),
  ('Japo', 'Matteo', '2024-05-30'),
  ('Hare_Segz', 'Japo', '2024-05-30'),
  ('Hare_Segz', 'Matteo', '2024-05-30'),
  ('Rickm', 'Hare_Segz', '2024-05-30'),
  ('Rickm', 'Matteo', '2024-05-30'),
  ('Bubis', 'Hare_Segz', '2024-05-30'),
  ('Japo', 'aiorT', '2024-05-30'),
  ('Rickm', 'aiorT', '2024-05-30'),
  ('Hare_Segz', 'Polterino', '2024-05-30'),
  ('Japo', 'Pippo_baudo', '2024-05-30'),
  ('Bubis', 'Polterino', '2024-05-30'),
  ('Rickm', 'Polterino', '2024-05-30'),
  ('Polterino', 'Hare_Segz', '2024-05-30'),
  ('Japo', 'Polterino', '2024-05-30'),
  ('Rickm', 'Pippo_baudo', '2024-05-30'),
  ('Bubis', 'Japo', '2024-05-30'),
  ('Hare_Segz', 'Pippo_baudo', '2024-05-30'),
  ('Bubis', 'Pippo_baudo', '2024-05-30'),
  ('Hare_Segz', 'aiorT', '2024-05-30'),
  ('Polterino', 'aiorT', '2024-05-30'),
  ('Polterino', 'Matteo', '2024-05-30'),
  ('Japo', 'Hare_Segz', '2024-05-30'),
  ('Japo', 'Rickm', '2024-05-30'),
  ('Japo', 'Bubis', '2024-05-30'),
  ('Rickm', 'Japo', '2024-05-30'),
  ('Rickm', 'Bubis', '2024-05-30'),
  ('Bubis', 'Matteo', '2024-05-30'),
  ('aiorT', 'Matteo', '2024-05-30'),
  ('aiorT', 'Pippo_baudo', '2024-05-30'),
  ('aiorT', 'Polterino', '2024-05-30'),
  ('Matteo', 'Japo', '2024-05-30'),
  ('aiorT', 'Hare_Segz', '2024-05-30'),
  ('aiorT', 'Rickm', '2024-05-30'),
  ('aiorT', 'Bubis', '2024-05-30'),
  ('aiorT', 'Japo', '2024-05-30'),
  ('aiorT', 'Nick', '2024-05-30'),
  ('aiorT', 'Kevin', '2024-05-30'),
  ('aiorT', 'Patagata', '2024-05-30'),
  ('Bubis', 'aiorT', '2024-05-30'),
  ('Matteo', 'aiorT', '2024-05-30'),
  ('Matteo', 'Pippo_baudo', '2024-05-30'),
  ('Matteo', 'Polterino', '2024-05-30'),
  ('Matteo', 'Hare_Segz', '2024-05-30'),
  ('Matteo', 'Rickm', '2024-05-30'),
  ('Bubis', 'Rickm', '2024-05-30'),
  ('Matteo', 'Bubis', '2024-05-30'),
  ('Polterino', 'Bubis', '2024-05-30'),
  ('Polterino', 'Sofi', '2024-05-30'),
  ('Polterino', 'Rickm', '2024-05-30'),
  ('Polterino', 'Pippo_baudo', '2024-05-30'),
  ('Polterino', 'Japo', '2024-05-30');

CREATE TEMP TABLE old_game (public_id varchar(64), start_at timestamp, game_duration interval, who_wins int, rounds int, phase int, subphase int);
INSERT INTO old_game (public_id, start_at, game_duration, who_wins, rounds, phase, subphase) VALUES
  ('farmer-kamikaze-medium', '2024-05-30 22:33:35', '00:25:17', 2, 2, 1, 0),
  ('carpenter-seer-hobbit', '2024-05-30 23:16:53', '00:16:10', 1, 1, 1, 0),
  ('plaguespreader-berserker-puppy', '2024-05-30 23:39:28', '00:29:24', 0, 2, 1, 0),
  ('plaguespreader-hobbit-kamikaze', '2024-05-31 00:19:24', '00:14:08', 3, 1, 1, 0),
  ('hobbit-seer-carpenter', '2024-07-06 02:13:51', '00:34:33', 1, 3, 1, 0);

CREATE TEMP TABLE old_plays (username varchar(20), public_id varchar(64), role varchar(20), seat int, round_of_death int, phase_of_death int, duration interval);
INSERT INTO old_plays (username, public_id, role, seat, round_of_death, phase_of_death, duration) VALUES
  ('Japo', 'farmer-kamikaze-medium', 'master', 0, null, null, null),
  ('Rickm', 'farmer-kamikaze-medium', 'plague spreader', 5, null, null, null),
  ('Polterino', 'farmer-kamikaze-medium', 'knight', 6, null, null, null),
  ('Bubis', 'farmer-kamikaze-medium', 'hamster', 7, null, null, null),
  ('Hare_Segz', 'farmer-kamikaze-medium', 'farmer', 8, null, null, null),
  ('Pippo_baudo', 'farmer-kamikaze-medium', 'seer', 3, 1, 0, '00:05:09'),
  ('Sofi', 'farmer-kamikaze-medium', 'wolf', 1, 1, 1, '00:22:43'),
  ('aiorT', 'farmer-kamikaze-medium', 'explorer', 4, 2, 0, '00:25:17'),
  ('Matteo', 'farmer-kamikaze-medium', 'sheriff', 2, 2, 0, '00:25:17'),
  ('Rickm', 'carpenter-seer-hobbit', 'master', 0, null, null, null),
  ('Matteo', 'carpenter-seer-hobbit', 'wolf', 1, null, null, null),
  ('Pippo_baudo', 'carpenter-seer-hobbit', 'wolf', 2, null, null, null),
  ('Japo', 'carpenter-seer-hobbit', 'sam', 3, null, null, null),
  ('aiorT', 'carpenter-seer-hobbit', 'illusionist', 4, null, null, null),
  ('Bubis', 'carpenter-seer-hobbit', 'jester', 6, null, null, null),
  ('Sofi', 'carpenter-seer-hobbit', 'carpenter', 8, null, null, null),
  ('Polterino', 'carpenter-seer-hobbit', 'knight', 5, 1, 0, '00:02:55'),
  ('Hare_Segz', 'carpenter-seer-hobbit', 'seer', 7, 1, 1, '00:16:10'),
  ('Rickm', 'plaguespreader-berserker-puppy', 'master', 0, null, null, null),
  ('Pippo_baudo', 'plaguespreader-berserker-puppy', 'carpenter', 2, null, null, null),
  ('Japo', 'plaguespreader-berserker-puppy', 'knight', 3, null, null, null),
  ('Bubis', 'plaguespreader-berserker-puppy', 'sheriff', 6, null, null, null),
  ('aiorT', 'plaguespreader-berserker-puppy', 'hobbit', 4, 1, 1, '00:15:44'),
  ('Hare_Segz', 'plaguespreader-berserker-puppy', 'wolf', 7, 2, 0, '00:17:33'),
  ('Matteo', 'plaguespreader-berserker-puppy', 'sam', 1, 2, 0, '00:17:33'),
  ('Polterino', 'plaguespreader-berserker-puppy', 'plague spreader', 5, 2, 1, '00:29:24'),
  ('Sofi', 'plaguespreader-berserker-puppy', 'wolf', 8, 2, 1, '00:29:24'),
  ('Polterino', 'plaguespreader-hobbit-kamikaze', 'master', 0, null, null, null),
  ('Pippo_baudo', 'plaguespreader-hobbit-kamikaze', 'sheriff', 2, null, null, null),
  ('aiorT', 'plaguespreader-hobbit-kamikaze', 'wolf', 4, null, null, null),
  ('Rickm', 'plaguespreader-hobbit-kamikaze', 'hobbit', 5, null, null, null),
  ('Bubis', 'plaguespreader-hobbit-kamikaze', 'farmer', 6, null, null, null),
  ('Hare_Segz', 'plaguespreader-hobbit-kamikaze', 'sam', 7, null, null, null),
  ('Sofi', 'plaguespreader-hobbit-kamikaze', 'farmer', 8, null, null, null),
  ('Matteo', 'plaguespreader-hobbit-kamikaze', 'dorky', 1, 1, 0, '00:02:47'),
  ('Japo', 'plaguespreader-hobbit-kamikaze', 'jester', 3, 1, 1, '00:14:08'),
  ('Polterino', 'hobbit-seer-carpenter', 'master', 0, null, null, null),
  ('Kevin', 'hobbit-seer-carpenter', 'seer', 1, null, null, null),
  ('Hare_Segz', 'hobbit-seer-carpenter', 'wolf', 4, null, null, null),
  ('Bubis', 'hobbit-seer-carpenter', 'dorky', 5, null, null, null),
  ('Japo', 'hobbit-seer-carpenter', 'farmer', 7, null, null, null),
  ('Patagata', 'hobbit-seer-carpenter', 'knight', 3, 1, 1, '00:14:15'),
  ('Pippo_baudo', 'hobbit-seer-carpenter', 'farmer', 8, 2, 0, '00:17:19'),
  ('aiorT', 'hobbit-seer-carpenter', 'plague spreader', 2, 2, 1, '00:31:39'),
  ('Nick', 'hobbit-seer-carpenter', 'jester', 6, 3, 0, '00:34:33');

CREATE TEMP TABLE old_action (public_id varchar(64), username varchar(20), round int, phase int, subphase int, type varchar(20), target varchar(20));
INSERT INTO old_action (public_id, username, round, phase, subphase, type, target) VALUES
  ('farmer-kamikaze-medium', 'Sofi', 1, 0, 0, 'maul', 'Pippo_baudo'),
  ('farmer-kamikaze-medium', 'Rickm', 1, 0, 0, 'plague', 'Pippo_baudo'),
  ('farmer-kamikaze-medium', 'Polterino', 1, 0, 0, 'protect', 'Polterino'),
  ('farmer-kamikaze-medium', 'Pippo_baudo', 1, 0, 0, 'investigate', 'Matteo'),
  ('farmer-kamikaze-medium', 'Bubis', 1, 1, 0, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Hare_Segz', 1, 1, 0, 'vote', 'Bubis'),
  ('farmer-kamikaze-medium', 'Matteo', 1, 1, 0, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Pippo_baudo', 1, 1, 0, 'vote', 'Matteo'),
  ('farmer-kamikaze-medium', 'Polterino', 1, 1, 0, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Rickm', 1, 1, 0, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Sofi', 1, 1, 0, 'vote', 'Matteo'),
  ('farmer-kamikaze-medium', 'aiorT', 1, 1, 0, 'vote', 'Matteo'),
  ('farmer-kamikaze-medium', 'Bubis', 1, 1, 1, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Hare_Segz', 1, 1, 1, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Polterino', 1, 1, 1, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Rickm', 1, 1, 1, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'aiorT', 1, 1, 1, 'vote', 'Sofi'),
  ('farmer-kamikaze-medium', 'Matteo', 2, 0, 0, 'shot', 'aiorT'),
  ('farmer-kamikaze-medium', 'Polterino', 2, 0, 0, 'protect', 'Bubis'),
  ('farmer-kamikaze-medium', 'Rickm', 2, 0, 0, 'plague', 'Hare_Segz'),
  ('farmer-kamikaze-medium', 'aiorT', 2, 0, 0, 'explore', 'Matteo'),
  ('carpenter-seer-hobbit', 'aiorT', 1, 0, 0, 'block', 'Japo'),
  ('carpenter-seer-hobbit', 'Hare_Segz', 1, 0, 0, 'investigate', 'aiorT'),
  ('carpenter-seer-hobbit', 'Polterino', 1, 0, 0, 'protect', 'Sofi'),
  ('carpenter-seer-hobbit', 'Matteo', 1, 0, 0, 'maul', 'Polterino'),
  ('carpenter-seer-hobbit', 'Bubis', 1, 1, 0, 'vote', 'Japo'),
  ('carpenter-seer-hobbit', 'Hare_Segz', 1, 1, 0, 'vote', 'Sofi'),
  ('carpenter-seer-hobbit', 'Matteo', 1, 1, 0, 'vote', 'Hare_Segz'),
  ('carpenter-seer-hobbit', 'Pippo_baudo', 1, 1, 0, 'vote', 'Hare_Segz'),
  ('carpenter-seer-hobbit', 'Polterino', 1, 1, 0, 'vote', 'Japo'),
  ('carpenter-seer-hobbit', 'Japo', 1, 1, 0, 'vote', 'Pippo_baudo'),
  ('carpenter-seer-hobbit', 'Sofi', 1, 1, 0, 'vote', 'Matteo'),
  ('carpenter-seer-hobbit', 'aiorT', 1, 1, 0, 'vote', 'Pippo_baudo'),
  ('carpenter-seer-hobbit', 'Bubis', 1, 1, 1, 'vote', 'Hare_Segz'),
  ('carpenter-seer-hobbit', 'Matteo', 1, 1, 1, 'vote', 'Hare_Segz'),
  ('carpenter-seer-hobbit', 'Sofi', 1, 1, 1, 'vote', 'Hare_Segz'),
  ('carpenter-seer-hobbit', 'aiorT', 1, 1, 1, 'vote', 'Japo'),
  ('plaguespreader-berserker-puppy', 'Polterino', 1, 0, 0, 'plague', 'Hare_Segz'),
  ('plaguespreader-berserker-puppy', 'Japo', 1, 0, 0, 'protect', 'Matteo'),
  ('plaguespreader-berserker-puppy', 'Bubis', 1, 1, 0, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'Hare_Segz', 1, 1, 0, 'vote', 'Pippo_baudo'),
  ('plaguespreader-berserker-puppy', 'Matteo', 1, 1, 0, 'vote', 'Japo'),
  ('plaguespreader-berserker-puppy', 'Pippo_baudo', 1, 1, 0, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'Polterino', 1, 1, 0, 'vote', 'Japo'),
  ('plaguespreader-berserker-puppy', 'Japo', 1, 1, 0, 'vote', 'Matteo'),
  ('plaguespreader-berserker-puppy', 'Sofi', 1, 1, 0, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'aiorT', 1, 1, 0, 'vote', 'Hare_Segz'),
  ('plaguespreader-berserker-puppy', 'Bubis', 1, 1, 1, 'vote', 'Japo'),
  ('plaguespreader-berserker-puppy', 'Hare_Segz', 1, 1, 1, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'Matteo', 1, 1, 1, 'vote', 'Japo'),
  ('plaguespreader-berserker-puppy', 'Pippo_baudo', 1, 1, 1, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'Polterino', 1, 1, 1, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'Sofi', 1, 1, 1, 'vote', 'aiorT'),
  ('plaguespreader-berserker-puppy', 'Japo', 2, 0, 0, 'protect', 'Bubis'),
  ('plaguespreader-berserker-puppy', 'Polterino', 2, 0, 0, 'plague', 'Sofi'),
  ('plaguespreader-berserker-puppy', 'Bubis', 2, 0, 0, 'shot', 'Hare_Segz'),
  ('plaguespreader-berserker-puppy', 'Sofi', 2, 0, 0, 'maul', 'Matteo'),
  ('plaguespreader-berserker-puppy', 'Bubis', 2, 1, 0, 'vote', 'Sofi'),
  ('plaguespreader-berserker-puppy', 'Hare_Segz', 2, 1, 0, 'vote', 'Japo'),
  ('plaguespreader-berserker-puppy', 'Matteo', 2, 1, 0, 'vote', 'Polterino'),
  ('plaguespreader-berserker-puppy', 'Pippo_baudo', 2, 1, 0, 'vote', 'Polterino'),
  ('plaguespreader-berserker-puppy', 'Polterino', 2, 1, 0, 'vote', 'Sofi'),
  ('plaguespreader-berserker-puppy', 'Japo', 2, 1, 0, 'vote', 'Polterino'),
  ('plaguespreader-berserker-puppy', 'Sofi', 2, 1, 0, 'vote', 'Pippo_baudo'),
  ('plaguespreader-berserker-puppy', 'aiorT', 2, 1, 0, 'vote', 'Sofi'),
  ('plaguespreader-berserker-puppy', 'Bubis', 2, 1, 1, 'vote', 'Polterino'),
  ('plaguespreader-berserker-puppy', 'Pippo_baudo', 2, 1, 1, 'vote', 'Sofi'),
  ('plaguespreader-berserker-puppy', 'Japo', 2, 1, 1, 'vote', 'Polterino'),
  ('plaguespreader-berserker-puppy', 'Polterino', 2, 1, 2, 'plague', 'Sofi'),
  ('plaguespreader-hobbit-kamikaze', 'Matteo', 1, 0, 0, 'point', 'Bubis'),
  ('plaguespreader-hobbit-kamikaze', 'aiorT', 1, 0, 0, 'maul', 'Matteo'),
  ('plaguespreader-hobbit-kamikaze', 'Bubis', 1, 1, 0, 'vote', 'Japo'),
  ('plaguespreader-hobbit-kamikaze', 'Hare_Segz', 1, 1, 0, 'vote', 'Japo'),
  ('plaguespreader-hobbit-kamikaze', 'Matteo', 1, 1, 0, 'vote', 'Hare_Segz'),
  ('plaguespreader-hobbit-kamikaze', 'Pippo_baudo', 1, 1, 0, 'vote', 'aiorT'),
  ('plaguespreader-hobbit-kamikaze', 'Japo', 1, 1, 0, 'vote', 'Pippo_baudo'),
  ('plaguespreader-hobbit-kamikaze', 'Rickm', 1, 1, 0, 'vote', 'Bubis'),
  ('plaguespreader-hobbit-kamikaze', 'Sofi', 1, 1, 0, 'vote', 'Bubis'),
  ('plaguespreader-hobbit-kamikaze', 'aiorT', 1, 1, 0, 'vote', 'Pippo_baudo'),
  ('plaguespreader-hobbit-kamikaze', 'Hare_Segz', 1, 1, 1, 'vote', 'Bubis'),
  ('plaguespreader-hobbit-kamikaze', 'Rickm', 1, 1, 1, 'vote', 'Japo'),
  ('plaguespreader-hobbit-kamikaze', 'Sofi', 1, 1, 1, 'vote', 'Japo'),
  ('plaguespreader-hobbit-kamikaze', 'aiorT', 1, 1, 1, 'vote', 'Japo'),
  ('hobbit-seer-carpenter', 'aiorT', 1, 0, 0, 'plague', 'Kevin'),
  ('hobbit-seer-carpenter', 'Bubis', 1, 0, 0, 'point', 'Japo'),
  ('hobbit-seer-carpenter', 'Kevin', 1, 0, 0, 'investigate', 'Japo'),
  ('hobbit-seer-carpenter', 'Patagata', 1, 0, 0, 'protect', 'Patagata'),
  ('hobbit-seer-carpenter', 'Bubis', 1, 1, 0, 'vote', 'Hare_Segz'),
  ('hobbit-seer-carpenter', 'Hare_Segz', 1, 1, 0, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Japo', 1, 1, 0, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Kevin', 1, 1, 0, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Nick', 1, 1, 0, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Patagata', 1, 1, 0, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Pippo_baudo', 1, 1, 0, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'aiorT', 1, 1, 0, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Bubis', 1, 1, 1, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Hare_Segz', 1, 1, 1, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Japo', 1, 1, 1, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Kevin', 1, 1, 1, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Nick', 1, 1, 1, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Pippo_baudo', 1, 1, 1, 'vote', 'Patagata'),
  ('hobbit-seer-carpenter', 'Kevin', 2, 0, 0, 'investigate', 'Bubis'),
  ('hobbit-seer-carpenter', 'aiorT', 2, 0, 0, 'plague', 'Japo'),
  ('hobbit-seer-carpenter', 'Hare_Segz', 2, 0, 0, 'maul', 'Pippo_baudo'),
  ('hobbit-seer-carpenter', 'Bubis', 2, 0, 0, 'point', 'Pippo_baudo'),
  ('hobbit-seer-carpenter', 'Bubis', 2, 1, 0, 'vote', 'Hare_Segz'),
  ('hobbit-seer-carpenter', 'Hare_Segz', 2, 1, 0, 'vote', 'Nick'),
  ('hobbit-seer-carpenter', 'Japo', 2, 1, 0, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Kevin', 2, 1, 0, 'vote', 'Hare_Segz'),
  ('hobbit-seer-carpenter', 'Nick', 2, 1, 0, 'vote', 'Hare_Segz'),
  ('hobbit-seer-carpenter', 'Patagata', 2, 1, 0, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Pippo_baudo', 2, 1, 0, 'vote', 'Nick'),
  ('hobbit-seer-carpenter', 'aiorT', 2, 1, 0, 'vote', 'Japo'),
  ('hobbit-seer-carpenter', 'Bubis', 2, 1, 1, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Japo', 2, 1, 1, 'vote', 'aiorT'),
  ('hobbit-seer-carpenter', 'Kevin', 2, 1, 1, 'vote', 'Hare_Segz'),
  ('hobbit-seer-carpenter', 'Hare_Segz', 3, 0, 0, 'maul', 'Nick'),
  ('hobbit-seer-carpenter', 'Bubis', 3, 0, 0, 'point', 'Nick'),
  ('hobbit-seer-carpenter', 'Kevin', 3, 0, 0, 'investigate', 'Hare_Segz');

-- Utenti: password dal vecchio md5(...) in chiaro, ricodificata con bcrypt (compatibile con BCryptPasswordEncoder)
INSERT INTO player (id, username, email, password_hash, registered_on)
SELECT uuidv7(), username, lower(email), crypt(password, gen_salt('bf', 10)), registration_date
FROM old_player;

INSERT INTO friendship (id, player_id, friend_id, since)
SELECT uuidv7(), p.id, f.id, o.since
FROM old_friend o
JOIN player p ON p.username = o.player
JOIN player f ON f.username = o.friend;

-- Partite: finite (ended_at = inizio + durata), vincitore dal vecchio who_wins (0 farmers, 1 wolves, 2 hamster, 3 jester, 10 draw)
-- Sottofase: giorno 0 = VOTE, 1 = BALLOT_1, 2 = BALLOT_2 (sui voti); il resto e' EXTRA (vedi sotto per le azioni)
INSERT INTO game (id, public_id, master_id, started_at, ended_at, winner, round, phase, subphase)
SELECT uuidv7(), og.public_id, mp.id,
       og.start_at AT TIME ZONE 'Europe/Rome',
       (og.start_at AT TIME ZONE 'Europe/Rome') + og.game_duration,
       CASE og.who_wins WHEN 0 THEN 'FARMERS' WHEN 1 THEN 'WOLVES' WHEN 2 THEN 'HAMSTER' WHEN 3 THEN 'JESTER' WHEN 10 THEN 'DRAW' END,
       GREATEST(og.rounds, 1),
       CASE WHEN og.phase = 0 THEN 'NIGHT' ELSE 'DAY' END,
       CASE WHEN og.phase = 0 THEN 'NIGHT'
            ELSE CASE og.subphase WHEN 0 THEN 'VOTE' WHEN 1 THEN 'BALLOT_1' WHEN 2 THEN 'BALLOT_2' ELSE 'EXTRA' END
       END
FROM old_game og
JOIN old_plays om ON om.public_id = og.public_id AND om.role = 'master'
JOIN player mp ON mp.username = om.username;

-- Mazzo: quante carte di ogni ruolo tra i giocatori (il master non conta)
INSERT INTO game_role (game_id, role, cards)
SELECT g.id, upper(replace(op.role, ' ', '_')), count(*)
FROM old_plays op
JOIN game g ON g.public_id = op.public_id
WHERE op.role <> 'master'
GROUP BY g.id, op.role;

-- Giocatori con il ruolo (il master non ha un posto). Morte: tutti e quattro i campi o nessuno.
-- Morte di notte = NIGHT/NIGHT; morte di giorno = DAY/EXTRA (la morte avviene dopo le azioni extra).
INSERT INTO game_player (id, game_id, player_id, role, seat, death_round, death_phase, death_subphase, died_at)
SELECT uuidv7(), g.id, p.id, upper(replace(op.role, ' ', '_')), op.seat,
       op.round_of_death,
       CASE WHEN op.round_of_death IS NOT NULL THEN CASE WHEN op.phase_of_death = 0 THEN 'NIGHT' ELSE 'DAY' END END,
       CASE WHEN op.round_of_death IS NOT NULL THEN CASE WHEN op.phase_of_death = 0 THEN 'NIGHT' ELSE 'EXTRA' END END,
       CASE WHEN op.round_of_death IS NOT NULL THEN g.started_at + COALESCE(op.duration, interval '0') END
FROM old_plays op
JOIN game g ON g.public_id = op.public_id
JOIN player p ON p.username = op.username
WHERE op.role <> 'master';

-- Azioni: notte = NIGHT. Giorno: i voti hanno VOTE/BALLOT_1/BALLOT_2, le altre azioni (es. peste dopo il voto) sono EXTRA.
-- Le azioni del master (nessuna nei dati) sarebbero saltate: il JOIN su game_player le esclude.
INSERT INTO game_action (id, game_id, actor_id, target_id, round, phase, subphase, type, blocked, seen_wolf)
SELECT uuidv7(), g.id, a.id, t.id, oa.round,
       CASE WHEN oa.phase = 0 THEN 'NIGHT' ELSE 'DAY' END,
       CASE WHEN oa.phase = 0 THEN 'NIGHT'
            WHEN oa.type = 'vote' THEN CASE oa.subphase WHEN 0 THEN 'VOTE' WHEN 1 THEN 'BALLOT_1' ELSE 'BALLOT_2' END
            ELSE 'EXTRA' END,
       upper(oa.type), false, NULL
FROM old_action oa
JOIN game g ON g.public_id = oa.public_id
JOIN player ap ON ap.username = oa.username
JOIN game_player a ON a.game_id = g.id AND a.player_id = ap.id
LEFT JOIN player tp ON tp.username = oa.target
LEFT JOIN game_player t ON t.game_id = g.id AND t.player_id = tp.id;

DROP TABLE old_action, old_plays, old_game, old_friend, old_player;
COMMIT;
