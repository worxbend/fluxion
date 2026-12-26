# Lode & Ember: Engine Design

Status: baseline for the first build. Companion to `game-design.md` (rules, ids, numbers) and `art-audio.md` (look, light, sound). Where this file and those disagree about *what the game does*, they win; about *how the code does it*, this file wins.

**Evidence labels.** *Measured* = run in a throwaway prototype on this machine. *Checked* = read from the real file or a real run. Everything else is design and still has to be proven by the tests in section 15.

## 1. Decisions at a glance

| Topic | Decision | Why |
|---|---|---|
| Cell storage | one packed `int` per cell, one flat array for the whole world | a move is two writes; 52.4 MB; no streaming needed |
| Parallel update | 64x64 chunks, rows bottom to top, each chunk waits for its earlier neighbours | no seam at chunk borders, which 4 checkerboard phases had; result does not depend on thread count (tested) |
| Active area | 16x12 chunks (1024x768) around the **player**, not the camera | camera shake must not change the simulation |
| Far chunks | frozen exactly as they are, still in memory | simple, exact, free |
| Heat | contact reactions, a per-cell timer and a few heat zones; **no temperature field** | every heat rule in the game design fits; a field would cost a second full-world pass |
| Drawing the world | rebuild one 480x270 texture every tick, **not** one texture per chunk | no cache per chunk to go stale, lava and fire animate for free. This deviates from the brief; see 10 |
| LWJGL | force **3.3.6** instead of the 3.3.3 that libGDX 1.14.2 asks for | 3.3.3 warns it may crash on Java 25; see 14 |
| Threads | one tick/render thread; workers exist only inside `CellSim.step`, world generation and audio synthesis | no locks anywhere in gameplay code |
| Mid-run save | none; only the profile is saved | matches game design section 16 |

## 2. Coordinates, time, randomness

- 1 cell = 1 px. **y grows downward** in all of `core` (0 = top of the sky). The client uses a y-down camera (`setToOrtho(true, ...)`) and flips texture regions once, at load.
- Fixed tick, 1/60 s. The client accumulates real time and runs at most 4 ticks per frame; beyond that the game slows down rather than spiralling.
- `core` never reads the clock, `Math.random`, `HashMap` iteration order or thread identity. All randomness comes from `Rng` streams derived from the run seed and a fixed stream name.
- Same seed + same `PlayerInput` and `Command` sequence = same run **on the same JVM build and CPU type**. Cells are integer-only. Actors use floats: Java float arithmetic is exact across machines, but `Math.sin/cos/atan2` need not be, so `core` uses `StrictMath` for them.

## 3. Cell storage

`int[] cells`, row-major, stride 2112: the 2048 x 6144 world plus a **32-cell bedrock border on every side**. Nothing in a hot loop reaches further than 32 cells, so hot loops need no bounds checks. Size: 2112 x 6208 x 4 bytes = 52.4 MB. Suggested heap: `-Xmx1g`.

| Bits | Field | Meaning |
|---|---|---|
| 0 to 7 | `mat` | material id, 0 to 127 (0 = air; bit 7 stays 0) |
| 8 to 15 | `aux` | SOLID: dig damage taken, in 1/16 E (max cost 12 E = 192). POWDER: fall speed. LIQUID: low 4 bits fall speed, high 4 bits rest counter. GAS, FIRE: life left |
| 16 to 19 | `shade` | random look, travels with the cell |
| 20 to 21 | `stamp` | tick & 3 when last visited |
| 22 | `burning` | |
| 23 | `dir` | liquid flow direction |
| 24 to 31 | `timer` | material-specific countdown, see 6 |

Air is always exactly `0`. Everything else about a material is looked up by id.

Dirty rectangles: per chunk a *next* rectangle being collected and a *current* one being processed. 32 x 96 = 3072 chunks.

## 4. Materials and reactions

`Materials` holds `static final` primitive arrays indexed by id, filled once from a table in code. Ids are append-only constants (`Mat.SAND`); the string id (`mat.sand`) is used in logs, tests and saves.

| Property | Use |
|---|---|
| `kind` | EMPTY, SOLID, POWDER, LIQUID, GAS, FIRE |
| `density` | liquids sort by it; powder sinks through lighter liquid |
| `slide` 0-255 | chance per tick that powder rolls down a diagonal (sand 255, gravel 90, snow 60) |
| `spread` 1-8 | sideways cells per tick for liquids (water 8, oil 5, acid 6, cryo 6, molten gold 3, lava 1) |
| `flam`, `burnout` | chance to catch fire; chance per tick (of 1024) to burn away |
| `digE16` | dig cost in 1/16 E, 0 = undiggable |
| `flags` | ACID_PROOF, HEAT_PROOF, HOT, COLD, CONDUCTS, ONE_WAY, ORE, SLIPPERY, CHOKES, INDESTRUCTIBLE |
| `touchDamage` | damage per second to a body in contact |

