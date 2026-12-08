import { Moon, Sun, Vote } from "lucide-react";
import { Ornament, Panel } from "@/components/lupus";
import { cn } from "@/lib/utils";
import { Chapter, ChapterTitle, Lines, SubChapter, TEXT } from "./RulesParts";

// Rules text: verbatim from the original page (JSX line-wrapping collapsed to single spaces). Do not edit the wording.
const INTRO = "In the remote village of Fabula, some people become werewolves at night. They attack an innocent person to satisfy their instincts. During the day, the survivors discuss what to do. At the end of the discussion, they lynch one of them. Who will survive the massacre?";
const AIM = "There are two factions in the game: the Werewolves and the Villagers. The aim of the Werewolf faction is to eliminate all villagers. Conversely, the aim of the Villagers faction is to lynch all the Werewolves.";
const PREPARATION = "Before the game starts, one player is chosen to be the master/moderator. He doesn’t belong to any faction, and he will only manage the game tracking everything that will happen. The other players will play the role given to them by their card and look at their own card secretly.";
const GAME = "The game is divided into two phases: night and day. At night each role with an effect that resolves during this phase will be called by the master to perform the respective action described in the role card. Once the master has called all roles with a night effect, night will end and the day phase will begin. During the day, people will discuss and vote to lynch someone, hopefully a wolf or a member of the wolf faction.";
const NIGHT = "The moderator declares the beginning of the night (”it is night, everyone close your eyes”). All players then close their eyes, trying not to make any kind of noise for all the duration of this phase. The master then begins to call each role with effect:";
const NIGHT_WOLVES_HEAD = "Example of wolves calling:";
const NIGHT_WOLVES = [
  "Master: ”Wolves open their eyes and choose who to go and maul.”",
  "Wolves silently agree and point to their prey",
  "Master: ”Decide who to send among you to maul your chosen prey”",
  "Wolves indicate who among them will go",
  "Master: ”The wolves close their eyes.”",
];
const NIGHT_GOOD_HEAD = "Example of good role calling (e.g: Seer):";
const NIGHT_GOOD = [
  "Master: ”Seer open eyes and choose whom to investigate”",
  "Seer points to the player he wants to investigate",
  "Master nods to say whether the player has a bad or good role",
  "Master: ”Seer closes eyes.”",
];
const NIGHT_NOTE = "Note: This phase should be played even if the called role is already dead in order to not give clues to others. Once the master has called all roles with night effect, the night is over.";
const DAY = "The master now declares the start of the day (”it’s day, everybody open your eyes”). The master then gives a recap of what happened during the past night, listing who died (if anyone died), who was anointed, etc. without giving explicit information about what happened (e.g. recap: Master: ”A died, B died, C was anointed”). Once the master has finished the recap, the still-living players can then start discussing among themselves to decide who to lynch. You may lie freely but under no circumstances may you show your card to others.";
const VOTING = "After a maximum of three minutes of discussion, the master stops the discussion and asks each player, starting with the one to the left of the one who died first and proceeding clockwise, who he thinks should be lynched. All players, including ghosts (i.e., those who died), in their turn vote indicating who they want to lynch. At the end of the voting, the two players with the most votes will be clued (in case of a tie, the player closest to the first dead will be chosen). The two suspected players can now take a short speech defending themselves against the charges. After the two speeches are over, the remaining alive unindicted players will vote again for the new player to be lynched among the two suspects (in this case the voting will be counterclockwise starting with the alive unindicted player who was last to vote before). At this point the day is over and the master can start a new night and so on until one faction wins.";
const VOTING_NOTE = "Note: all dead players (i.e. ghosts) for the rest of the entire game must not speak or show their role to other players.";
const VICTORY = "The master declares the game over with a villagers victory if the villagers lynch all the werewolves. Werewolves, on the other hand, are declared winners if at any point in time they are equal in number to the still-living villagers (e.g., 2 werewolves and 2 villagers, or 1 and 1): in that case the werewolves unceremoniously maul the remaining villagers! In case there are victory stealer roles in the game, they will win if their victory condition is fulfilled, and in that case the master will declare them winners any time in the game when they have completed their victory condition.";

/** The static rulebook text in English (Introduction, Aim, Preparation, Game, Victory Condition). */
export function RulesTextEn({ className }: { className?: string }) {
  return (
    <div className={cn("flex flex-col gap-8", className)}>
      <Chapter id="intro" title={<><span className="rules-illum">I</span>ntroduction to Lupus</>}>
        <p className={TEXT}>{INTRO}</p>
      </Chapter>

      <Ornament />

      <Chapter id="aim" title="Aim of the game">
        <p className={TEXT}>{AIM}</p>
      </Chapter>

      <Ornament />

      <Chapter id="preparation" title="Preparation">
        <p className={TEXT}>{PREPARATION}</p>
      </Chapter>

      <Ornament />

      <section id="game" aria-labelledby="game-title" className="scroll-mt-24">
        <Panel className="p-6 sm:p-8">
          <ChapterTitle id="game-title">Game</ChapterTitle>
          <p className={TEXT}>{GAME}</p>
          <div className="mt-6 flex flex-col gap-5">
            <SubChapter id="night" title="Night" Icon={Moon}>
              <p>{NIGHT}</p>
              <Lines head={NIGHT_WOLVES_HEAD} lines={NIGHT_WOLVES} />
              <Lines head={NIGHT_GOOD_HEAD} lines={NIGHT_GOOD} />
              <hr className="border-t-2 border-lf-brass" />
              <p>{NIGHT_NOTE}</p>
            </SubChapter>
            <SubChapter id="day" title="Day" Icon={Sun}>
              <p>{DAY}</p>
            </SubChapter>
            <SubChapter id="voting" title="Voting" Icon={Vote}>
              <p>{VOTING}</p>
              <hr className="border-t-2 border-lf-brass" />
              <p>{VOTING_NOTE}</p>
            </SubChapter>
          </div>
        </Panel>
      </section>

      <Ornament />

      <Chapter id="victory" title="Victory Condition">
        <p className={TEXT}>{VICTORY}</p>
      </Chapter>
    </div>
  );
}
