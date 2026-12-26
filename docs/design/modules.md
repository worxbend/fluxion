# Lode & Ember: Workstreams

Seven engineers, each in an own git worktree, no file owned by two. The skeleton already compiles, runs and wires every system together, so **nobody has to edit a shared file to plug something in**: you fill in or replace the baseline classes of your own packages.

Paths are below `io.worxbend.lodeember`. Owning a package means its `main` and `test` files. Test names and helper classes inside your packages are yours to choose.

## 1. Rules

1. **Edit only files you own.** Everything in section 2 is frozen.
2. No workstream waits for another: all seven can start at once from the same commit. **Keep the entry points of section 4** (class name, constructor, public methods). Everything behind them may change completely; split big classes into package-private ones.
3. Need something from another workstream that its contract does not offer? First look for an event, a `Stat` or a `Cue`. If there is none, make a commit of its own, subject `api: ...`, that **only adds** to `core.api`: a new event record, a new `Stat` at the end, or a `default` method on an interface. Never rename, reorder or remove. The lead merges `api:` commits first.
4. Work against the baselines of the others. Do not wait for them and do not copy their code. If you need a situation they have not built yet, set it up in your scenario file.
5. Content tables hold the numbers of `game-design.md`. Changing a number is fine in the table you own; say so in the commit.
6. Core stays repeatable: no clock, no `Math.random`, `StrictMath` for `sin`, `cos`, `atan2`, no hash-order iteration that reaches the simulation, one `ctx.rng("name")` per purpose. `ArchitectureTest` catches the obvious cases.
7. Heavy commands are limited: use `scripts/check.sh` and `scripts/capture.sh`, which set 4 cores and low priority, and run one at a time. Fast tests stay under a minute in total; tag long ones `@Tag("slow")`.
8. Look at what you made: every workstream adds scenarios to its own file and checks the captures.
9. Play what you made: `scripts/play.py` opens the game in a hidden window, takes actions step by step and reports state and
   pictures. `docs/testing.md` explains it and the improvement loop.

## 2. Frozen, owned by the lead

`core.api`, `core.util`, `core.scenario.{Scenario, Scenarios, Arena}`, `core.ArchitectureTest`, `core.ContentTest`, `core.scenario.ScenarioTest`, `client.ClientContractTest`, all Gradle files (wrapper and module build files included), `scripts/`, `docs/`, `.gitignore`, `.gitattributes`, `.sdkmanrc`. `docs/design/art-proof/` is deleted by the lead once workstreams 6 and 7 have ported it.

## 3. The workstreams

### WS1 Simulation and materials

**Owns** `core.cell`, `core.phys`, `core.scenario.CellScenarios`.

**Builds**
- `GridCellSim`: worker pool, reaction table, burning, timers, heat zones, cell events, load cap (engine.md 4 to 6). Same hash for every thread count.
- `GridTerrain`: loose powder pushed aside, blast rays with shadows, debris and ignition; `FlyingDebris` that never loses ore; siphon.
- `BlastQueue`: listens to `Reaction` for `FUSE_BLOWN` and `GAS_IGNITED`, works out blastspar size by flood fill, chains.
- A benchmark main class in the test sources, not part of the checks.

**Known weak spot**: wide sand falls show a seam at chunk borders (`sandbox` at frame 60).

### WS2 World generation

**Owns** `core.gen`, `core.scenario.WorldScenarios`.

**Builds** the pipeline of engine.md 11: plan, biomes, route, rooms, veins, resting liquids and gas, surface dressing, validation and repair. Mission places follow the spec: `CRUCIBLE` for `msn.crucible`, three `BOILER` with their `WATER_POCKET` for `msn.boilers`, `BOSS_ARENA` for `msn.queen` (`ref` is the contract id), plus `GATE`, `CACHE`, `SHRINE`, `GLOWCAP`, `VEIN` always. Shapes made of cells (crucible vessel, plinths, arena dome) are drawn here; what they *do* belongs to WS5. `VeinGrower.grow` must work on a live world.

**Watch**: under 3 s for a full world on 4 cores; `Arena` must keep working as a `Layout`.

### WS3 Player, weapons, tools, structures

**Owns** `core.player`, `core.combat`, `core.build`, `core.scenario.PlayerScenarios`.

**Builds** movement feel, air, contact damage, revives; six weapons with magazines and material effects; drill, satchel, siphon; projectiles; the six structures and, from `PhaseChanged` to SIEGE, the rampart walls and turrets.

**Also here**: drill heat on blastspar, lava spill from dry ember, cold burst from drilled rimeglass, icicles shaken loose by shots. Upgrades that are rules: `up.iron_lungs`, `up.conductor`, `up.ember_heart`, `up.exhaust_burn`, `up.rock_shield`, and the ignite and chill chances.

### WS4 Enemies, boss, director

**Owns** `core.enemy`, `core.scenario.EnemyScenarios`.

**Builds** one behaviour per type, wall and ceiling walking, flow field, burrow fallback, scaling, status effects through `StatusSet`, the Mother Furnace, and the director with budget, beats, spawn placement, mercy and limits.

