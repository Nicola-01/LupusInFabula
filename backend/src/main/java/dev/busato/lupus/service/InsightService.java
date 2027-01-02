package dev.busato.lupus.service;

import dev.busato.lupus.dto.BlockedResponse;
import dev.busato.lupus.dto.InsightsResponse;
import dev.busato.lupus.dto.PrivateInsightResponse;
import dev.busato.lupus.model.ActionType;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.repository.GameActionRepository;
import dev.busato.lupus.repository.GameRepository;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The private answers of the night (seer, medium, dorky) and the blocks of the illusionist, read from the log.
 * Rows exist only once the night is resolved, so the answers are read in the morning.
 */
@Service
@RequiredArgsConstructor
public class InsightService {

  /** The actions whose answer is kept on the row (GameAction.seenWolf). */
  private static final Set<ActionType> ANSWERING = EnumSet.of(ActionType.INVESTIGATE, ActionType.LOOK, ActionType.POINT);

  private final GameRepository gameRepository;
  private final GameActionRepository gameActionRepository;

  /** The answers and the blocks the viewer may read (null viewer = anonymous). */
  @Transactional(readOnly = true)
  public InsightsResponse insights(UUID viewerId, String publicId) {
    Game game = GameTables.find(gameRepository, publicId);
    List<GameAction> log = gameActionRepository.findLog(game);
    return new InsightsResponse(answers(game, viewerId, log), blocked(game, viewerId, log));
  }

  /** The answers that landed (not blocked, with an answer) whose asker the viewer may read. */
  private static List<PrivateInsightResponse> answers(Game game, UUID viewerId, List<GameAction> log) {
    return log.stream()
        .filter(a -> ANSWERING.contains(a.getType()) && !a.isBlocked() && a.getSeenWolf() != null)
        .filter(a -> RoleVisibility.seesAnswersOf(game, viewerId, a.getActor().getPlayer().getId()))
        .map(a -> new PrivateInsightResponse(
            a.getActor().getPlayer().getUsername(),
            a.getRound(),
            a.getType(),
            a.getTarget().getPlayer().getUsername(),
            a.getSeenWolf()))
        .toList();
  }

  /**
   * The rounds in which a player was blocked (a BLOCK that landed on him, with or without an action of his);
   * none with ILLUSIONIST_BLOCK, where the blocked does not know (rule 23). A block on an explorer who explored
   * that round is not shown either: the exploration ignores the illusionist (regola 27).
   */
  private static List<BlockedResponse> blocked(Game game, UUID viewerId, List<GameAction> log) {
    if (game.getSettings().contains(GameSetting.ILLUSIONIST_BLOCK)) return List.of();
    return log.stream()
        .filter(a -> a.getType() == ActionType.BLOCK && !a.isBlocked() && a.getTarget() != null)
        .filter(a -> !exploredAnyway(a, log))
        .filter(a -> RoleVisibility.seesAnswersOf(game, viewerId, a.getTarget().getPlayer().getId()))
        .map(a -> new BlockedResponse(a.getTarget().getPlayer().getUsername(), a.getRound()))
        .toList();
  }

  /**
   * True if the blocked player made an EXPLORE that round that was not blocked (regola 27). Old rows with a blocked
   * EXPLORE do not count, so those games keep showing the block.
   */
  private static boolean exploredAnyway(GameAction block, List<GameAction> log) {
    return log.stream()
        .anyMatch(a -> a.getType() == ActionType.EXPLORE
            && !a.isBlocked()
            && a.getActor() != null
            && Objects.equals(a.getRound(), block.getRound())
            && Objects.equals(a.getActor().getPlayer().getId(), block.getTarget().getPlayer().getId()));
  }
}
