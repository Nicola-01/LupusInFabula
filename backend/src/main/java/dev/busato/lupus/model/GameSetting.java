package dev.busato.lupus.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Settings that can be enabled in a game. Applied at creation by GameService; their effect on the game flow comes with the game logic.
 */
@Getter
@RequiredArgsConstructor
public enum GameSetting {
  MASTER_FREE(
      "Master-Free: No player is the master, each user chooses the target autonomously"),
  ILLUSIONIST_BLOCK(
      "Illusionist block: If a player is blocked by the illusionist he does not know it"),
  LARGER_ROLE_NUMBER(
      "Insert more roles than players, to give more randomness"),
  DORKY_SEEN_AS_WOLF(
      "Dorky seen as wolf: the seer sees the dorky as a wolf even before he joins the pack"),
  WOLVES_KNOW_DORKY(
      "Wolves know the dorky: the pack knows who the dorky is from the start; the dorky does not know the wolves until he joins"),
  TIE_WOLVES_WIN(
      "Tie at the last ballot: if the second ballot ends in a tie the wolves win, instead of a random tied player going to the stake");

  private final String description;
}
