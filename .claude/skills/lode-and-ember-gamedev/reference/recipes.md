# Recipes for new content

Paths are below `src/main/java/io/worxbend/lodeember` of the named module. Checked against the code at commit 5d72661;
if a name is gone, search for a sibling id, for example `grep -rn '"wpn.mortar"' core client --include='*.java'`. That
search is the surest list of all places an id is known.

## Weapon

1. `core/player/Weapons.java`: one `add` row. `forge(level, cost)` makes it a recipe; the Forge screen lists the table by itself.
2. `core/player/Firing.java`: a case in `shoot`, which throws for unknown ids. Projectiles go through `launch` or
   `ctx.projectiles().fire`, lines through an event `GameEvent.Beam`, streams of material through `ctx.debris()`.
   Use the field `damage`, which has the stats applied. Give it an effect on material: that is what tells weapons apart.
3. Magazine, reload and rate need nothing; `Arsenal` does them.
4. `client/sprite/SpriteTables.java`: a grid with the same id (in the hand). `client/sprite/IconTables.java`: a 16 x 16
   icon in `MENU`, unlike all others. A new `shot.*` needs a sprite, unless it is drawn as a tracer (`IdsTest`).
5. `client/audio/SoundTable.java`: its sound. A held beam needs a loop in `RunAudio.beam`.
6. A new beam id must be known in `Actors` or `Effects` and in the set inside `IdsTest.everyEffectIsDrawn`.
7. `core/scenario/PlayerScenarios.java`: a scene. Tests: `ArsenalTest`, `PlayerScenesTest.everyWeaponChangesTheGround`.
8. `core/scenario/Miner.java` uses only weapons it knows how to use; `PlayScenarios.profile` sets what it carries. Without
   this the bench says nothing about the weapon.
9. `ContentTest` count, `game-design.md` 11.

## Level-up card

1. `core/meta/Upgrades.java`: one `card` row. Percentages of one stat add up before they multiply; `Bonus.set` replaces the base.
2. New number: append to `core/api/Stat.java`, read it with `ctx.stats().get(Stat.X)` at the place of use. Never cache it,
   a card can arrive at any tick. If a building changes it too, name it in `Texts.STATS`.
3. New rule: `ctx.stats().rank("up.x") > 0` in the owning system; rules around kills and flight sit in `core/player/Perks.java`.
   Effects at the moment of picking go into `LevelSystem.pick`.
4. Icon in `IconTables.MENU`. The text on the card must fit a card 97 px wide in large text: look at `ui-levelup`.
5. `Miner.CARDS` orders what the bot prefers. Cards missing there are taken only by default.
6. `LevelSystem.deal` filters by rank only. If the card needs an item, extend the filter there, with a test.
7. `ContentTest` count (25 includes the filler), `game-design.md` 13.

## Enemy

1. `core/enemy/EnemyTypes.java`: row with health, speed, damage, cost, size, first minute, weights for four tiers.
   Take the weight from a neighbour so that each tier still sums to 100.
2. A class beside the others. `Walker` for ground, `Climber` for walls, `Enemy` for the rest. `Cindertick` is the shortest
   full example: tell (`fuse`), counterplay (wet makes it a dud), effect on material (fire).
3. `core/enemy/Swarm.java`: the switch in `spawn` and, unless it walks, `modeOf`.
4. `show("name")` picks the animation. Every name needs frames: grid in `SpriteTables`, a method in `SpriteBook`; add it to
   `FACING_LEFT` if drawn that way. The hostile pink (`V`) is for enemy eyes only.
