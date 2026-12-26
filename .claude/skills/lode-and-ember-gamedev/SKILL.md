---
name: lode-and-ember-gamedev
description: Review, extend, balance and playtest Lode & Ember, the Java 25 / libGDX mining roguelite in this repository. Use when adding or changing a weapon, tool, structure, level-up card, enemy, contract, screen, hint, setting, sound or sprite; when judging gameplay, difficulty, UX, readability or accessibility; when a change touches the simulation, determinism or frame time; or when asked to play, bench or capture the game.
---

# Working on Lode & Ember

Side-view pixel mining, a cell simulation, swarms, a base to upgrade. The player digs down, takes ore, banks it, wakes
the Deep by finishing the contract, outruns lava and holds the base.

| Need | Read |
|---|---|
| Play, measure, the improvement loop | `docs/testing.md` (first, always) |
| Rules and every number | `docs/design/game-design.md` |
| Simulation, threads, formats, budgets | `docs/design/engine.md` |
| Colour language, HUD rectangles, sound recipes | `docs/design/art-audio.md` |
| Which package holds what, entry points | `docs/design/modules.md` |
| File-by-file steps for new content | [reference/recipes.md](reference/recipes.md) |
| Known weak spots, measured, with ideas | [reference/opportunities.md](reference/opportunities.md) |
| What is known from other games and guidelines | [reference/research.md](reference/research.md) |

## Pillars: a change should serve at least one and hurt none

1. **Every ore is a small physics puzzle with a greedy answer.** Safe always works, clever pays more, careless costs.
2. **Greed against the clock.** The bag, the bank, the side job and the surge timer make "one more vein" a real decision.
3. **The player causes the disaster** and could have seen it coming. No death without a warning that was visible.
4. **The base is a place** that visibly grows, and progress is felt inside the same run.

Settled by the user, do not reopen: Linux only, new world each expedition, only base, gear and banked ore persist, death
loses carried loot only, manual aim, balanced difficulty, proper onboarding, MIT.

## Where things live

`P` = `src/main/java/io/worxbend/lodeember`.

| Area | Path |
|---|---|
| Contracts between systems: views, events, stats, commands | `core/P/core/api` |
| Order of one tick | `core/P/core/run/Expedition.java`, `tick` |
| Cells, materials, reactions | `core/P/core/cell`, digging and blasts in `core/P/core/phys` |
| World generation | `core/P/core/gen` |
| Player, weapons, tools, perks | `core/P/core/player`, shots and status in `core/P/core/combat` |
| Structures | `core/P/core/build` |
| Enemies, boss, director | `core/P/core/enemy` |
| Contracts, levels, loot, gates, tide, siege | `core/P/core/run` |
| Content tables, saves, contract board | `core/P/core/meta` |
| Scenarios and the bot (`Miner`) | `core/P/core/scenario` |
| Screens, HUD, hints, guide, handbook | `client/P/client/screen` |
| Sprites and icons as text grids | `client/P/client/sprite` |
| Drawing, light, effects | `client/P/client/render` |
| Sound recipes, mixing, captions, music | `client/P/client/audio` |
| Settings, screen stack | `client/P/client/app`, keys in `client/P/client/input` |
| Window, `--control` socket, captures | `desktop/P/desktop` |

Content sits in `Registry` tables keyed by stable string ids (`wpn.` `tool.` `str.` `up.` `enm.` `msn.` `bld.` `res.`
`sfx.` `vfx.` `msg.` `hint.`). **Never rename an id that a save can hold.**

## Adding content, in short

Full steps and gotchas: [reference/recipes.md](reference/recipes.md). Many missing steps fail a test or throw;
those in bold go unnoticed.