**Also here**: the lodeback's and the boss's loot (`ctx.loot().drop`), noise from `Exploded` events of radius 18 or more, keeping out of `layout().inBase` until mode SIEGE, `BeatChanged` events.

### WS5 Progression

**Owns** `core.run`, `core.meta`, `core.scenario.ProgressScenarios`.

**Builds** run phases, tide (`Flood.rows`) and siege; the four contracts and the contract board; nuggets, yield rules by method, bag, banking, vein guard; props with `focus()`; gates, cranking, recall; glimmer, level-ups and cards; building upgrades, recipes, equipment; file saves with backup and versions; the summary.

**Also here**: base healing, boilers losing health to enemies that touch them, the crucible's heat zone, `director().mode(...)` and `noise(...)` for cranking. Upgrades that are rules: `up.blood_iron`, `up.field_ration`, the heal of `up.thick_hide`.

**Order**: this is the largest stream. Do the haul contract from start to extraction first, then saves, then the other contracts.

### WS6 Rendering, sprites, light, effects

**Owns** `client.render`, `client.sprite`.

**Builds** baked material textures, biome backgrounds, light grid, headlamp and post shaders; all sprites, animations and 16 x 16 icons; base buildings by level; particles, shake, hit-stop, damage numbers; explored memory. Port the grids and formulas of `docs/design/art-proof`.

**Also here**: `up.prospector` glow, tide front glow. Obeys `Settings` without caching it.

### WS7 Interface, input, audio, launcher

**Owns** `client.gfx`, `client.app`, `client.screen`, `client.input`, `client.audio`, and the sources of `desktop` (its build file belongs to the lead).

**Builds** every screen and the HUD of art-audio.md 9, build mode, map, rebinding, settings file, accessibility, hints (done ones go out as `Command.HintDone`), the synthesiser, sound effects, music and captions, and launcher polish: icon, fullscreen, error dialog for a failed world.

**Watch**: WS6 draws with `Palette`, `Canvas.upright`, `Canvas.topDown`, `Canvas.opaque` and `Shaders`; keep those as they are.

### Who does what

Every item of the design has one owner. *Data* is the contract that carries it across. Items not listed here follow their package.

| Item | Owner | Data |
|---|---|---|
| Ore reactions, burning, wet and fused blastspar, molten gold setting | 1 | cell timers, `Reaction` |
| Size of a blastspar or gas explosion; cold burst over a lake when rimeglass is **blasted** | 1 | `BlastQueue`, `HeatZone` |
| Cold burst of **drilled** rimeglass, lava from dry ember, drill heat | 3 | `Yield`, `HeatZone`, `Debris.spray` |
| Cave-in damage | 3 for the player, 4 for enemies | `Body.fallingCells` |
| Falling icicles | 3 | a shot of `Team.NEUTRAL` |
| Rivets in rock, satchels | 3 | `Spec.sticks`, `Projectiles.detonate` |
| Scattergun push on sand and water | 3 | `Debris.eject` |
| Flamer | 3 | `Debris.spray(Mat.OIL \| Cell.BURNING, ...)`, `HeatZone` |
| Cryo lance, arc coil, `up.conductor`: the visible line | 3 emits, 6 draws | `GameEvent.Beam` |
| Chance to ignite or chill, with its own duration | 3 rolls it | `Damage.status`, `Damage.statusSeconds` |
| Rampart turrets and walls | 3 | `StructureTypes.RAMPART_TURRET`, `RAMPART_WALL`, `Stat.RAMPART_*` |
| Build ghost, snapping, free platform, price | 3 works it out, 7 shows it | `RunView.plan`, `Placement` |
| Turret, smelter, bore rig, bulwark, platform | 3 | `StructureView.state`, `aim`, `value01` |
| Relay gate | 3 builds it, 5 runs it | `Gates.addRelay`, `StructureLost` |
| Front armour of the rimeback | 4 | side of `Damage.source` |
| Lodeback load, bare rimeback, hardened magmaw, quenched boss: the look | 4 sets, 6 draws | `EnemyView.variant` |
| Ore that enemies eat | 4 | `Loot.wasted` |
| Mother Furnace: appears when the player first enters `BOSS_ARENA`; never refused by the limit of 60; slag door, adds, rising lava | 4 | `Flood.area`, `Beam` |
| Lodeback guarding each `SHRINE`, and at minutes 4, 8 and 12 | 4 | `Layout.places` |
| Surge while a boiler is held | 5 asks, 4 does | `Director.Mode.SURGE`, then back to `CYCLE` |
| Glow caps, caches, shrines (free level-up), boilers, crucible, board, Ascender | 5 | `Prop`, `focus()` |
| Loaner siphon | 5 | `Player.equip(2, ...)` |
| Vein guard and tide pause | 5 | `VeinGrower.grow`, `RunView.markers` |
| Recall, teleport, crank and repair progress | 5 | `RunView.channel`, `recallWait` |
| Gates on the map from Gatehouse 2, compass, contract marks | 7 | `gates()`, `markers()`, `profile().level` |
| Tier of one board slot; Hazard level | 7 asks, 5 offers | `ContractBoard.offers(profile, tier)`, `RunSpec.withHazard` |
| Reward and Seals on a contract card | 7 shows | `ContractTypes.reward`, `seals` |
| Drill on or off, siphon liquid, rock shield on the HUD | 3 fills, 7 shows | `PlayerView.drilling`, `utilityMat`, `barrier` |
| Ending card after the queen at Hazard 3 | 7 | `RunSpec` and `RunPhase` |

