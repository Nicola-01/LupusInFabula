package dev.busato.lupus.engine;

import dev.busato.lupus.model.ActionOutcome;
import dev.busato.lupus.model.ActionType;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Who went to whose house tonight, read from the resolved actions. Used by the kamikaze (every visitor dies),
 * the watchman (who went to a seat) and the tracker (where a seat went).
 */
public final class Visits {

  /** One visit: the visitor went to this house (a seat, the real one after a swap). */
  public record Visit(int visitor, int house) {}

  private Visits() {}

  /**
   * Every visit of the night. An action with a target visits the house it landed on, blocked or empty house included,
   * except: an INVITE (the invitee goes to the innkeeper instead, if not blocked and not landed on the innkeeper), an
   * action sent away (outcome INVITED), a blocked VISIT (she stays home), and a visit to one's own house (no journey).
   */
  public static List<Visit> of(List<ResolvedAction> actions) {
    List<Visit> visits = new ArrayList<>();
    for (ResolvedAction r : actions) {
      Visit visit = visitOf(r);
      if (visit != null) visits.add(visit);
    }
    return visits;
  }

  /** The visit of one resolved action, or null if it is not a visit. */
  private static Visit visitOf(ResolvedAction r) {
    int actor = r.action().actor();
    Integer landed = r.landed();
    if (landed == null || r.blocked() && r.action().type() == ActionType.VISIT) return null;
    if (r.action().type() == ActionType.INVITE) {
      return r.blocked() || landed == actor ? null : new Visit(landed, actor);
    }
    if (r.outcome() == ActionOutcome.INVITED || landed == actor) return null;
    return new Visit(actor, landed);
  }

  /** The seats that went to this house tonight, ascending; excludedSeat (may be null) is left out. */
  public static List<Integer> visitorsOf(List<ResolvedAction> actions, int house, Integer excludedSeat) {
    return of(actions).stream()
        .filter(v -> v.house() == house && !Objects.equals(v.visitor(), excludedSeat))
        .map(Visit::visitor)
        .distinct()
        .sorted()
        .toList();
  }

  /** The houses this seat went to tonight, distinct, ascending (empty = it stayed home). */
  public static List<Integer> housesOf(List<ResolvedAction> actions, int visitor) {
    return of(actions).stream()
        .filter(v -> v.visitor() == visitor)
        .map(Visit::house)
        .distinct()
        .sorted()
        .toList();
  }
}
