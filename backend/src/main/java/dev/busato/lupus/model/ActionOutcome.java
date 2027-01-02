package dev.busato.lupus.model;

/** Special result of a night action, shown in the log. Null in the log when nothing special happened. */
public enum ActionOutcome {
  /** The target was out of home (innkeeper's invitee or a harlot who went out): the action failed. */
  NOBODY_HOME,
  /** The actor was invited to the innkeeper's house: the action had no effect. */
  INVITED,
  /** The vulture scored a point: the target died this night. */
  SCORED
}
