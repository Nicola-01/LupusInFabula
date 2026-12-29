package dev.busato.lupus.repository;

import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GameSetting;
import dev.busato.lupus.model.Player;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface GameRepository extends JpaRepository<Game, UUID> {

  Optional<Game> findFirstByMasterIdAndEndedAtIsNull(UUID masterId);

  /** True if the player is master or player of a game not ended yet. */
  @Query("""
      SELECT count(g) > 0 FROM Game g
      WHERE g.endedAt IS NULL
        AND (g.master.id = :playerId
             OR EXISTS (SELECT gp FROM GamePlayer gp WHERE gp.game = g AND gp.player.id = :playerId))""")
  boolean existsOpenGameOf(UUID playerId);

  /** Public ids of the unfinished games where the player is master or has a seat (at most one by the creation rules). */
  @Query("""
      SELECT g.publicId FROM Game g
      WHERE g.endedAt IS NULL
        AND (g.master.id = :playerId
             OR EXISTS (SELECT gp FROM GamePlayer gp WHERE gp.game = g AND gp.player.id = :playerId))""")
  List<String> findOpenGameIdsOf(UUID playerId);

  /** The most recent game of the player, as master or player. */
  @Query("""
      SELECT g FROM Game g
      WHERE g.master.id = :playerId
         OR EXISTS (SELECT gp FROM GamePlayer gp WHERE gp.game = g AND gp.player.id = :playerId)
      ORDER BY g.startedAt DESC""")
  List<Game> findLatestOf(UUID playerId, Limit limit);

  boolean existsByPublicId(String publicId);

  Optional<Game> findByPublicId(String publicId);

  /**
   * The game row locked (SELECT ... FOR UPDATE) until the transaction ends: the writes of one game wait for each
   * other. Plain query on purpose: a fetch join cannot be locked on PostgreSQL. Only for the first read of a write.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT g FROM Game g WHERE g.publicId = :publicId")
  Optional<Game> findByPublicIdForUpdate(String publicId);

  /** Games run as master, ended, not MASTER_FREE (there the master plays and has a seat). */
  @Query("SELECT count(g) FROM Game g WHERE g.master = :master AND g.endedAt IS NOT NULL AND :masterFree NOT MEMBER OF g.settings")
  long countMastered(Player master, GameSetting masterFree);

  /** Games not ended yet, newest first; the master is fetched for the live board. */
  @Query("SELECT g FROM Game g JOIN FETCH g.master WHERE g.endedAt IS NULL ORDER BY g.startedAt DESC")
  List<Game> findLive(Limit limit);

  /** Game for the WebSocket: master and settings fetched, since the socket has no open session to load them lazily. */
  @Query("SELECT g FROM Game g JOIN FETCH g.master LEFT JOIN FETCH g.settings WHERE g.publicId = :publicId")
  Optional<Game> findForSocket(String publicId);
}