Colour and glow are not here: the client keeps its own table by material id.

The physics columns come from `game-design.md` section 3. `str.platform` cells are the material `mat.platform` (SOLID, ONE_WAY), so acid can eat them. Structures are drawn into the grid as `mat.built_metal`; a small map from cell to structure id carries damage back to the structure.

### Reaction table

`int[128 * 128]`, indexed `self << 7 | neighbour`, holding `chance << 16 | neighbourBecomes << 8 | selfBecomes` (chance 0 = no reaction, out of 256 per tick). Only the *acting* material has entries, and only a mobile, burning or timed cell acts. A cell with a possible partner stays awake; one without can sleep.

| Self | Neighbour | Chance | Self becomes | Neighbour becomes |
|---|---|---|---|---|
| lava | water | 120 | basalt | steam |
| lava | ice, snow | 60 | lava | water |
| lava | gold | 20 | lava | molten gold |
| lava | sand | 2 | lava | quartz |
| lava | rimeglass | 60 | lava | water |
| cryo | water / lava | 200 | air | ice / obsidian |
| cryo, water | ember | 100 | steam | ember_quenched |
| water | blastspar | 40 | water | blastspar with its wet timer set |
| acid | any solid without ACID_PROOF | 8 to 30 by dig cost | air (half the time) | air |
| fire | water | 255 | steam | water |
| fire | ice, snow, rimeglass | 40 | air | water |
| fire, lava | methane | 255 | - | fire, plus a `GAS_IGNITED` event |
| molten gold | water, cryo | 200 | gold | steam |

Chances are starting values. A startup check rejects any entry that names an unknown id or acts from a passive solid.

## 5. The update algorithm

### 5.1 Tick

1. **Select.** For every chunk in the window with a non-empty *next* rectangle: copy it to *current*, clear *next*, add the chunk to the list. Chunks outside the window keep their rectangle and wait.
2. **One ordered list**: chunk rows bottom to top, so that a fall crosses a border in the same tick; the direction inside a row alternates. Workers take jobs in that order from a shared counter. A job waits until the neighbours that come before it in the list are finished, so neighbours never run together.
3. **Merge events** in list order.

### 5.2 Inside one chunk

Rows bottom to top; direction alternates with `(tick ^ y) & 1`. For each cell in the rectangle:

1. Air, or a solid with neither `burning` nor `timer`: skip.
2. `stamp == tick & 3`: it already moved this tick, or its stamp is an old coincidence. Skip it **but mark it dirty**.
3. Timer, then reactions with the 4 neighbours, then burning.
4. Move by kind:
   - **Powder**: fall 1 to 8 cells, accelerating; else swap down through lighter liquid (3 in 4 ticks); else a random diagonal, if that side is open too.
   - **Liquid**: fall; else diagonal; else run sideways up to `spread` cells, stopping at the first drop. A sideways move *without* a drop adds 1 to the rest counter; at 15 it stops. That is what lets a lake go to sleep.
   - **Gas**: life runs down; rises with drift. **Fire**: same, and tries to ignite one neighbour.
5. **Every mobile cell that was visited gets the current stamp, moved or not.**

Moving marks the 3x3 around both ends dirty for the *next* tick.

### 5.3 Why there are no races

- One update reads and writes at most **9 cells** outside its chunk (8 plus one neighbour). Neighbouring chunks never run at the same time, and others are at least 64 cells apart, so their reach never overlaps. The hard limit is 31; a debug assertion checks it for every material.
- Dirty marks can meet: two chunks that run together may both wake the chunk between them. So each job collects marks for its 3x3 neighbourhood privately and merges them under a lock at the end. Merging is min/max, so order does not matter.
- Random numbers are seeded per job from (run seed, tick, chunk), never per worker.
- *Current* rectangles are fixed before the first job, so a chunk's work never depends on what finished first.

**Measured:** identical hash of the whole grid with 1, 2, 4, 8 and 16 threads on three scenes (random mix, fire, cave) after 300 ticks each. All runs were on this one machine and JVM.

### 5.4 Two traps the prototype hit

Keep a regression test for both.

1. **Chunks that never sleep.** The first version stamped only cells that moved. Resting cells with different old stamps then took turns looking "already moved" and kept each other awake forever. Rule 5 above fixes it.
2. **One stamp bit is not enough** once a chunk can skip ticks: a chunk updated every second tick always sees the same bit and freezes. Hence two bits, and a chunk may never be updated only every 4th tick.

With both fixed, dropping 4200 water and 3000 sand cells into a basin conserved every cell and slept after 709 ticks (12 s). The water surface was then level to within 7 px over 144 px: visible as a gentle slope, good enough for caves.