5. Add file name and id to the map in `IdsTest.everyEnemyAnimationIsDrawn`, or its animations are not checked.
6. `client/audio/RunAudio.java`: `deathOf` (default is the skitterling's), `ARMORED` if it has a plate, a caption in `cue` for the tell.
7. `client/screen/HandbookScreen.java`: one line under creatures that says the counterplay.
8. `EnemyScenarios` scene, `BehaviourTest` for tell and counterplay, `SwarmBench` for cost with 60 of them.
9. `ContentTest` count, `game-design.md` 8 and 10.

## Contract

1. `core/meta/ContractTypes.java`: definition, tiers, amounts, reward and `seals` if special.
2. `core/run/XContract.java` implements `Contract`; add it to the switch in `MissionSystem`. `progress01` must grow
   smoothly, because the warning comes at 80%. Counters that decide the future go into `hiddenState`.
3. `core/meta/ContractBoard.java`: `special` and `spec`. The board is a pure function of the profile.
4. World: `Plan.mission` for rooms, `Veins` for guaranteed ore, `Place.Type` (append) for spots. Promise in
   `WorldChecks`, tried over many seeds with `SeedSweep`.
5. `client/screen/ContractCard.java`, `objective`: one sentence. Icon in `IconTables.MENU`. Markers via `markers`.
6. `PlayScenarios.contract`, a routine in `Miner`, rows in `WholeRunTest` and `MonkeyTest`. If the bot cannot finish it,
   nothing proves it can be finished.
7. A way out if its things are destroyed or used up: `game-design.md` 16. Then sections 7 and `ContentTest`.

A variation of an existing contract (a modifier on `RunSpec`) is cheaper than a new one and multiplies all four.
`RunSpec` is a record used in many tests: add a `with` method and keep the old constructor working.

## Screen

1. Extend `client/screen/UiScreen.java`. `layout(w, h)` runs every tick and lists the buttons again; focus stays with the
   id, so ids must be stable. `paint` draws panels, `back` handles Escape, `overlay()` true keeps the one below visible.
2. Use `Buttons` for everything that can be chosen: it gives keyboard, mouse, scrolling, hold-to-confirm and focus.
3. Lay out from `w` and `h`: 480 x 270 normally, 320 x 180 with large text. `w < 400` means compact.
4. Open with `services.screens().push`, close with `close()`. The key that opened it is spent for that tick.
5. `client/screen/UiScenarios.java`: an entry in the registration and in the `open` switch, so it can be captured.
6. Every text must have letters in `PixelFont` (`LettersTest` reads the sources). Key names: `Rich` with `{ACTION}`.
7. A screen that plays a run also overrides `run`, `worldLeft`, `worldTop` and calls `Navigator.report` (docs/testing.md).

## Setting

1. A public field with its default in `client/app/Settings.java`. It is saved by name.
2. `SettingsFile.set` accepts only: boolean, float from 0 to 1, int from 0 to 4, `Settings.Press`. Anything else is
   written but **ignored when read**. Extend it for other kinds and test in `SettingsFileTest`.
3. A row in `client/screen/SettingsScreen.java`: `toggle`, `percent`, `choice` or `press`.
4. Read it at the place of use on every tick. If it changes the rules of a run (assist options), it must not be read in
   core: put it into the setup of the run, so that replays and hashes stay honest.

## Key

`client/input/Action.java` with a title, a default in `Bindings`, and either a bit in `core/api/PlayerInput.java` (held
things) or a `Command` (one decision). `BindingsTest` fails on clashes. Menu actions may share keys with the game.

## Sound

1. `client/audio/SoundTable.java`: `once(id, priority, variants, peak, recipe)` or `loop(...)`. Frequent sounds: 3 variants,
   peak 0.35 to 0.5. Priorities: 0 warnings and pain, 1 blasts, 2 fight, 3 rest.
2. Play it with a cue from core, or map an event in `RunAudio.event`. Cues ending in `_loop` sound as long as they repeat.
3. `SoundTableTest` checks level, clipping, end and loops. `SoundSheet FOLDER` writes every sound as WAV with numbers,
   `RunTape` a whole run; both are `main` classes in the client tests.
4. A sound that warns gets a caption in `RunAudio.cue` (`captions.say`).

## Scenario

Name, one line, then `with` methods: `Scenario.named(...).withWorld(new Arena()).withSetup(...).withScript(...)`. `Arena`
is a small hand-made world that starts in milliseconds; the default is a full mountain that takes seconds. Scripts may
look only at the tick and the `RunView`.
