// English dictionary: the source of truth for message keys (MessageKey = keyof typeof en).
// Each area owns its file in ./areas; add keys only in your area.
import * as auth from "./areas/auth";
import * as common from "./areas/common";
import * as game from "./areas/game";
import * as habitant from "./areas/habitant";
import * as home from "./areas/home";
import * as newGame from "./areas/newGame";
import * as rules from "./areas/rules";
import * as shell from "./areas/shell";

export const en = {
  ...common.en,
  ...shell.en,
  ...auth.en,
  ...home.en,
  ...rules.en,
  ...habitant.en,
  ...newGame.en,
  ...game.en,
} as const;
