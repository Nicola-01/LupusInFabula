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
      "Once per game, if he is voted to the stake, he refuses the wood: no stake that day.",
      "The carpenter is a farmer and wins with the farmers. Once per game, if he is voted to the"
          + " stake during the day, he refuses the wood: nobody is burnt that day, and he survives."
          + " The power works automatically: he cannot refuse it."),
  FARMER(
      RoleType.GOOD,
      WinFaction.FARMERS,
      8,
      1,
      "Inhabitant of Tabula. No power: by day he votes, by night he sleeps unaware of the danger.",
      "The farmer is an inhabitant of Tabula and wins with the farmers. He has no power: by day"
          + " he votes to send suspects to the gallows, and by night he sleeps, unaware of the"
          + " danger. The seer sees him as a good player."),
  HOBBIT(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "When there are more than one wolf, The Hobbit is immune to wolf attacks.",
      "The hobbit is a farmer and wins with the farmers. If more than one member of the pack is"
          + " alive at the start of the night (the puppy counts too), the wolves cannot kill him,"
          + " not even the explorer or the berserker. If only one member is left, he can be"
          + " mauled, but the knight can still protect him. He has no night power."),
  KAMIKAZE(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "If he dies at night, he explodes and kills everyone who visited him that night.",
      "The kamikaze is a farmer and wins with the farmers. If he dies at night, for any cause, he"
          + " explodes and kills everyone who visited him that night, even if they were protected"
          + " by the knight or their power was blocked by the illusionist. If the pack bites him"
          + " and the knight protects him, he survives and nothing explodes."),
  KNIGHT(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "At night he protects a player from the wolves, himself too, but never the same one two"
          + " nights in a row.",
      "The knight is a farmer and wins with the farmers. Every night, from the first one, he"
          + " protects one living player: the wolves cannot kill that player that night. He may"
          + " protect himself, but never the same player two nights in a row, himself included."
          + " His protection does not stop the explorer, the berserker, the sheriff, the kamikaze"
          + " explosion or the plague. If he protects the hamster, the hamster dies. If the"
          + " illusionist blocks him, his protection does not work."),
  MASON(
      RoleType.GOOD,
      WinFaction.FARMERS,
      2,
      2,
      "They are normal farmers who know each other during the game. There can be only two mansons in"
          + " a game.",
      "The mason is a farmer and wins with the farmers. He has no night power, but the two masons"
          + " know each other from the start. A game has either no masons or exactly two."),
  MEDIUM(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "From the second night, each night he learns whether a dead player was Wolf or Not Wolf.",
      "The medium is a farmer and wins with the farmers. He does not act on the first night. From"
          + " the second night on, he learns whether a dead player was a wolf or not, and he must"
          + " look whenever at least one player is dead. He can look at any dead player, whether"
          + " he died at night or during the day. A dead puppy or dorky always counts as a wolf."),
  SAM(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "If he is voted to the stake, before dying he points at a player, who dies at once.",
      "Sam is a farmer and wins with the farmers. When he is burnt at the stake, he may take"
          + " revenge: he points at one living player, who dies too. If he does not want revenge,"
          + " nothing happens."),
  SEER(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "At night he asks whether a player is a wolf. If he probes the hamster, it dies, and he is"
          + " told it is not a wolf.",
      "The seer is a farmer and wins with the farmers. Every night, from the first one, he asks"
          + " whether one living player other than himself is a wolf, and he is told yes or no."
          + " Wolves, the berserker and the explorer appear as wolves; the giuda appears as a"
          + " farmer; the puppy appears as a wolf only when he is in the pack and can bite; the"
          + " dorky appears as a wolf only once he has joined the pack (always, with the Dorky seen"
          + " as wolf setting). If he probes the hamster,"
          + " the hamster dies and the seer is told it is not a wolf."),
  SHERIFF(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "At night he may shoot a player. A pack member or a victory stealer dies; a villager makes"
          + " the sheriff die instead.",
      "The sheriff is a farmer and wins with the farmers. Every night, from the first one, he may"
          + " shoot one living player other than himself, or no one. If the target is a wolf, the"
          + " giuda, the hamster or the jester, the target dies. If the target is a farmer, or the"
          + " illusionist or the plague spreader, the sheriff dies instead. The knight's protection"
          + " does not stop the shot, and if the illusionist blocks the sheriff, nothing happens."),
  WATCHMAN(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "Every night he watches a player and learns who went to that player's house, never their roles.",
      "The watchman is a farmer and wins with the farmers. Every night, from the first one, he"
          + " watches one living player other than himself. In the morning he learns the names of"
          + " everyone who went to that player's house that night, himself excluded, even if they"
          + " were blocked. He never learns their roles."),
  TRACKER(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "Every night he tracks a living player and learns where that player went: no names, one or two.",
      "The tracker is a farmer and wins with the farmers. Every night, from the first one, he tracks"
          + " one living player other than himself. In the morning he learns where that player went:"
          + " no names, one or two. A wolf who does not bite has stayed home, so it is not named."),
  HARLOT(
      RoleType.GOOD,
      WinFaction.FARMERS,
      1,
      1,
      "Each night she may visit a player, not the same one two nights running. She dies if she"
          + " visits the pack, or it kills her host.",
      "The harlot is a farmer and wins with the farmers. Every night, from the first one, she may"
          + " visit one living player other than herself, or stay home by choosing no target. She"
          + " may not visit the same player two nights in a row. While she is out, any action aimed"
          + " at her fails. If she goes out and the pack attacks her, she does not die. If the pack"
          + " kills the player she visits, she dies too; if that player is protected or immune, both"
          + " survive. If she visits a member of the pack, she dies. If she is blocked, she stays"
          + " home and can die there; if she is invited, she visits nobody."),
  BERSERKER(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "Once per game, at night, he attacks two players, passing the knight's protection, and dies"
          + " that same night.",
      "The berserker is a wolf and wins with the wolves. He is part of the pack and takes part in"
          + " the night bite like the other wolves. Once per game, he can rage on two living"
          + " players who are not wolves: both die, even if the knight protects them, and the"
          + " berserker dies that same night. With only one target, it is an ordinary pack bite"
          + " and the rage is not used. A rage on the hamster, or on a hobbit while the pack has"
          + " more than one member, kills no one, but the berserker still dies. If the illusionist"
          + " blocks him, the rage is wasted and he survives."),
  DORKY(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "A wolf outside the pack. Each night he points at a player: a wolf lets him in. With no"
          + " wolves left, he joins anyway.",
      "The dorky is a wolf who does not know the pack, and wins with the wolves. Until he joins the"
          + " pack, every night he points at one living player other than himself. He joins the"
          + " pack if the player he points at is a wolf, the puppy, the explorer or the berserker,"
          + " even if the illusionist blocks his point. He also joins if no wolves are left alive,"
          + " the puppy included. Outside the pack he does not know the wolves, and the wolves do"
          + " not know him unless the Wolves know the dorky setting is on. Outside the pack he"
          + " counts against the wolves in the victory count. Once inside, he bites with the pack"
          + " and counts for them."),
  EXPLORER(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "A wolf of the pack. Once per game he can explore: his attack passes the knight's"
          + " protection.",
      "The explorer is a wolf and wins with the wolves. He is part of the pack and bites with it"
          + " every night. Once per game, instead of the pack bite, he can explore one living"
          + " player who is not a wolf: that player dies, even if the knight protects them. The"
          + " hamster is immune, and so is the hobbit while the pack has more than one member. The"
          + " illusionist cannot block the exploration, only his bite. After that, he is an"
          + " ordinary member of the pack."),
  GIUDA(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "Traitor farmer who wins with the wolves; the seer sees him as a farmer. At the start he"
          + " knows one wolf.",
      "The giuda is a traitor farmer who wins with the wolves. He has no night power. At the start"
          + " of the game, he learns the exact role of one wolf of the starting pack, chosen by the"
          + " game; if that wolf dies, he learns no other. He is not in the pack: in the victory"
          + " count he counts against the wolves, and they can kill him. The seer sees him as a"
          + " farmer."),
  PUPPY(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "Always in the pack, but he mauls only when he is the last wolf, and not on his first night"
          + " alone.",
      "The puppy is a wolf who wins with the wolves. He is always a member of the pack, so the"
          + " other wolves cannot choose him as a target. He bites only when no other pack member"
          + " is alive, and not on the first night if he is alone. Until then he has no night"
          + " action, and the seer sees him as a farmer. While alive, he counts for the wolves in"
          + " the victory count."),
  WOLF(
      RoleType.EVIL,
      WinFaction.WOLVES,
      5,
      1,
      "The wolves know each other and each night agree on whom to maul.",
      "The wolf is a member of the pack and wins with the wolves. Every night the wolves agree on a"
          + " living player who is not part of the pack, and one of them bites that player. The"
          + " target dies, unless the knight protects it, it is the hamster, or it is a hobbit"
          + " while the pack has more than one member. If the illusionist blocks the wolf that"
          + " bites, the bite does nothing."),
  WOLF_BOMBER(
      RoleType.EVIL,
      WinFaction.WOLVES,
      1,
      1,
      "A wolf of the pack. The seer sees him as a wolf. If the bite that kills the kamikaze is his,"
          + " nothing explodes.",
      "The wolf bomber is a wolf and wins with the wolves. He is part of the pack and bites with it"
          + " like any other wolf, and the seer sees him as a wolf. If the bite that kills the"
          + " kamikaze is his, the kamikaze does not explode."),
  HAMSTER(
      RoleType.VICTORY_STEALER,
      WinFaction.HAMSTER,
      1,
      1,
      "Wolves cannot kill him. He dies if the seer probes him or the knight protects him. Wins if"
          + " he survives with the villagers.",
      "The hamster is a victory stealer: he is neither a wolf nor a farmer. The wolves cannot kill"
          + " him with a bite, and neither can the explorer or the berserker. He dies at night"
          + " if the seer probes him, if the knight protects him, or if the sheriff shoots him."
          + " If the wolves are all dead and he is still alive, he wins instead of the farmers."),
  JESTER(
      RoleType.VICTORY_STEALER,
      WinFaction.JESTER,
      1,
      1,
      "The Jester wins, alone, if he is burnt at the stake.",
      "The jester is a victory stealer and wins alone if he is burnt at the stake after a vote."
          + " Dying in other ways, such as from the plague, does not give him the win. He has no"
          + " night power."),
  VULTURE(
      RoleType.VICTORY_STEALER,
      WinFaction.VULTURE,
      1,
      1,
      "Each night he marks a player: if that player dies that night, he scores a point. 2 points win"
          + " (3 from 9 players).",
      "The vulture is a victory stealer. Every night, from the first one, he chooses one living player"
          + " other than himself. He scores a point if that player dies that night, for any cause,"
          + " as long as the vulture is alive and was not blocked or invited that night. In the"
          + " morning he wins with 2 points if there are up to 8 players, or with 3 points from 9"
          + " players."),
  HANGMAN(
      RoleType.VICTORY_STEALER,
      WinFaction.HANGMAN,
      1,
      1,
      "At the start the game picks a good player as his target. He wins if that player is burnt at"
          + " the stake while he is alive.",
      "The hangman is a victory stealer and has no night power. At the start of the game, the game"
          + " picks a good player as his target. He wins if that target is burnt at the stake while"
          + " he is alive. If the target dies in another way, he wins if he himself is burnt at the"
          + " stake."),
  PIPER(
      RoleType.VICTORY_STEALER,
      WinFaction.PIPER,
      1,
      1,
      "Each night he charms one player, two if there are at least 8. He wins when he is alive and"
          + " every other living player is charmed.",
      "The piper is a victory stealer. Every night, from the first one, he charms one living player"
          + " other than himself who is not already charmed. With at least 8 players he charms two;"
          + " if fewer players are left to charm, he charms fewer. The charmed player knows they are"
          + " charmed, but not by whom. He wins when he is alive and every other living player is"
          + " charmed. This is checked after every death and every night."),
  GAMBLER(
      RoleType.VICTORY_STEALER,
      WinFaction.GAMBLER,
      1,
      1,
      "He bets on a living player. When wolves or farmers would win, if that player is alive he wins"
          + " instead, even if he is dead.",
      "The gambler is a victory stealer. Until he has a valid bet, every night, from the first one,"
          + " he bets on one living player other than himself. If the bet is blocked or invited, he"
          + " places it again the next night. If the bet dies, he has lost. When the wolves or the"
          + " farmers would win, if his bet is still alive he wins instead, even if he is dead. He"
          + " does not beat the other victory stealers, and a draw stays a draw."),
  ILLUSIONIST(
      RoleType.NEUTRAL,
      WinFaction.WOLVES,
      1,
      1,
      "He chooses a player during the night and blocks his power for that night.",
      "The illusionist is a neutral player whose faction is the wolves. Every night, from the first"
          + " one, he chooses a living player other than himself and blocks that player's power for"
          + " the night: the blocked power has no effect. If he blocks the wolf that is biting, the"
          + " bite does nothing. He cannot stop the explorer's exploration. Unless the Illusionist"
          + " block setting is on, the blocked player is"
          + " told in the morning. He is not in the pack: in the victory count he counts against"
          + " the wolves."),
  PLAGUE_SPREADER(
      RoleType.NEUTRAL,
      WinFaction.FARMERS,
      1,
      1,
      "At night he anoints a player. The next day, if the anointed says yes or no, he dies and it"
          + " passes to his two neighbours.",
      "The plague spreader is a neutral player whose faction is the farmers. Every night, from the"
          + " first one, he anoints one living player, himself included. During the day, if the"
          + " anointed player says yes or no, that player dies and the anointing passes to the two"
          + " nearest living neighbours, on the left and on the right. The knight cannot protect"
          + " against the anointing. It can happen at any time during the day, and if the death"
          + " decides the victory, the game ends at once."),
  FERRYMAN(
      RoleType.NEUTRAL,
      WinFaction.FARMERS,
      1,
      1,
      "Each night he picks two different living players, himself included, and swaps their actions.",
      "The ferryman is a neutral player whose faction is the farmers. Every night, from the first one,"
          + " he chooses two different living players, himself included. Whoever acts on the first"
          + " choice ends up on the second, and the other way round. The swap applies to every action"
          + " except blocks, swaps, points, looks, watches and tracks. A visit goes to the real target."
          + " If the pack ends on one of its own members, that member dies. The player who acted is not"
          + " told of the swap: the answer arrives as if it came from the target they chose. Limits such"
          + " as 'not the same as yesterday' check the chosen target, not the real one."),
  INNKEEPER(
      RoleType.NEUTRAL,
      WinFaction.FARMERS,
      1,
      1,
      "Each night he invites a living player, never the same one two nights in a row. The invitee's"
          + " action has no effect.",
      "The innkeeper is a neutral player whose faction is the farmers. Every night, from the first one,"
          + " he invites one living player other than himself, never the same one two nights in a row."
          + " The invitee's action has no effect, and it is not a visit: the invitee is recorded as having"
          + " gone to the innkeeper, and learns it in the morning. Any action aimed at an invitee fails,"
          + " because they are not at home. If the pack kills the innkeeper, the invitee dies too."),
  FORGER(
      RoleType.NEUTRAL,
      WinFaction.WOLVES,
      1,
      1,
      "Each night he disguises a living player, himself included, not the same one two nights"
          + " running. The seer's answer is reversed.",
      "The forger is a neutral player whose faction is the wolves. Every night, from the first one, he"
          + " disguises one living player, himself included, never the same player two nights in a row."
          + " The seer's answer about a disguised player is reversed. Only the seer is fooled, not the"
          + " medium. A hamster probed by the seer dies anyway.");

  private final RoleType type;
  private final WinFaction withWhoWins;
  private final int maxNumber;

  /** Cards needed when the role is in the deck: 0 or at least this many. */
  private final int minNumber;

  /** Short card text, max ~120 chars. */
  private final String shortDescription;

  /** Full rules of the role, shown in the detail dialog and on the rules page. */
  private final String description;
}