## 4. Entry points

These are the only names one stream uses from another. They are wired already.

| Class | Owner | Used by | Must keep |
|---|---|---|---|
| `GridCellSim` | 1 | 5 | `(CellWorld, long seed)`, `CellSim` |
| `GridTerrain`, `FlyingDebris` | 1 | 5 | `(CellWorld, Debris, Rng)`, `(CellWorld)` |
| `BlastQueue` | 1 | 5 | `(RunContext)`, `add`, `tick` |
| `CellWorld`, `Cell`, `Mat`, `Materials`, `Body`, `Blast`, `Yield`, `Flood` | 1 | all | public members; ids are append-only |
| `LayeredWorldGen` | 2 | 7, scenarios | `()`, `WorldGen` |
| `VeinGrower.grow` | 2 | 5 | signature |
| `Biomes`, `Layout`, `Place` | 2 | 4, 5, 6 | public members |
| `Prospector`, `StructureSystem` | 3 | 5 | `(RunContext)`, `Player`, `Structures` |
| `ProjectileSystem` | 3 | 5 | `(RunContext)`, `tick`, `Projectiles` |
| `StatusSet`, `Sweep` | 3 | 4 | public members |
| `Weapons`, `Tools`, `StructureTypes` | 3 | 5, 7 | public members |
| `Swarm`, `SwarmDirector` | 4 | 5 | `(RunContext)`, `Enemies`, `Director` |
| `EnemyTypes` | 4 | 6, 7 | public members |
| `Expedition.start`, `RunSetup` | 5 | 7, scenarios | signature |
| `ContractBoard.offers`, `SaveStores`, `Profile`, `Resources`, `Buildings`, `Upgrades`, `ContractTypes` | 5 | 3, 7 | public members |
| `GameRenderer.create` | 6 | 7 | signature, `GameRenderer` |
| `Sprites.frame`, `Sprites.icon`, `MaterialColors.of` | 6 | 7 | signatures |
| `Canvas`, `Palette`, `PixelFont`, `Shaders`, `Settings` | 7 | 6 | public members |

## 5. Where to register new things

| You add | Put it in | Owner |
|---|---|---|
| a material or reaction | `Mat`, `Materials`, the reaction table | 1 |
| a biome, vein or room | `Biomes`, `Place.Type` (append) | 2 |
| a weapon, tool or structure | `Weapons`, `Tools`, `StructureTypes` | 3 |
| an enemy | `EnemyTypes` | 4 |
| a resource, building, upgrade or contract | `Resources`, `Buildings`, `Upgrades`, `ContractTypes` | 5 |
| a command | handled in `Expedition.apply` | 5 |
| a sprite or icon | `SpriteTables`, keyed by content id | 6 |
| a sound | the sound table in `client.audio`, keyed by cue id | 7 |
| a screen or key | `UiScenarios.open`, `Action` with `Bindings` | 7 |
| a scenario | your own `*Scenarios` file; `RenderScenarios` for 6, `UiScenarios` for 7 | each |

Ids cross streams as plain strings: prop types and states, animation names, structure states, `sfx.*`, `vfx.*` and `msg.*`. Take them from the design documents. An unknown sprite id shows a framed box, an unknown sound is silent, an unknown `msg.*` id should be shown as it is, so a mismatch is visible and never a crash.

Fixed prop types: `bld.*` (centre of the building), `prop.vault_pad`, `prop.ascender`, `prop.board`, `prop.gate` (`ref` = gate id), `poi.cache`, `poi.shrine`, `prop.boiler`, `prop.crucible`, `prop.glowcap`, `prop.mission_crate`.

Fixed notices: `msg.not_ready`, `msg.bag_full`, `msg.cannot_pay`, `msg.no_room`, `msg.limit_reached`, `msg.wake_warning`, `msg.gate_unpowered`, `msg.save_failed`, `msg.vein_found`, `msg.network_broken`, `msg.gate_too_far`, `msg.guardian`, `msg.no_coal`, `msg.needs_water`, and the announcements `msg.wave_*`, `msg.siege_*` and `msg.com.*`, which are no refusals and make no "no" sound.

## 6. Merging

Branches can merge in any order, `api:` commits first. After each merge the lead runs `scripts/check.sh`. When all are in, the lead plays the scripted haul contract, removes `art-proof`, and re-measures the cell step and frame time on 4 cores.
