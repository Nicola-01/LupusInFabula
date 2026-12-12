package dev.busato.lupus.service;

import dev.busato.lupus.dto.RoleStatResponse;
import dev.busato.lupus.dto.StatisticResponse;
import dev.busato.lupus.dto.UserGameResponse;
import dev.busato.lupus.exceptions.PlayerNotFoundException;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Player;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import dev.busato.lupus.repository.PlayerRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A player's past games and statistics. Only ended games: an open game would reveal the roles. */
@Service
@RequiredArgsConstructor
public class StatisticService {

  private final PlayerRepository playerRepository;
  private final GamePlayerRepository gamePlayerRepository;
  private final GameRepository gameRepository;

  @Transactional(readOnly = true)
  public List<UserGameResponse> logs(String username) {
    return games(player(username));
  }

  /** Games run as master and, per role, the games played and won. */
  @Transactional(readOnly = true)
  public StatisticResponse statistic(String username) {
    Player player = player(username);
    List<UserGameResponse> games = games(player);
    Map<Role, List<UserGameResponse>> byRole =
        games.stream().collect(Collectors.groupingBy(UserGameResponse::role, () -> new EnumMap<>(Role.class), Collectors.toList()));
    List<RoleStatResponse> roles =
        byRole.entrySet().stream()
            .map(e -> new RoleStatResponse(
                e.getKey(),
                e.getKey().getWithWhoWins(),
                e.getValue().size(),
                e.getValue().stream().filter(UserGameResponse::won).count()))
            .toList();
    return new StatisticResponse(gameRepository.countMastered(player, GameSetting.MASTER_FREE), roles);
  }

  private List<UserGameResponse> games(Player player) {
    return gamePlayerRepository.findEndedSeats(player).stream().map(StatisticService::toGame).toList();
  }

  private static UserGameResponse toGame(GamePlayer seat) {
    Game game = seat.getGame();
    Role role = seat.getRole();
    return new UserGameResponse(
        game.getPublicId(),
        game.getStartedAt(),
        game.getEndedAt(),
        game.getRound(),
        game.getPlayers().size(),
        role,
        role.getWithWhoWins(),
        game.getWinner(),
        role.getWithWhoWins() == game.getWinner());
  }

  private Player player(String username) {
    return playerRepository
        .findByUsernameIgnoreCaseAndDeletedAtIsNull(username)
        .orElseThrow(() -> new PlayerNotFoundException(username));
  }
}
