package dev.busato.lupus.model;

/** A sign left on a seat by a role, shown on the table (see GET /game/marks/{publicId}). */
public enum MarkType {
  /** The piper charmed this player. */
  CHARMED,
  /** The hangman's target. */
  HUNTED,
  /** The gambler's bet. */
  BET,
  /** The vulture's point: this player died and gave the point. */
  POINT,
  /** The innkeeper's invitee of that night. */
  INVITED
}
