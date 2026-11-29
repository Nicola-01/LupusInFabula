package dev.busato.lupus.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UuidGenerator;

/**
 * A confirmation of MASTER_FREE, not yet resolved: what a player sent in the running subphase. Rows are
 * deleted when the subphase resolves, and by every rewind. The master's games never have rows here.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "pending_action", indexes = @Index(columnList = "game_id, round, subphase"))
public class PendingAction {

  @Id
  @GeneratedValue
  @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "game_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private Game game;

  @Column(nullable = false)
  private int round;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private GameSubPhase subphase;

  /** The player who confirmed (for the pack: each living member). */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "sender_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private GamePlayer sender;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ActionType type;

  /** Who performs the action: the sender, or for the pack the chosen attacker. */
  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "actor_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private GamePlayer actor;

  /** {@code null} = no target. */
  @ManyToOne(fetch = FetchType.LAZY, optional = true)
  @JoinColumn(name = "target_id")
  @OnDelete(action = OnDeleteAction.CASCADE)
  private GamePlayer target;

  @CreationTimestamp
  @Column(nullable = false, updatable = false)
  private Instant createdAt;
}