### 5.5 Worker pool

Persistent daemon threads, one pool for the whole process, count = `clamp(cores - (cores > 4 ? 2 : 1), 1, 6)` including the tick thread (3 on 4 cores), or the system property `lodeember.threads`. The ticket is one `AtomicLong` holding (epoch, size, next index), claimed by compare-and-set, so a worker that wakes late cannot take work from the wrong step. The caller waits for *finished jobs*, not for *woken workers*: waiting for workers stalled badly when the machine was busy. Idle workers spin briefly, then park. An exception in a job is caught, the other jobs finish, and it is rethrown on the tick thread.

### 5.6 Load cap

If the selected rectangles add up to more than **400,000 cells**, chunks outside the central 10 x 8 are updated on alternate ticks. The central 640 x 512 px always covers the 480 x 270 view. The decision uses cell counts, never time, so it stays deterministic (*measured*: on fire and chaos the hashes still match across thread counts).

## 6. Heat, fire and timers

There is no temperature. Heat acts in three ways:

1. **Contact**: the reaction table and `HOT` neighbours.
2. **Heat zones**: smelter, crucible, flamer and cryo cone pass a `HeatZone` list to `step`. Before the first job, on the tick thread, each zone samples `intensity` random cells in its circle and applies `heat` or `chill`: melt gold and ice, light coal, refresh molten gold, freeze water.
3. **Timers** in bits 24 to 31. A cell with a non-zero timer counts as active and is counted down with a fixed probability, so 8 bits cover long times.

| Material | Timer |
|---|---|
| molten gold | mean 12 s, reset by any HOT neighbour or zone; at 0 becomes gold |
| blastspar | 1 to 127: wet, inert, mean 10 s. 128 to 255: fuse, 0.6 s, then a `FUSE_BLOWN` event |
| cryo / ichor | mean 6 s / 20 s, then gone |
| steam, smoke, fire | use `aux` instead |

A **burning** cell (solid or oil) stays awake, throws `fire` into a free neighbour, tries to light one random neighbour per tick, and is consumed with chance `burnout`, leaving ash or smoke. Burnt ore raises `ORE_BURNT`. The drill's heat on blastspar is gameplay state (time drilling, per vein) and lives in `core.player` with the drill, not in cells.

**Ember tide.** A solid front, not a poured fluid. `Flood.rows` converts rows to lava from below as the front rises: 22 px/s is about 0.4 rows of 2048 cells per tick. Only air, gas, powder and liquid become lava; solids stay. Converted rows below the window need no simulation.

## 7. Digging and explosions

All of this runs on the tick thread between steps, so it needs no locks.

- **Dig**: walk the disc's cells in a precomputed nearest-first order, spend energy, store partial damage in `aux`, stop when the energy is gone. Broken stone, basalt and clay turn to gravel (30%) or a flying pixel; ore is counted in `Yield`, and `Loot.mined` turns counts into nuggets after applying yield rules.
- **Explosion**: cast rays from the centre, `ceil(2 pi r)` of them, each with the energy of a centre cell falling linearly to 20% at the edge. A ray loses energy linearly per cell and stops at a cell it cannot break; it pays only 1/16 of the dig cost of what it breaks, because full payment dug about 10 px where the design wants 26. Solids therefore cast shadows. A visited mark (tick-stamped scratch array) stops rays paying twice. One in four destroyed cells becomes debris, capped at 400 per blast; the outer third ignites flammables; loose cells are thrown outward.
- **Chains**: explosions caused by an explosion or by cell events go into a FIFO queue, at most **6 per tick**; the rest wait. Blastspar uses a flood fill capped at 1200 cells to find its size and clears the whole component at once.

## 8. Bodies, projectiles, debris

### Bodies against pixels

`Terrain.move` moves in whole-pixel steps, x then y, keeping the fraction. Speeds are at most 280 px/s, under 5 px per tick, so nothing tunnels.

- **What blocks**: SOLID and settled POWDER. ONE_WAY blocks only when moving down, the feet were above it, and `dropThrough` is off.
- **Step up**: when a sideways pixel is blocked and the body is on the ground, try the same move 1 to `stepUp` px higher; the first free one wins. The client smooths the drawn height, the body does not.
- **Step down**: after a grounded sideways move, if there is ground within `stepDown` px and the body is not rising, snap to it. This keeps slopes from launching anyone.
- **Loose powder**: for the player, powder in the lowest 6 rows does not block sideways movement; it is moved to the nearest free cell above or behind, at most 24 cells per tick.
- **Liquids**: `submerged` = liquid cells / box cells. Above 0.35 the design's liquid rules apply (gravity x0.35, speed x0.6).
- **Stuck inside solids**: `nearestFree` within 12 px, else clear the box, as the design says.
- **Contact**: `move` fills a 128-bit set of touched materials (box plus 1 px); damage and status effects read that.
- **Falling cells do not stop for bodies.** Sand falls through the box's cells and the powder rule pushes it aside. A mass of 30 or more moving powder cells in the box deals the design's falling damage.

