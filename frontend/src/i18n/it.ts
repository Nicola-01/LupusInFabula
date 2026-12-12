import type { MessageKey } from "./translate";
import * as auth from "./areas/auth";
import * as common from "./areas/common";
import * as game from "./areas/game";
import * as habitant from "./areas/habitant";
import * as home from "./areas/home";
import * as newGame from "./areas/newGame";
import * as rules from "./areas/rules";
import * as shell from "./areas/shell";

// Italian dictionary: Record type makes tsc fail if a key of en is missing.
export const it: Record<MessageKey, string> = {
  ...common.it,
  ...shell.it,
  ...auth.it,
  ...home.it,
  ...rules.it,
  ...habitant.it,
  ...newGame.it,
  ...game.it,
};