| Add | Table | Behaviour | Also |
|---|---|---|---|
| Weapon | `Weapons` | `Firing.shoot` switch | sprite grid and icon, sound, **bot use** |
| Tool | `Tools` | `Prospector`, `Satchel`, `Siphon` | icon, HUD slot, `Base` for crafting |
| Structure | `StructureTypes` | `Machines` switch | `MachineArt`, icon |
| Level-up card | `Upgrades` | `Bonus` on a `Stat`, or `stats().rank(id)` | icon, **`Miner.CARDS`** |
| Enemy | `EnemyTypes` | class in `core.enemy`, `Swarm.spawn` and `modeOf` | sprites per animation, `IdsTest` map, **`HandbookScreen`**, **`RunAudio.deathOf`** |
| Contract | `ContractTypes` | `Contract` class, `MissionSystem` | `ContractBoard`, `Plan`, `Veins`, `ContractCard`, `Miner`, bench scenario |
| Feat | `Feats` | a record counted in `FeatTracker` | `ContentTest`, `game-design.md` 20 |
| Short task | `TaskTypes` | counted in `Tasks`, `Tasks.fits` | `game-design.md` 20 |
| Screen | - | extends `UiScreen` | `UiScenarios` entry, for captures |
| Setting | field in `Settings` | read it where used, never cache it | row in `SettingsScreen`; **value limits in `SettingsFile.set`** |
| Sound | `SoundTable` line | `events().cue("sfx.x", x, y)` | caption in `RunAudio.cue` if it warns |
| Notice | `Texts.MESSAGES` | `run.notice("msg.x")` | `Notices.rank`: a warning must not be taken for praise, praise (`msg.joy.`) may be dropped |
| Building or price | `Buildings` | `Purchases.building` is the one rule for the base and the summary | - |
| Hint | `Hints` | condition and done-condition | under 60 characters, one at a time |

`ContentTest.countsMatchTheDesign` pins the size of every table: raise the count and add the row to `game-design.md` in
the same commit. `ContentTest.spawnWeightsAddUpToAHundred` wants each tier's weights to sum to 100.

## Rules that must hold

**Determinism (core).** Same seed and inputs give the same `Expedition.hash()` on any number of threads.
- No clock, no `java.util.Random`, no `Math.random`; `StrictMath` for `sin`, `cos`, `atan2`, `hypot`. `ArchitectureTest` checks.
- One stream per purpose: `ctx.rng("name")`. A draw added to an existing stream changes every later result of it.
- No iteration over `HashMap` or `HashSet` that reaches the simulation. No statics that change.
- Hidden state that decides the future goes into a `hiddenState()` that `hash()` includes.
- Core never knows the client. The client only sends `PlayerInput` and `Command`, and reads views and drained events.
- Effects, particles, shake and hit-stop never change the run (`EffectsTest.effectsRepeatAndLeaveTheRunAlone`).
- Dev loop: a refactoring must keep `scripts/play.py replay` identical; a change of rules will not, and that is fine.

**Performance.** 60 Hz, 16.7 ms a frame. Budgets: cells 4 ms, actors and blasts 2, light 1.5, drawing 2 (`engine.md` 15).
- No allocation per cell or per pixel. Per enemy or per event is acceptable; at most 60 enemies live.
- No scan of the whole world (12.7 million cells) in a tick: use `SimWindow`, chunks or a small box, or spread it over ticks.
- Compare `workMs` with `scripts/play.py live 8` before and after, under the same load, in `tier2` and `swarm`.

**This machine.** Run Gradle as `taskset -c 0-3 nice -n 19 ./gradlew TASK --max-workers=2 </dev/null`. The scripts limit
themselves. Stop only sessions you started. Never open a run on the user's saves: `play.py` has its own folder.

**Code.** Java 25, no new libraries, no downloaded assets, warnings are errors. Comments say why. Match the tone of the
code around you. Text in the game: sentence case, plain words, keys as `{ACTION}` so rebinding is respected.

## The loop

1. One question, for example "can a new player tell why they died?". Write down how you will know.
2. Baseline (last reference: the table in `docs/testing.md`): `scripts/bench.sh 201 4 "msn.first 1 0" "msn.haul 2 0"`, or a played session with sheets.
3. Change one thing, with a unit test or a scenario.
4. Targeted test: `./gradlew :core:test --tests '*ArsenalTest'` (or `:client:test`), limited as above.
5. Look: `scripts/capture.sh --scenario NAME --frames 120 --screenshot captures/x.png`, or
   `scripts/play.py -s ME step 180 --hold RMB,D --aim 40,20 --sheet 6`. Open the picture. Then the same steps again.
6. Same seeds again, then fresh seeds that nobody tuned on. Keep the change only if it got better.
7. `scripts/check.sh` once before the last commit. Update the design document in the same commit.

