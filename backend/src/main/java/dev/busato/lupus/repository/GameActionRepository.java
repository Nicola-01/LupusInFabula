package dev.busato.lupus.repository;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameAction;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface GameActionRepository extends JpaRepository<GameAction, UUID> {

  /** The whole log of a game in insertion order (UUID v7 ids are time-ordered); actor and target fetched. */
  @Query("SELECT a FROM GameAction a JOIN FETCH a.actor LEFT JOIN FETCH a.target WHERE a.game = :game ORDER BY a.round, a.id")
  List<GameAction> findLog(Game game);
}
