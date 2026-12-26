# Weak spots and ideas

State of commit 5d72661, December 2026. **Check each against the code before acting; delete what is done.** "Read" means
seen in the code, "measured" means a run, "idea" is a judgement.

Measured for this file: `scripts/bench.sh 201 2 "msn.first 1 0" "msn.haul 2 0" "msn.boilers 3 0"`, the bot without aid:

| Contract | Won | Minutes | Level at end | Longest calm, s | Largest cause of damage |
|---|---|---|---|---|---|
| first, tier 1 | 2 of 2 | 3.8, 2.6 | 5, 4 | 36, 29 | fire, melee |
| haul, tier 2 | 2 of 2 | 6.0, 5.2 | 7, 7 | 30, 32 | melee |
| boilers, tier 3 | 0 of 2, both lost in the siege | 9.6, 6.7 | 12, 8 | 26, 10 | melee (70%), acid |

Two seeds each: enough to raise questions, not to tune by.

## Builds

- **Cards ignore the gear** (read). `LevelSystem.deal` filters by rank only, although `game-design.md` 13 says cards can
  depend on an item. Foreman is offered to a player who cannot build, Demolitionist to one
  with neither mortar nor satchel, where it does nothing.
- **A reroll may show the same cards** (read): `reroll` deals from the full pool. There is no way to skip or banish.
- **No synergies between cards and weapons** (read). 24 cards, mostly single stats; none changes how a weapon works.
  Ideas: an "overclock" card per weapon offered once it has been used for some kills; pairs that complete each other
  (Conductor and wet enemies, Cold Snap and shattering); tags on cards, so that a build steers later offers.
- **Picks are frequent now** (measured, seeds 121 to 134): level 9 on the first contract, 10 to 15 on later ones, since chains,
  veins, tasks and first kills pay glimmer. Any new source of glimmer needs a look at the strength of the enemies again.
  Before, it was 4 to 12 levels a run, while the design expects 15 in 15 minutes. With 45 ranks
  in the pool a build rarely forms. A strong early pick matters more here than in a game with fifty choices.
- The card screen shows neither the build so far nor the totals after the pick (read, `LevelUpScreen`).

## Fairness

- **A loss does not say what killed you** (read). `PlayerDied` has no cause, `SummaryScreen.advice` speaks only about banking.
  Keep the last few hurts by kind and source, and show "Killed by: a cindertick's blast" with one line of counterplay.
- **Being hit has no direction** (read). `PlayerHurt` carries amount and kind; nothing points to where it came from.
  Idea: a short arc at the edge of the picture, with a place added to the event.
- Warnings for things off screen exist as sounds, and as captions that are off by default. A borer about to lunge or a
  lit fuse beside the picture deserves a mark for everybody.
- Death by one's own fire, blast or acid is the main complaint about Noita. Show the reach of the own blast on the
  reticle, and tell own from foreign damage on the summary.

## Reading the picture

- **Skitterlings sink into the Tar Hollows** (measured on one capture, seed 205): body `#5D4069` against near rock
  `#3C3029` is 1.45:1, against lamp-lit rock `#554431` 1.06:1. The pink eye is about two pixels. The outline that
  solves it is an option and off. Idea: a dark rim plus a lit upper edge by default, or a stronger glow on enemies near rock.
- Tar Hollows is brown on brown, with loud strata lines on solid rock that compete with creatures. Lower that contrast first.
- Hints linger 4 s after their reason (read, `Hints.LINGER`), so a falling player reads about a gate already out of sight.
  Scenario profiles have no hints done, so a tier 3 scene teaches walking: judge hints on a real first run.
- **"Surge" means two things** (read): the 25 s wave of each cycle, and the phase after the objective. New players meet
  both words in the same panel. Rename one, for example "Wave in 0:42".
- Rare (brass) and epic (ember) frames look nearly alike; corners and the word help. Let the whole card differ.

## Pace and content

- **Late content comes too late** (measured for the bot, which hurries): rimebacks and magmaws from minute 5, elites
  at minutes 4, 8 and 12, while contracts of the first two tiers end after 3 to 6 minutes. People will be slower; measure
  with a person, or tie elites to progress as well as to time.
- Calm of 30 s and more happens on the way down. Put decisions there: caches with a trade, side rooms, a visible vein beside
  the route, small events.
- At tier 1 the board has only quotas and boilers (read, `ContractBoard`). Modifiers on a
  contract (more methane, brittle rock, double pay without gates) are cheap variety.
- Idea: goals beyond the next building. Milestones that unlock something and are announced on the summary ("3 more seals: Hearth 2") give a reason for the next run.

## Settings and platforms

- No gamepad (read). libGDX needs an extra library for it, which the rules exclude for now: say so openly, or solve it with
  what LWJGL's GLFW already offers.
- No assist options: no game speed, no damage taken, no slower tide. Difficulty is only the tier and Hazard. Two or three
  gentle sliders, set per run and shown on the summary, open the game to more people.
- No high-contrast mode; text grows by 1.5, guidelines ask for 2. Captions are off by default and not asked about at first start.

## Do not "fix"

- Fuel that never strands, free platforms, the vein guard and cranking look redundant. They are the soft-lock rules.
- Drilling blastspar dry explodes on purpose. Tell it better, do not remove it.
- The bot loses sieges at tier 3 partly because it hardly dodges. A person must judge them before they are weakened.