**Measured**: 60 bodies of 12 x 12 px sweeping 4 px on both axes: under 0.05 ms at the median, 0.16 ms at the 95th percentile.

### Finding the player

One flow field for all walkers, 128 x 96 nodes of 8 px, breadth-first from the player, rebuilt every 10 ticks (0.17 ms, measured). Flyers use the same field with open cells; borers head straight at the player and pay for rock.

### Projectiles

Struct of arrays, cap 512. Each tick sweeps the segment against entities, then the grid (integer line walk), and acts at the first hit. `Projectiles.Spec` is data; weapons differ in numbers and in the material they leave behind.

### Debris: cells that fly

Struct of arrays, cap 4096. `eject` removes the cell and carries its packed value. When the next step is blocked, it is written into the last free cell; if none is free within 3 px it is dropped. Sparks never touch the grid. **Only debris made of ore or molten gold is protected**: at the cap, those are written back to the grid at once instead of being lost.

## 9. Window and far chunks

- 1024 x 768 px, centred on the player's chunk, clamped to the world. Spawns happen at most 120 px outside a 480 x 270 view, so at most 360 px sideways and 255 px vertically: always inside.
- Outside it nothing moves: cells keep their dirty rectangle and continue when the player returns. Structures outside the window pause too, except that bore rigs keep producing from a stored rate.
- Enemies outside the window hold still; beyond 700 px they are removed, as designed.
- A cell may leave the window by falling into the first frozen chunk. It waits there.
- **Teleport**: the window jumps; the 1.5 s channel hides nothing more than one frame. No settling is needed because generation already settled the liquids (section 11).

## 10. Rendering the world

**Change from the brief.** The brief suggested uploading dirty chunk textures. Instead the client reads 482 x 272 cells each frame (the view plus 1 px margin for smooth scrolling), turns them into colours and uploads one texture.

- Cost is fixed: 0.16 ms of CPU to compose, and 0.14 ms (Radeon RX 580) or 0.20 ms (software GL) to upload 512 KB, medians, *measured*.
- A chunk cache would save perhaps 0.2 ms in calm scenes and nothing in busy ones, while adding invalidation bugs, seams and a second path for animated lava, fire and liquids.
- Use `glTexSubImage2D` on one `Pixmap`. *Checked*: `Pixmap.getPixels()` is **big-endian**, so an `int` is `0xRRGGBBAA`; use a bulk `IntBuffer.put(int[])`. If a slow GPU stalls on upload, alternate two textures.

Alpha carries glow, as `art-audio.md` 6.1 expects. The client keeps its own lookup table per material for colour ramps and position-based patterns.

**Lighting.** The CPU light grid of `art-audio.md` 6.1 is the design: 136 x 84 cells of 4 x 4 px, RGB floats, sweeps with a maximum rule. It is pure Java in `client.render`, so it is unit-tested without GL. My own similar grid (152 x 99, 4 sweeps) took 1.0 ms of CPU; the art prototype reports 1.4 ms. Run it on a worker while the frame composes if a slow machine needs it. The headlamp cone and the composition are fragment shaders.

**Paint once per tick.** `Repaint` keeps the last picture while no tick, event or shake has happened, so a 144 Hz screen costs no more than a 60 Hz one. While nothing moves (a menu holds the run) the picture is still made anew 10 times a second, for changed settings.

**Cheaper, never different.** Work on speed in `WorldPainter`, `Backdrop`, `Decor`, `LightGrid` and `Lamp` must leave every px as it is: `SamePictureTest` holds a hash of 20 pictures. `PaintBench` in the client tests tells what a frame costs without a window. What paid off: look at the neighbours before hashing (decor), skip eight px at once deep in the rock (distances), sweep a light row again only if its surroundings moved, remember the snow on the mountain, and keep the loop over all px small enough to be inlined.

**GL level**: OpenGL 3.2 core, GLSL 150. *Checked* on llvmpipe and a real Radeon. Risk: some arm64 boards offer only 3.1 plus OpenGL ES 3.1; see section 16.

## 11. World generation

Pure function of `RunSpec`, off the tick thread, with progress. One `Rng` stream per step, so changing one step does not reshuffle the others.

