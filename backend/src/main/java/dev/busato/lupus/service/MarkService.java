package dev.busato.lupus.service;

import dev.busato.lupus.dto.MarkResponse;
import dev.busato.lupus.dto.MarksResponse;
import dev.busato.lupus.engine.PastAction;
import dev.busato.lupus.engine.Seat;
import dev.busato.lupus.engine.Table;
import dev.busato.lupus.model.ActionOutcome;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.MarkType;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The marks the roles leave on the table (docs/new-roles-api.md 3.3). Computed from the seats and the log on every read,
 * nothing stored: a rewind removes the marks by itself. Read-only.
 */
@Service
@RequiredArgsConstructor
public class MarkService {

  private final GameRepository gameRepository;
  private final GamePlayerRepository gamePlayerRepository;
  private final GameActionRepository gameActionRepository;

  /**
   * The marks the viewer may read (null viewer = anonymous). Everything if the viewer sees all (the master of a game with
   * a master, or the game is over); otherwise the viewer's own marks, the charms on him (owner hidden), and the innkeeper's
   * invitations to him. A spectator or an anonymous reads none. pointsNeeded: see {@link MarksResponse}.
   */
  @Transactional(readOnly = true)
  public MarksResponse marks(UUID viewerId, String publicId) {
    Game game = GameTables.find(gameRepository, publicId);
    List<GamePlayer> seats = gamePlayerRepository.findSeats(game);
    Table table = GameTables.of(game, seats, gameActionRepository.findLog(game));
    Map<Integer, String> names = seats.stream().collect(Collectors.toMap(GamePlayer::getSeat, gp -> gp.getPlayer().getUsername()));
    boolean all = RoleVisibility.seesAll(game, viewerId);
    Integer me = seats.stream()
        .filter(gp -> gp.getPlayer().getId().equals(viewerId))
        .map(GamePlayer::getSeat)
        .findFirst()
        .orElse(null);
    List<MarkResponse> marks =
        marks(table).stream()
            .filter(m -> all || visible(m, me))
            .map(m -> new MarkResponse(m.type(), owner(m, all, me, names), names.get(m.target()), m.round()))
            .toList();
    boolean vultureSeated = table.seats().stream().anyMatch(s -> s.role() == Role.VULTURE);
    boolean vultureViewer = me != null && table.seat(me).role() == Role.VULTURE;
    Integer pointsNeeded = vultureSeated && (all || vultureViewer) ? (int) table.vulturePointsNeeded() : null;
    return new MarksResponse(marks, pointsNeeded);
  }

  /**
   * Every mark of the game, in round order then log order; the hangman's mark first. HUNTED is not in the log: it is
   * there from the start of the game (the target is chosen then), so a rewind keeps it. The others come from the log.
   */
  private static List<Mark> marks(Table table) {
    List<Mark> marks = new ArrayList<>();
    Seat hangman = table.seats().stream().filter(s -> s.role() == Role.HANGMAN).findFirst().orElse(null);
    if (hangman != null && table.hangmanTarget() != null) {
      marks.add(new Mark(MarkType.HUNTED, hangman.seat(), table.hangmanTarget(), 1));
    }
    boolean betPlaced = false;
    for (PastAction p : table.history()) {
      Integer landed = p.landed();
      if (landed == null) continue;
      switch (p.type()) {
        case CHARM -> {
          if (!p.blocked() && p.outcome() == null) marks.add(new Mark(MarkType.CHARMED, p.actor(), landed, p.round()));
        }
        case BET -> {
          // only the first valid bet counts (the gambler bets again only while he has none)
          if (!betPlaced && !p.blocked() && p.outcome() == null) {
            betPlaced = true;
            marks.add(new Mark(MarkType.BET, p.actor(), landed, p.round()));
          }
        }
        case SCAVENGE -> {
          if (p.outcome() == ActionOutcome.SCORED) marks.add(new Mark(MarkType.POINT, p.actor(), landed, p.round()));
        }
        case INVITE -> {
          if (!p.blocked() && !landed.equals(p.actor())) marks.add(new Mark(MarkType.INVITED, p.actor(), landed, p.round()));
        }
        default -> {
          // no mark
        }
      }
    }
    marks.sort(Comparator.comparingInt(Mark::round));
    return marks;
  }

  /** The viewer's own marks, the charms on him, and the invitations to him. */
  private static boolean visible(Mark m, Integer me) {
    if (me == null) return false;
    boolean toMe = m.target() == me && (m.type() == MarkType.CHARMED || m.type() == MarkType.INVITED);
    return m.owner() == me || toMe;
  }

  /** The owner's name; hidden (null) for a charm that the charmed player reads, who does not see the piper. */
  private static String owner(Mark m, boolean all, Integer me, Map<Integer, String> names) {
    boolean hidden = !all && m.type() == MarkType.CHARMED && !Objects.equals(m.owner(), me);
    return hidden ? null : names.get(m.owner());
  }

  /** A mark as the engine computes it: who left it (seat), on which seat, counting from which round. */
  private record Mark(MarkType type, int owner, int target, int round) {}
}
