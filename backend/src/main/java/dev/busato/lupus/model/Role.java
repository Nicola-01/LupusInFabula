package dev.busato.lupus.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * The playable roles of the game (wolf, seer, ...). The list is fixed in code, not in the database:
 * a {@code GamePlayer} stores the constant name. The master is {@code Game.master}, not a role.
 */
@Getter
@RequiredArgsConstructor
public enum Role {
  CARPENTER(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "Once per game, if he is voted to the stake, he refuses the wood: no stake that day."),
  FARMER(
      RoleType.GOOD,
      WinFaction.FARMERS,
      8,
      1,
      "Inhabitant of Tabula. By day he stands in the courtroom to vote and send suspects to the"
          + " gallows, and by night he sleeps unaware of the danger."),
  HOBBIT(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "When there are more than one wolf, The Hobbit is immune to wolf attacks."),
  KAMIKAZE(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "If he dies at night, he explodes and kills everyone who visited him that night."),
  KNIGHT(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "At night he protects a player from the wolves (not from the anointing). Never himself,"
          + " never the same player two nights in a row."),
  MASON(
      RoleType.GOOD,
      WinFaction.FARMERS,
      2,
      2,
      "They are normal farmers who know each other during the game. There can be only two mansons in"
          + " a game."),
  MEDIUM(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "From the second night, each night he learns whether a dead player was Wolf or Not Wolf."),
  SAM(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "If he is voted to the stake, before dying he points at a player, who dies at once."),
  SEER(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "At night he asks whether a player is a wolf. If he probes the hamster, it dies and he is"
          + " not told."),
  SHERIFF(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "At night he may shoot a player. A pack member or a victory stealer dies; a villager makes"
          + " the sheriff die instead."),
  BERSERKER(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "Once per game, at night, he attacks two players, passing the knight's protection, and dies"
          + " that same night."),
  DORKY(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "A wolf who does not know the pack. Each night he points at a player: if it is a wolf, he"
          + " joins the pack. If no wolves are left, he joins it anyway."),
  EXPLORER(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "A wolf of the pack. Once per game he can explore: his attack passes the knight's"
          + " protection."),
  GIUDA(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "Traitor farmer that plays and wins with the wolves (he is seen as a farmer by the seer). At the"
          + " beginning of the game, he only knows one wolf pack."),
  PUPPY(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "Always in the pack, but he mauls only when he is the last wolf, and not on his first night"
          + " alone."),
  WOLF(
      RoleType.EVIL,
      WinFaction.WOLVES,
      5,
      1,
      "The wolves know each other and each night agree on whom to maul."),
  HAMSTER(
      RoleType.VICTORY_STEALER,
      WinFaction.HAMSTER,
      1,
      1,
      "Wolves cannot kill him. He dies if the seer probes him or the knight protects him. Wins if"
          + " he survives with the villagers."),
  JESTER(
      RoleType.VICTORY_STEALER,
      WinFaction.JESTER,
      1,
      1,
      "The Jester wins, alone, if he is burnt at the stake."),
  ILLUSIONIST(
      RoleType.NEUTRAL,
      WinFaction.WOLVES,
      1,
      1,
      "He chooses a player during the night and blocks his power for that night."),
  PLAGUE_SPREADER(
      RoleType.NEUTRAL,
      WinFaction.FARMERS,
      1,
      1,
      "At night he anoints a player. The next day, if the anointed says yes or no, he dies and the"
          + " anointing passes to his two neighbours.");

  private final RoleType type;
  private final WinFaction withWhoWins;
  private final int maxNumber;

  /** Cards needed when the role is in the deck: 0 or at least this many. */
  private final int minNumber;
  private final String description;
}