| # | Step | Notes |
|---|---|---|
| 1 | Plan | choose positions of route, gates, rooms, veins as rectangles and curves; no cells yet |
| 2 | Host rock | biome bands with a noisy 40 px boundary |
| 3 | Caves | thresholded 4-octave noise plus elongated tunnels, tuned per biome to the open share in the design |
| 4 | Carve route | the main route as a wandering 26 px tube from the shaft mouth (x = 1290, beside the base) to the bottom of T4 |
| 5 | Rooms | gate rooms (64 x 64), crucible hall, boilers, arena, caches, water pockets; each joined to the route by a 20 px tunnel |
| 6 | Veins | mission ore first, then the rest; each vein is grown to its exact cell count, only through host rock |
| 7 | Liquids and gas | filled per closed basin up to a level line, so they start at rest |
| 8 | Surface | terrain, trees, the base on its bedrock foundation |
| 9 | Settle | 120 ticks of the real simulation on dirty chunks only, in window-sized blocks |
| 10 | **Validate, repair** | below |

Rough cost: carving all 12.6 million cells with 4-octave noise plus one extra took 0.44 s on 1 thread and 0.10 s on 8, *measured*. The target for the full pipeline is under 3 s here; the pipeline itself has not been built.

`Variants.of(spec, tier)` says whether a layer is changed (game-design.md 5). It draws from its own stream of `spec.seed()`, not from the changed seed of a second attempt, so the contract card can tell it beforehand; `Rock.host`, `Pools`, `Dressing` and `Veins` ask it, everything else is the same. Measured over 12 worlds each: no second attempts, as many repairs as in plain layers. An ember cell beside water turns to rock, because a hole in a pool would let the water fall.

### Guarantees

Validation runs on the finished grid. A "walkable" test uses an 8 px grid: a node is open if a 10 x 18 px box fits. Movement allows any direction, because the jetpack always recharges; long climbs need a ledge at least every 150 px.

| Guarantee | Check | If it fails |
|---|---|---|
| Base reaches the bottom of T4 | flood fill from the shaft mouth | carve a tube along the planned route again |
| Every gate, crucible, boiler and the arena is reachable **without digging** | same fill touches each room | carve its connecting tunnel again |
| Route not blocked by liquid deeper than 60 px in T1 to T3; dry line in T4 | walk the route | drain or bridge that stretch |
| Mission ore present: 3x quota (2.5x for gold in The Pour) | count cells per material and tier | add veins of 400 near the route |
| Iron and coal within 250 px of the shaft; first-run gate within 300 px | distance check | place them |
| Lakes, water pockets, points of interest at the promised counts | counts | place more |

Repairs are followed by a second validation. If that fails, generation starts again with attempt number + 1 mixed into the seed, at most 4 times; the last resort is to throw, which the client shows as an error with the seed. `Report` records every repair, and `slowTest` fails if more than 2% of seeds need a restart.

`sys.vein_guard` uses the vein-growing step during a run; it must therefore be callable on a small region.

## 12. Save format

`$XDG_DATA_HOME/lode-and-ember/` (default `~/.local/share`; inside Flatpak the variable already points into the sandbox). Settings are a separate file, `settings.json`, so a damaged profile never loses key bindings.

`profile.json`, UTF-8, written with libGDX-free code in `core.meta`:

```json
{ "format": "lode-ember-profile", "version": 1, "crc32": "9f1c22ab", "data": { "bank": {"res.iron": 120}, "buildings": {"bld.hearth": 2} } }
```

- `crc32` covers the canonical text of `data` (keys sorted, no spaces).
- **Versions**: an integer. Loading runs `v1 -> v2 -> ...` one step at a time on the parsed tree, before it becomes a `Profile`. Each step has a stored example file as a test. Unknown ids are kept, not dropped. A file from a *newer* version is never overwritten: the game says so and refuses to save.
- **Writing**: write `profile.json.tmp`, `force(true)`, copy the current good file to `profile.json.bak` by the same route, `ATOMIC_MOVE` tmp over the main file, then `force` the directory. A crash at any point leaves either the old or the new file.
- **Reading**: main, else backup, else a new profile; a damaged file is renamed to `profile.damaged-<n>.json`, never deleted, and the player is told.
- **When**: on every banking, purchase and run end. The file is a few KB, so it is written on a single background thread; the newest version wins, and exit waits for it.
- A lock file (`FileChannel.tryLock`) stops two copies of the game from fighting over it. The second copy says so on the title (`SaveStore.locked`). If the first has ended and saved in the meantime, the second still refuses to write over it.
- **When the disk refuses**: `KeepingStore`, around the file store, keeps the newest profile in memory, hands it to the title and the next run, and tries again with every save, on the title, and when the player presses "Try again" after a run. Nothing is kept for a save from a newer game.

## 13. Modules and contracts

```
core     no dependencies                 headless; a test fails if it references com.badlogic or java.awt
client   -> core, gdx                    rendering, input, UI, audio
desktop  -> client, gdx-backend-lwjgl3   launcher, capture mode, natives
```

All under `io.worxbend.lodeember`. Who owns which package, and where each plugs in, is in `modules.md`. The interfaces are real code, and the code is the reference; this document does not repeat them.

