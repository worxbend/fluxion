# Testing the game by playing it

Unit tests say whether rules hold. This says whether the game is any good: play it, look, reason, improve, play again.

## Which tool for what

| Question | Tool |
|---|---|
| Does a rule hold? | JUnit, `scripts/check.sh` |
| Is it too hard, too empty, too short? | `scripts/bench.sh 31 4 "msn.haul 1 0"`: the bot plays whole contracts without a window and reports deaths, damage by cause, kills by kind, enemies in view and the longest calm. Compare the same seeds before and after. A condition may follow: `"msn.haul 1 0 cond.hunted"`. Each line also has the pace: seconds of the first ore, the first kill and every level-up, glimmer picked up of all that fell, and the lowest health |
| How does a prepared situation look? | `scripts/capture.sh --scenario NAME --screenshot FILE` |
| What happens when I do this? Is it clear, fair, fun? | `scripts/play.py step` |
| Do real keys, mouse, window and graphics card work? Is it fast? | `scripts/play.py live` |
| How does it sound together? | `RunTape` in the client tests: records a run of the bot as WAV, mixed like the game, and lists which sounds take the most room |
| Is it repeatable? Did my change alter an old session? | `scripts/play.py replay` |
| Is the harness itself in order? | `scripts/play.py selftest` |

`play.py` needs only Python and the X11 libraries. It opens a hidden desktop with `sway` and `Xwayland`, drawing on the
real graphics card; without them it falls back to `Xvfb` and software drawing (`--screen soft`). `--screen desktop` shows
the window to a person. Everything runs on 4 cores at low priority (`LODE_LIMIT`), and the game closes itself after 15
minutes without orders. Always `stop` a session you started.

## Playing

    scripts/play.py -s NAME start --scenario tier1 --seed 3
    scripts/play.py -s NAME step 180 --hold RMB,D --aim 40,20 --sheet 6
    scripts/play.py -s NAME stop

- Pick your own session name: several can run side by side.
- Time stands still between orders. 60 ticks are one second. `--stop LevelUp,PlayerHurt` ends a step early.
- `--aim` is in world px from the player's middle, y down. `--pointer` is in canvas px (480x270) for menus.
- `step 3600 --bot` lets the miner bot play on with the normal keys, on the contract of the running expedition. It ends at the
  summary or any screen it cannot handle. It is clumsy: use it to reach the late parts of a run, not to judge difficulty.
- `--sheet 6` puts six moments of the step on one picture: the way to judge movement, effects and readability.
- `map` prints the surroundings as text: `#` rock, `$` ore, `~` liquid, `!` hot, `:` gas, `,` powder, `E` enemy, `G` gate,
  `o` object. Use it to find the way.
- `state --full` prints everything. Lines starting with `PROBLEM` are always bugs.
- Starting without `--scenario` opens the title. After choosing a contract, `wait PlayScreen` sits out the loading.
- `command` skips the interface. Use it to reach a situation, never to judge whether a player can do something.
- Saves go to the session folder, never to the player's own. `start --keep` keeps them, to test a second start.

`live` runs on the clock with real key and mouse events. `workMs` is what a frame costs, graphics card included; at 60
frames a second it must stay below 16.7. On 4 shared cores at low priority it reads high, so compare before and after under
the same load, and repeat with `LODE_LIMIT=` on an idle machine before drawing conclusions. There is no sound.

Files are in `captures/play/NAME`: `shots/`, `orders.jsonl` (what replay repeats), `game.log`, `desktop.log`.

### Reference

December 2026, everything of the second round merged, no aid, seeds 141 to 144, never used before. Compare with this one.

| Contract | Won | Minutes | Level at the end | Largest causes of damage |
|---|---|---|---|---|
| first contract | 4 of 4 | 2.4 to 3.1 | 7 to 8 | melee, fire; never below 87% health |
| tier 1 boilers | 4 of 4 | 4.0 to 5.5 | 10 to 11 | melee |
| tier 1 haul | 4 of 4 | 5.0 to 8.0 | 12 to 14 | melee, fire |
| tier 2 boilers | 2 of 4 | 4.7 to 8.4 | 11 to 14 | acid, melee |
| tier 2 crucible | 4 of 4 | 4.1 to 6.1 | 10 to 12 | melee, acid |
| tier 2 haul | 4 of 4 | 4.5 to 6.7 | 11 to 13 | melee, acid |
| tier 3 boilers | 3 of 4 | 4.4 to 6.5 | 9 to 13 | melee, acid |
| tier 3 haul | 3 of 4 | 4.4 to 9.2 | 10 to 15 | melee, acid |
| tier 4 haul | 3 of 4 | 10.9 to 17.4 | 14 to 22 | fire, melee |
| queen | 0 of 4 | 3.1 to 8.5 | 9 to 15 | fire, melee |

- Tiers 1 to 3 together: 24 of 28. The goal is 60 to 90% for the bot in each; tier 1 is above it, tier 2 boilers just below.
- The queen on the same code, seeds 161 to 166 and 171 to 173: 5 of 9. With the four above that is 5 of 13, by a bot that hardly dodges.
- Conditions and other contracts, seeds 141 and 142: hunted, broken network and flooded (tier 2 haul), gassy (tier 1 haul), crucible of
  tiers 3 and 4: 2 of 2 each. Tier 4 boilers 1 of 2, the lost one after 19.5 minutes.