Reading a bench line: `longest calm` over 30 s is empty; `busy` 50 to 85% before the siege is healthy; the braces at the
end list damage by cause. Four worlds are few: a difference of one win means nothing. The bot goes straight for the goal,
hardly dodges and knows only some weapons, so it says "too hard for the bot", never "fun".

To hear a mix without ears (build `:client:testClasses` and `:desktop:installDist` first), this lists the loudest sounds
of one minute and samples over full scale:
`java -cp 'client/build/classes/java/test:desktop/build/install/lode-and-ember/lib/*' io.worxbend.lodeember.client.audio.RunTape OUT.wav play_first 201 1`

## Review checklists

Mark each: pass, fail with evidence (file and line, picture, bench line), or not checked. "Looks fine" is not evidence.

### UX and readability
- [ ] In a sheet of 6 moments, player, enemies, loot, danger and way out are each found within a second.
- [ ] Enemy body against the rock behind it: contrast 3:1 or more, measured on a capture in all four biomes
      (`magick shot.png -crop WxH+X+Y txt:-`, then WCAG luminance). Also check a greyscale copy.
- [ ] Colour keeps its meaning (`art-audio.md` 1): pink eyes are hostile, teal is help, orange is heat or value.
- [ ] The centre 280 x 180 px holds only the reticle, hint line and numbers. At most one hint and two edge arrows at once.
- [ ] Every action has visible or audible response on the next tick; refused actions say why.
- [ ] Each hint shows while it can be followed and goes when it no longer applies. One word means one thing everywhere.
- [ ] Works with keyboard alone, with the mouse alone in menus, and at large text (320 x 180 layout): capture both.
- [ ] A purchase shows before and after. Anything that loses loot says exactly what is lost first.

### Gameplay
- [ ] There is a real decision at least every 20 s. Name three from the session.
- [ ] The new thing changes what the player does, not only a number.
- [ ] It touches the material simulation, or there is a reason it does not.
- [ ] Every enemy attack above 10 damage has a tell of 0.4 s or more, and an answer the player owns at that tier.
- [ ] Every death can be explained from the last 3 s of pictures. Off-screen threats are announced.
- [ ] No soft-lock: check it against the table in `game-design.md` 16.
- [ ] First run: moved, dug, collected, banked and bought something within 4 minutes, without the handbook.

### Balance

Targets are ours, to be corrected by what players say.

- [ ] Same seeds before and after, then 4 fresh ones. First contract: the bot wins 4 of 4 without aid.
- [ ] No single cause makes more than 60% of the damage over all seeds of a contract.
- [ ] First card within 90 s; later ones 20 to 60 s apart in action; no build is finished before the siege.
- [ ] Each card is picked for a reason in some build. A card that does nothing with the present gear is not offered.
- [ ] A new weapon stays within 25% of its peers in damage per second with reloads, or pays for it in reach or effect.
- [ ] Prices fit the income table (`game-design.md` 6): a fresh building every 1 to 3 runs early.

### Code
- [ ] Determinism and performance rules above. New hidden state is hashed.
- [ ] Numbers live in tables or named constants, not in the middle of rules; the design document agrees.
- [ ] A test proves the rule, not the number. Slow ones carry `@Tag("slow")`; full worlds take `@ResourceLock("big-world")`.
- [ ] New field in `Profile`: `ProfileCodec` reads old saves without it, and `FileSaveStoreTest` shows that.
- [ ] No special case where a registry field would do; no unused event or stat.

### Accessibility
- [ ] Text contrast 4.5:1 on its panel (3:1 if disabled); body text at least 18 px high at 1080p.
- [ ] Nothing told by colour alone or by sound alone; warnings have a caption with a direction.
- [ ] No flash of 20% of the screen more than 3 times a second. "Fewer flashes" and "Less motion" are obeyed.
- [ ] Every action can be rebound; holds have a toggle; no repeated tapping is needed.
- [ ] A new setting takes effect at once, survives a restart, and says in plain words what it does.

## Reporting

Say what was measured (seeds, counts), what was only looked at, what failed, what was not checked. A person must judge
how it feels in the hand and how it sounds.