| Contract | Where |
|---|---|
| Everything between core systems, and what the client may read | `core.api`: `RunContext` (for systems), `RunView` and `Run` (for the client), `Command`, `PlayerInput`, `GameEvent`, `EventBus` |
| Cells | `core.cell`: `CellWorld`, `Cell`, `Mat`, `Materials`, `CellSim`, `CellEvents`, `HeatZone`, `Flood` |
| Bodies, digging, blasts, debris | `core.phys`: `Body`, `Terrain`, `Blast`, `Yield`, `Debris` |
| World | `core.gen`: `WorldGen`, `Layout`, `Place`, `BiomeDef` |
| Content tables | next to the system that uses them: `Biomes`, `Weapons`, `Tools`, `StructureTypes`, `EnemyTypes`, `Resources`, `Buildings`, `Upgrades`, `ContractTypes` |
| Saves | `core.meta`: `Profile`, `SaveStore`, `SaveStores` |
| Client | `client.app`: `Screen`, `Navigator`, `Services`, `Settings`; `client.gfx`: `Canvas`, `Palette`, `PixelFont`, `Shaders`; `client.render.GameRenderer`; `client.sprite.Sprites`; `client.audio.AudioOut` |

### 13.1 Tick order

Owned by `core.run.Expedition`. The order is part of the contract.

1. Queued commands. 2. Player. 3. Director, then swarm. 4. Structures. 5. Projectiles. 6. Blast queue. 7. Debris. 8. Tide. 9. **`CellSim.step`**, with the heat zones gathered since the last one. 10. Cell events go on the bus as `Reaction`. 11. Loot, gates, mission, then the run phase.

The client ticks and renders on the same thread, after the tick, so it reads live state without copies.

### 13.2 Rules that keep systems apart

- A system gets one `RunContext` in its constructor, keeps its own `Rng` stream, and must not call other systems before the first tick.
- All damage goes through `ctx.targets()`, all explosions through `ctx.blast(...)`, all ore through `ctx.loot()`.
- To react to something another system did, subscribe on the `EventBus`. To make a sound or an effect, emit a `Cue`; the id is the contract, and unknown ids are ignored.
- Numbers that buildings or level-ups change are read from `ctx.stats()` at the moment of use. An upgrade that is a rule and not a number is read with `stats().rank("up...")` by the system the rule belongs to.
- Two inputs drive a run and nothing else: `PlayerInput` per tick and `Command`s. Both are plain data, so a run can be replayed.

## 14. Libraries and natives

### arm64: confirmed from the real files

All downloaded from Maven Central and inspected with `unzip` and `file`; each arm64 library is a 64-bit ARM aarch64 ELF.

| Artifact | arm64 file inside | amd64 file inside |
|---|---|---|
| `com.badlogicgames.gdx:gdx-platform:1.14.2:natives-desktop` | `libgdxarm64.so` | `libgdx64.so` |
| `org.lwjgl:lwjgl:<v>:natives-linux-arm64` | `linux/arm64/org/lwjgl/liblwjgl.so` | same path under `linux/x64`, classifier `natives-linux` |
| `org.lwjgl:lwjgl-glfw:<v>:natives-linux-arm64` | `.../glfw/libglfw.so` | " |
| `org.lwjgl:lwjgl-opengl:<v>:natives-linux-arm64` | `.../opengl/liblwjgl_opengl.so` | " |
| `org.lwjgl:lwjgl-openal:<v>:natives-linux-arm64` | `.../openal/libopenal.so` | " |
| `org.lwjgl:lwjgl-stb:<v>:natives-linux-arm64` | `.../stb/liblwjgl_stb.so` | " |
| `org.lwjgl:lwjgl-jemalloc:<v>:natives-linux-arm64` | `.../jemalloc/libjemalloc.so` | " |

All six LWJGL arm64 artifacts were opened for both 3.3.3 and 3.3.6. `gdx-platform` has one jar for all systems. The 3.3.6 arm64 libraries need **glibc 2.34** or newer (Ubuntu 22.04, Debian 12). None of them has been *run* on arm64.

### Use LWJGL 3.3.6

libGDX 1.14.2 pins 3.3.3. On Java 25 that prints:

> `[LWJGL] [ThreadLocalUtil] Unsupported JNI version detected, this may result in a crash.`

A small libGDX 1.14.2 program (window, shader, texture upload, screenshot) ran on Java 25 with 3.3.3, 3.3.6 and 3.4.3; the warning is gone with 3.3.6 and 3.4.3, and under xvfb 3.3.6 gave a screenshot identical to 3.3.3. Take 3.3.6: same release line as the one libGDX is built against. It is still an override libGDX does not promise to support, so audio, gamepads and fullscreen need a real test.

