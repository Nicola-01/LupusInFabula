package dev.busato.lupus.repository;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.PendingAction;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface PendingActionRepository extends JpaRepository<PendingAction, UUID> {

  /** The confirmations of the running subphase (MASTER_FREE). */
  List<PendingAction> findByGameAndRoundAndSubphase(Game game, int round, GameSubPhase subphase);

  /** The day votes confirmed so far in a subphase; voter and target fetched with their player for the username. */
  @Query("SELECT p FROM PendingAction p JOIN FETCH p.sender s JOIN FETCH s.player LEFT JOIN FETCH p.target t LEFT JOIN FETCH t.player WHERE p.game = :game AND p.round = :round AND p.subphase = :subphase AND p.type = dev.busato.lupus.model.ActionType.VOTE")
  List<PendingAction> findVotes(Game game, int round, GameSubPhase subphase);

  /** Derived delete: loads the rows and removes them, used when a subphase resolves or the game is rewound. */
  void deleteByGame(Game game);
}
