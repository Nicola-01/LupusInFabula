package dev.busato.lupus.model;

/**
 * What a player did. {@code VOTE} is the day vote, the others are role powers (maul, protect, ...).
 * {@code SLEEP} is only a MASTER_FREE confirmation of a night without power: never sent to the engine, never saved in the log.
 */
public enum ActionType {
  VOTE,
  MAUL,
  INVESTIGATE,
  PROTECT,
  SHOT,
  RAGE,
  POINT,
  EXPLORE,
  BLOCK,
  PLAGUE,
  LOOK,
  REVENGE,
  LAST_CHANCE,
  BLOWUP,
  WATCH,
  TRACK,
  VISIT,
  SWAP,
  INVITE,
  DISGUISE,
  SCAVENGE,
  CHARM,
  BET,
  SLEEP
}
