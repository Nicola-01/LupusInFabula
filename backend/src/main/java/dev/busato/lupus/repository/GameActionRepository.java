package dev.busato.lupus.repository;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import dev.busato.lupus.model.GameSubPhase;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface GameActionRepository extends JpaRepository<GameAction, UUID> {

  /** The whole log of a game in insertion order (UUID v7 ids are time-ordered); actor and target fetched. */
  @Query("SELECT a FROM GameAction a JOIN FETCH a.actor LEFT JOIN FETCH a.target LEFT JOIN FETCH a.landedOn WHERE a.game = :game ORDER BY a.round, a.id")
  List<GameAction> findLog(Game game);

  /**
   * Deletes the log from a point on: the given subphases of the round, and every later round. Bulk delete, so
   * it skips the entities already loaded (fine: the rewind does not change them). The subphases are an IN list
   * because the enums are stored as text, so {@code >=} would compare strings.
   */
  @Modifying
  @Query("DELETE FROM GameAction a WHERE a.game = :game AND ((a.round = :round AND a.subphase IN :subphases) OR a.round > :round)")
  void deleteFrom(Game game, int round, Collection<GameSubPhase> subphases);
}