```kotlin
configurations.all { resolutionStrategy.eachDependency { if (requested.group == "org.lwjgl") useVersion("3.3.6") } }
```

The backend also pulls Windows, macOS and arm32 natives. Packaging must keep only `natives-linux` and `natives-linux-arm64`.

JVM flags: `--enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow -Xms512m -Xmx1g -XX:+UseZGC`. The first two silence real Java 25 warnings (*checked*); the heap and collector settings are untested suggestions.

### Capture mode

`scripts/capture.sh --scenario <name> --seed N --frames N --screenshot out.png`, plus `--every N` for a series, `--press FRAME:KEY[:TICKS]` for keys and `--list-scenarios`. Runs ticks as fast as possible, one tick per frame, no audio device, no profile on disk, then exits non-zero on any GL error or exception. Sprites and light animate by tick count, never by clock, so captures repeat.

**Trap:** LWJGL 3.3.6 ships a GLFW that prefers Wayland. With `WAYLAND_DISPLAY` set, a program under `xvfb-run` ignores the virtual screen and opens on the user's real desktop. It happened during this work. Capture mode therefore requests the X11 platform before GLFW starts, and `scripts/capture.sh` unsets `WAYLAND_DISPLAY`. Always capture through that script.

## 15. Performance and tests

### Measured cost of the cell update

Prototype: Java 25.0.5.1, Ryzen 7 5700X (8 cores, 16 threads), window 1024 x 768 = 786,432 cells, all awake at the start, 120 ticks per refill, first three refills discarded as warm-up, 16 materials.

- **chaos**: half of all cells filled with a random mix of sand, gravel, water, oil, lava, acid and smoke. Worse than anything the game should produce.
- **scan**: every chunk forced awake every tick with nothing able to move.
- **fire**: rows of burning wood and oil over the whole window.
- **cave**: rock with lakes, lava and loose sand; the closest to play, still far busier.

| Scene | Cells visited / moved per tick | 1 thread | 2 | 4 | **6** | 6, 95th pct | 6, worst |
|---|---|---|---|---|---|---|---|
| chaos | 785k / 258k | 13.4 | 7.0 | 3.6 | **2.7** | 2.9 | 3.1 |
| chaos, load cap on | 556k / 197k | 9.9 | - | 2.7 | **2.0** | 2.4 | 2.7 |
| scan | 786k / 0 | 5.5 | 2.9 | 1.6 | **1.1** | 1.3 | 1.6 |
| fire | 777k / 27k | 10.0 | 5.2 | 2.8 | **1.9** | 2.4 | 2.6 |
| cave | 314k / 33k | 2.4 | 1.3 | 0.8 | **0.6** | 0.8 | 0.9 |

Times are ms of wall clock per tick, medians unless marked. Per visited cell on one thread: 7 ns when nothing moves, 17 ns in chaos. **Conclusion: the worst case fits in under a fifth of a frame here.** A sleeping world costs almost nothing.

**The skeleton itself**, one thread, without reactions, on 4 busy cores of the same machine at low priority (load average 8 to 19). Whole ticks of `Expedition` unless marked, ms:

| Scene | Median | 95th pct | 99th pct |
|---|---|---|---|
| walk, drop and drill in a full world | under 0.01 | 0.02 | 0.02 |
| 60 enemies and drilling | 0.04 to 0.07 | 0.05 to 0.11 | 0.1 to 1.3 |
| one screen of falling sand, water, oil and lava, blasts, 48 enemies (48 chunks awake) | 1.5 to 2.6 | 2.3 to 3.1 | 3.2 to 3.5 |
| the same over the whole window (189 chunks awake) | 6.7 to 9.6 | 10.3 to 13.4 | 12.9 to 16.1 |
| chaos, cell step only | 20 to 22 | 23 to 31 | 25 to 42 |

One more run fell into a load average near 38 and is left out: there the one-screen scene had a median of 14.5 and a 95th percentile of 82, because the game got little CPU time.

So play fits with room to spare on a machine that is not overloaded, but the worst case does not until workstream 1 adds the worker pool and the load cap. Both are required, not optional.

**The merged game**, 4 cores at low priority, load average 7 to 10, Radeon RX 580. The cell step with all reactions, `CellBench`, ms per tick, median / 99th:

| Scene | 1 thread | 2 | 3 | 4 |
|---|---|---|---|---|
| chaos | 7.4 / 9.1 | 5.1 / 26 | 3.9 / 37 | 2.3 / 5.6 |
| loose | 10.8 / 19.7 | 5.6 / 7.1 | 3.7 / 5.3 | 2.9 / 6.4 |
| fire | 13.3 / 16.7 | 6.8 / 8.1 | 4.7 / 5.5 | 3.6 / 6.4 |
| cave | 1.5 / 2.9 | 0.8 / 1.5 | 0.6 / 1.1 | 0.5 / 0.9 |

