package dev.busato.lupus.model;

/** Step inside a phase. The night has one step; the day goes vote -> ballot 1 -> ballot 2 -> extra actions. */
public enum GameSubPhase {
  /** Night actions of the roles. */
  NIGHT,
  /** First day vote: every player votes. */
  VOTE,
  /** Ballot 1 among the most voted, if the vote is a tie. */
  BALLOT_1,
  /** Ballot 2, if ballot 1 is a tie too. */
  BALLOT_2,
  /** Actions after the vote (e.g. Sam's last words). */
  EXTRA
}
