package dev.busato.lupus.repository;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSubPhase;
import dev.busato.lupus.model.PendingAction;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PendingActionRepository extends JpaRepository<PendingAction, UUID> {

  /** The confirmations of the running subphase (MASTER_FREE). */
  List<PendingAction> findByGameAndRoundAndSubphase(Game game, int round, GameSubPhase subphase);

  /** Derived delete: loads the rows and removes them, used when a subphase resolves or the game is rewound. */
  void deleteByGame(Game game);
}