Whole frames at 960 x 540 (`play.py live 8`: tick, light, drawing, graphics card), ms:

| Scene | Median | 95th pct | 99th pct |
|---|---|---|---|
| `tier2` | 8.8 | 14.5 | 23 |
| `cellstorm` | 3.1 | 12.7 | 18 |
| `swarm` | 8.2 | 14.9 | 22 |
| `art_swarm`, 100 enemies and effects | 10.4 | 19.5 | 36 |

After the painter was made cheaper and paints once per tick (December 2026, load average 5 to 16, third of three rounds; the processor time is for the whole process in 8 s):

| | Before | After |
|---|---|---|
| Light, picture, lamp per frame (`PaintBench`, processor ms) | 1.3 + 3.0 + 0.26 | 1.15 + 1.9 + 0.17 |
| `tier2`: median frame, processor time | 6.8 to 7.6 ms, 3.8 s | 6.2 to 7.0 ms, 3.0 s |
| `swarm`: the same | 7.3 to 7.6 ms, 3.9 s | 5.7 to 7.3 ms, 3.1 s |
| Pause menu over `swarm` | paints 60 times a second | 0.4 ms, 0.8 s |

So 60 frames a second hold at the median everywhere, with dropped frames at the 99th percentile under this load. Not measured on an idle machine.

**Limits of these numbers.** Load average was 5 to 8 from other programs. While the machine was compiling other software (load 17 to 96), the same chaos scene on 6 threads had medians from 3.8 to 17 ms, so expect stutter on a busy desktop. The prototype lacks timers, heat zones, events and most of the materials, so the real step will be slower. Repeat the benchmark once `core.cell` exists.

### Frame budget, 16.7 ms

| Part | Budget here | Basis |
|---|---|---|
| Cell step, busy scene | 4 | prototype measured 0.6 to 2.7 |
| Actors, projectiles, debris, blasts | 2 | flow field and body sweeps measured, rest estimated |
| Compose + upload | 0.5 | measured |
| Light | 1.5 | measured |
| Shaders, sprites, UI | 2 | estimated |
| Spare | 6.7 | |

**arm64 is unmeasured.** If a small board is four times slower per core and has four cores, the 4-thread column becomes about 3 ms for the cave and 15 ms for chaos: play is affordable, the worst case is not. The load cap and the low light setting exist for that. This is an estimate, not a promise.

### Tests

JUnit 6, two at a time, under a minute in total. Small worlds: `CellWorld` takes its size as a parameter, and `core.scenario.Arena` makes a small one in milliseconds. Tests on the full map take `@ResourceLock("big-world")`. Tests over many seeds or long runs carry `@Tag("slow")` and run with `./gradlew slowTest`.

| Area | Must prove |
|---|---|
| Cells | same hash with 1, 2, 4 and 8 threads, with and without the load cap; sand, water and gold counts conserved; a basin goes to sleep; no update reaches more than 31 cells; a reaction test per table row |
| Bodies | slopes, 4 px steps, platforms, ceilings, never ends inside solids over random terrain |
| Dig, blast | energy accounting; walls cast shadows; chain cap |
| Generation | 4 seeds at full size in the fast suite, 100 in `slowTest`, every guarantee in 11; same seed, same hash |
| Run | a scripted player finishes a haul contract headless; replaying its inputs gives the same `hash()`, which also covers what no view shows: the purse and plans of the director, the acts of the siege, boilers and crucible |
| Saves | cut the write at every step and reload; damaged main, damaged both, newer version |
| Desktop | one capture per scenario, no GL errors, not a blank picture |

A `bench` Gradle task prints the table above. It is not part of the checks, because a busy machine would make it fail at random.

## 16. Risks and open points

| Risk | Answer |
|---|---|
| arm64 can be built but not run here | arm64 JVM under docker + QEMU can prove that classes and natives load; it proves nothing about speed or GPU. Say so in the release notes |
| Boards without OpenGL 3.2 core (for example Raspberry Pi) | keep shaders to features shared with GLSL ES 300 and put the version header in one place, so an ES mode can be added. Decide after the first arm64 test |
| Worst-case scenes exceed the budget on slow machines | the load cap; then a smaller window. A smaller window changes the simulation, so it is fixed at the start of a run and stored in replays |
| Seams between chunks show as stripes in falling sand | solved by the bottom to top order of 5.1; the `sandbox` scene shows it |
| Liquids level slowly over wide distances | accept, or raise `spread`; do not add pressure simulation in the first build |
| `core.run` becomes a dumping ground | one class per system (`MissionSystem`, `GateSystem`, `LootSystem`...); `Expedition` only orders them |
| LWJGL override breaks something in libGDX | fall back to 3.3.3 and accept the warning; both ran here |
