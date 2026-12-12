import { Moon, Sun, Vote } from "lucide-react";
import { Ornament, Panel } from "@/components/lupus";
import { cn } from "@/lib/utils";
import { Chapter, ChapterTitle, Lines, SubChapter, TEXT } from "./RulesParts";

// Traduzione italiana del regolamento: stessa struttura e stesse sezioni di RulesTextEn.
const INTRO = "Nell'isolato villaggio di Fabula, alcune persone diventano lupi mannari di notte. Attaccano un innocente per soddisfare i propri istinti. Durante il giorno, i superstiti discutono sul da farsi. Al termine della discussione, mandano al rogo uno di loro. Chi sopravviverà al massacro?";
const AIM = "Nel gioco ci sono due fazioni: i Lupi e i Contadini. Lo scopo della fazione dei Lupi è eliminare tutti i contadini. Al contrario, lo scopo della fazione dei Contadini è mandare al rogo tutti i lupi.";
const PREPARATION = "Prima dell'inizio della partita, un giocatore viene scelto come master (moderatore). Egli non appartiene ad alcuna fazione e si limita a gestire la partita, tenendo traccia di tutto ciò che accadrà. Gli altri giocatori interpretano il ruolo assegnato dalla propria carta e guardano la propria carta in segreto.";
const GAME = "La partita si divide in due fasi: notte e giorno. Di notte, ogni ruolo con un effetto che si risolve in questa fase viene chiamato dal master per compiere la relativa azione descritta sulla carta del ruolo. Una volta che il master ha chiamato tutti i ruoli con effetto notturno, la notte termina e inizia la fase di giorno. Di giorno, le persone discutono e votano per mandare al rogo qualcuno, si spera un lupo o un membro della fazione dei lupi.";
const NIGHT = "Il moderatore dichiara l'inizio della notte (”è notte, tutti chiudete gli occhi”). Tutti i giocatori chiudono quindi gli occhi, cercando di non fare alcun rumore per tutta la durata di questa fase. Il master inizia poi a chiamare ciascun ruolo con effetto:";
const NIGHT_WOLVES_HEAD = "Esempio di chiamata dei lupi:";
const NIGHT_WOLVES = [
  "Master: ”I lupi aprono gli occhi e scelgono chi andare ad assalire.”",
  "I lupi concordano in silenzio e indicano la preda",
  "Master: ”Decidete chi mandare tra voi ad assalire la preda scelta”",
  "I lupi indicano chi tra loro andrà",
  "Master: ”I lupi chiudono gli occhi.”",
];
const NIGHT_GOOD_HEAD = "Esempio di chiamata di un ruolo buono (es.: Veggente):";
const NIGHT_GOOD = [
  "Master: ”Veggente apri gli occhi e scegli chi indagare”",
  "Il veggente indica il giocatore che vuole indagare",
  "Il master annuisce per dire se il giocatore ha un ruolo cattivo o buono",
  "Master: ”Il veggente chiude gli occhi.”",
];
const NIGHT_NOTE = "Nota: questa fase va svolta anche se il ruolo chiamato è già morto, per non dare indizi agli altri. Una volta che il master ha chiamato tutti i ruoli con effetto notturno, la notte è finita.";
const DAY = "Il master dichiara ora l'inizio del giorno (”è giorno, tutti aprite gli occhi”). Il master fa poi un riepilogo di ciò che è successo durante la notte passata, elencando chi è morto (se qualcuno è morto), chi è stato unto, ecc., senza dare informazioni esplicite su ciò che è accaduto (ad esempio, riepilogo: Master: ”A è morto, B è morto, C è stato unto”). Una volta terminato il riepilogo, i giocatori ancora in vita possono iniziare a discutere tra loro per decidere chi mandare al rogo. Puoi mentire liberamente, ma in nessun caso puoi mostrare la tua carta agli altri.";
const VOTING = "Dopo un massimo di tre minuti di discussione, il master interrompe la discussione e chiede a ciascun giocatore, partendo da quello alla sinistra del primo morto e procedendo in senso orario, chi ritiene debba essere mandato al rogo. Tutti i giocatori, compresi i fantasmi (cioè coloro che sono morti), a turno votano indicando chi vogliono mandare al rogo. Al termine della votazione, i due giocatori con più voti sono accusati (in caso di parità, viene scelto il giocatore più vicino al primo morto). I due giocatori sospettati possono ora tenere un breve discorso per difendersi dalle accuse. Terminati i due discorsi, i giocatori vivi non accusati votano di nuovo per il nuovo giocatore da mandare al rogo tra i due sospettati (in questo caso la votazione, detta ballottaggio, procede in senso antiorario, a partire dal giocatore vivo non accusato che ha votato per ultimo in precedenza). A questo punto il giorno è finito e il master può iniziare una nuova notte, e così via, finché una fazione non vince.";
const VOTING_NOTE = "Nota: per il resto dell'intera partita, tutti i giocatori morti (cioè i fantasmi) non devono parlare né mostrare il proprio ruolo agli altri giocatori.";
const VICTORY = "Il master dichiara la partita conclusa con la vittoria dei contadini se i contadini mandano al rogo tutti i lupi. I lupi, invece, sono dichiarati vincitori se in un qualsiasi momento sono pari in numero ai contadini ancora in vita (ad esempio, 2 lupi e 2 contadini, oppure 1 e 1): in quel caso i lupi sbranano senza cerimonie i contadini rimasti! Se nella partita ci sono ruoli ladri di vittoria, questi vincono se la loro condizione di vittoria è soddisfatta, e in tal caso il master li dichiara vincitori in qualsiasi momento della partita in cui avranno completato la loro condizione di vittoria.";

/** The static rulebook text in Italian (same structure as RulesTextEn). */
export function RulesTextIt({ className }: { className?: string }) {
  return (
    <div className={cn("flex flex-col gap-8", className)}>
      <Chapter id="intro" title={<><span className="rules-illum">I</span>ntroduzione a Lupus</>}>
        <p className={TEXT}>{INTRO}</p>
      </Chapter>

      <Ornament />

      <Chapter id="aim" title="Scopo del gioco">
        <p className={TEXT}>{AIM}</p>
      </Chapter>

      <Ornament />

      <Chapter id="preparation" title="Preparazione">
        <p className={TEXT}>{PREPARATION}</p>
      </Chapter>

      <Ornament />

      <section id="game" aria-labelledby="game-title" className="scroll-mt-24">
        <Panel className="p-6 sm:p-8">
          <ChapterTitle id="game-title">Partita</ChapterTitle>
          <p className={TEXT}>{GAME}</p>
          <div className="mt-6 flex flex-col gap-5">
            <SubChapter id="night" title="Notte" Icon={Moon}>
              <p>{NIGHT}</p>
              <Lines head={NIGHT_WOLVES_HEAD} lines={NIGHT_WOLVES} />
              <Lines head={NIGHT_GOOD_HEAD} lines={NIGHT_GOOD} />
              <hr className="border-t-2 border-lf-brass" />
              <p>{NIGHT_NOTE}</p>
            </SubChapter>
            <SubChapter id="day" title="Giorno" Icon={Sun}>
              <p>{DAY}</p>
            </SubChapter>
            <SubChapter id="voting" title="Votazione" Icon={Vote}>
              <p>{VOTING}</p>
              <hr className="border-t-2 border-lf-brass" />
              <p>{VOTING_NOTE}</p>
            </SubChapter>
          </div>
        </Panel>
      </section>

      <Ornament />

      <Chapter id="victory" title="Condizione di vittoria">
        <p className={TEXT}>{VICTORY}</p>
      </Chapter>
    </div>
  );
}