### Lessons from the bench

- Judge on worlds that were not used for tuning. Seeds 31 to 34 gave 4 of 4 while fresh ones gave 2 of 6.
- Look at the end of failed runs (sixth argument of `MinerBench`) before changing numbers. The wall in tier 2 was acid that
  could not drain from the bedrock of the base, not the enemies.
- After the first-minute package, seeds 921 to 924 (not used for tuning), the build before it (9eba2c6) in brackets. First contract, seconds of the
  first card 9 to 12 (13 to 21), first kill 19 to 35 (38 to 47), second card 20 to 29 (53 to 86); wins 4 (4). Hauls: tier 2 4 (3),
  tier 3 3 (4), tier 4 4 (2). In tier 1 the bot is never below 82% health there: that tier is soft for whoever knows the game.
- In a unit test ore and kills can bring a level, and a run with open cards stands still: `Cave` and `Stage` skip the cards.
- After themed waves, the siege in three acts, overclocks and commissions, seeds 101 to 104, old game in brackets: first
  contract 4 (3); tier 1 boilers 4 (4), haul 3 (4); tier 2 boilers 3 (2), crucible 4 (4), haul 3 (4); tier 3 boilers 3 (2),
  haul 2 (2); tier 4 haul 1 (1), queen 0 (0). In all 27 of 40 against 26.
- Every condition, seeds 101 to 103, tier 2 haul (gassy: tier 1; broken network: tiers 2 and 3): 21 of 21. This shows that
  none locks a run, not that they are balanced.
- After chains, cleared veins, tasks, feats, changed layers, overtime and the Glutton, seeds 121 to 124, no aid: every
  contract of tiers 1 to 3 won 4 of 4 except haul 3 (3 of 4), tier 4 haul 4, queen 2. That is 27 of 28 below tier 4, so
  health and damage of tiers 2 to 4 went up (`Swarm.TIER_HEALTH`, `TIER_DAMAGE`). Afterwards on fresh seeds 131 to 134:
  tier 2 boilers 2, crucible 3, haul 4; tier 3 boilers 2, haul 3; tier 4 haul 4. The queen was not run again.
- The late game (queen 4800 health, vents 7 s every 22 s, half a swarm around her; themes in every wave from tier 2; acid that
  dries sooner), no aid. Queen, seeds 161 to 166: 3 of 6, she died in 4, 4 to 12 minutes; the rules before it with
  the same bot 2 of 6, 7 to 29 minutes. Most damage is still fire and touch. Tier 2 boilers 3 of 3 and tier 3 haul 3 of 3
  (seeds 161 to 163, 5 to 10 minutes); acid was still 40 to 60% of the little damage in those boilers (about 150 a run).
- Look at the world before blaming the numbers. Queen runs of 25 to 30 minutes were the bot, waiting 110 px away with rock in
  between while she healed, and the queen, held by a splinter of obsidian. With only the numbers changed seeds 161 to 163
  gave 0 of 3 after 23 to 26 minutes; with both mended 2 of 3 after 9 to 12. Queen results from before are not comparable.
- A bot run that never ends is usually the bot out of the besieged base, where the charge stands still, or a hand of
  cards nobody takes. `Miner.pickCards` hears every hand; use it for every new scripted run.
- An older reference, December 2026, seeds 81 to 84 (not used for tuning), no aid, wins of 4: first contract 4; tier 1 boilers 3,
  haul 2; tier 2 boilers 4, crucible 4, haul 3; tier 3 boilers 3, haul 2; tier 4 haul 1, queen 0. The bot hardly dodges,
  wades through fire and stands inside the queen, so tier 4 needs a judgement by a person. Four worlds are few: a
  difference of one win means nothing.

## The improvement loop

1. **Ask one question**, for example: can a new player find the first ore vein within a minute?
2. **Play it** through the normal keys, at least three seeds. Write down ticks, health, loot, and what you saw.
3. **Judge** pictures and numbers against game-design.md and `docs/design/mock-scene.png`:
   - Can I tell player, enemies, loot, danger and way out apart within a second?
   - Did my action have a visible effect at once?
   - When I got hurt, could I see why, and could I have avoided it?
   - Is there always a next goal, and a real choice?
   - Was there a stretch of more than 20 seconds with nothing to decide?
4. **Name the cause** before changing anything, and change one thing.
5. **Repeat the same session** (`replay` for refactorings, the same steps by hand for changes in play) and compare.
6. Keep the change only if the numbers or pictures got better. Turn every bug into a unit test or scenario.

State plainly what a picture cannot tell: how it feels in the hand, and how it sounds, needs a person.

## Orders on the socket

`--control SOCKET` makes the game read one JSON object per line and answer with one line: `state`, `map` (columns, rows,
step), `step` (ticks, hold, aim, pointer, wheel, stop, every, prefix), `wait` (screen, seconds), `shot` (path), `command`
(name, args), `live` (seconds), `quit`. The socket is a private file; nothing listens on the network, and a normal start
has none of this. Code: `desktop` classes `ControlApp`, `ControlServer`, `Orders`, `Inspector`.

A new screen that plays a run overrides `Screen.run`, `worldLeft` and `worldTop`, and passes drained events to
`Navigator.report`.
