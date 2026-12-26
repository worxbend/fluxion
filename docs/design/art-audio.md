# Lode & Ember: Art and Audio Direction

Status: baseline for the first build. Names, ids and sizes follow `game-design.md`; where the two disagree on rules, that document wins, and on looks, this one does.

| Proof | Shows |
|---|---|
| `mock-scene.png` | target look, 480x270 shown at 3x |
| `mock-sprites.png` | player, enemies, boss, weapons, base, core palette at 4x |
| `mock-materials.png` | 34 textured materials (all but `mat.platform`), as flat unlit swatches, at 3x |

The proof code is dense and not production style. **Port its grids, palettes and formulas; do not copy its structure.** Delete the folder once ported. The mock scene mixes biomes on purpose, to test cold and warm light together. It is not a legal game location.

## 1. The look in six rules

1. **Cold stone, hot reward.** 80% of any screen is dark, desaturated blue or brown. Saturated colour is information.
2. **Colour language, never broken:**

| Colour | Means | Used by |
|---|---|---|
| Ember orange | heat, power, value, the player | lava, fire, ember ore, scarf, player shots, XP |
| Teal green | help, home | gates, glow caps, healing |
| Hot pink `#ff5fa8` | something hostile is looking at you | enemy eyes only |
| Pink-magenta ramp | will explode | blastspar only |
| Yellow-green | poison | acid, methane, gasbag |
| Pale cyan | cold | water, ice, cryo, rimeglass |
| Brass | loot, interface frames | gold, nuggets, panels |

3. **Light makes the picture.** Textures are plain; depth comes from light falling off into near-black. Never pure black: the floor is `#07070c`.
4. **Nothing smaller than a pixel.** Light, bloom, particles and rotated sprites are all computed on the 480x270 grid, then scaled by a whole number with nearest filtering. Only text in the optional large-text mode uses a different grid (section 9.3).
5. **Light comes from the upper left** in every sprite and texture, whatever the real lights do.
6. **Shape first, then colour.** Every ore and enemy is recognisable in greyscale.

## 2. Master palette

Dark to light, index 0 first. All art indexes these ramps. A new colour needs a new entry here.

| Ramp | Hex |
|---|---|
| INK | `07070c 0d0e16 151824 20243a` |
| SLATE | `10141f 1a2230 273345 3a4a5e 566a7c 7f94a0 b4c4c6` |
| BASALT | `0f0b10 1b1319 2b1d24 402b30 5d3f3f 846055 b08d78` |
| EMBER | `2a0a12 5a1414 9c2a14 d9480f f97a1c ffb340 ffe28a fff8dc` |
| BRASS | `24140f 4a2a16 7a4a1e b0762a dba545 f6d57c fff3c0` |
| STEEL | `12151d 232a36 3b4654 5b6a78 8798a2 b9c8cc e8f0ee` |
| LEATHER | `160d0e 2c1a18 4a2c22 6e4530 966647 bf9168` |
| CLOTH | `0e1220 1a2338 2a3a56 3f5678 5f7e9c 8fb0c0` |
| CHITIN | `0d0a14 1c1428 31203f 4c3158 6f4a74 9d7396 cfa9bd` |
| FLESH | `1d0a18 40122a 701f3a a83a4a d8675c f5a583` |
| FUNGUS | `06161c 0b2d33 11504f 1c7f70 3dba92 8df0b4 e2ffd8` |
| WATER | `081426 0e2744 164468 23698c 3f97ae 86cfd0 d8f6ec` |
| ICE | `131a33 23345c 3d5c8c 6690b8 98c4d8 cfeaf0 f7ffff` |
| BONE | `2a2430 544a52 877a78 b8aa9a ded4bc fbf6e2` |
| TIMBER | `120c0e 25181a 402a22 61412c 87603c b08a58` |
| LOAM | `120b0d 24151a 3c2422 57362a 775036 9c7048` |
| OCHRE | `1a1110 33201a 573722 80552e ac7c42 d6ab66` |
| SAND | `2b1d1c 4d3427 79543a a87c50 cfa56c eccf98` |
| MOSS | `0d1613 182b20 2a482c 47703a 75a04c b4cf74` |
| ACID | `10200c 24440f 4a7a12 86b81a c8ea3c f4ffa0` |
| BLAST | `22081c 4a0f36 86195a c93480 ff6aa0 ffc0d0` |
| RIME | `0a1430 14305c 1f6f9c 48c4e0 a8f4f4 ffffff ffffff` |
| QUENCH | `1a0c10 3a1418 5a1f1c 7c2f24 6e5a58 9a8480` |
| HEALTH (bar) | `2a0a12 5a1220 7a1626 a8202c d63a36 ff7a5c` |

Ramps shift hue as they climb: shadows go to blue or violet, highlights to yellow or cyan. Never build a shade by multiplying one colour.

## 3. Materials

### 3.1 The rule

A cell's colour is a pure function of `(material, x, y, edge, depth)`, giving a ramp index `v` that is rounded and clamped. No per-frame randomness: static cells must not shimmer.

- `edge`: +1.9 if the cell above is open, +0.7 left open, -0.9 below open, -0.5 right open. Plus a **rim**, `1.25 - 0.22 x distance to the nearest open cell`, for distances up to 9. The rim is what separates solid rock from the back wall. Keep it.
- `depth`: rows below the surface of the same liquid. Row 0 is a bright line, row 1 a half step.
- `n(a,b)`: 3-octave value noise, centred on 0, of feature size a x b px. `g`: per-cell hash, centred on 0.
- **Boulders**: jittered cells, about 15 x 10 px, with dark seams, lit upper left. This one function makes stone look hand-drawn (`Px.boulder`).

**Performance.** Boulder and ore maths is too slow per cell per frame. At startup, bake one 256 x 256 byte tile of `v x 16` for each material and look up `[y & 255][x & 255]`; add `edge` when the frame is composed. The whole view is composed every frame (engine.md 10); there is no per-chunk cache. For the rim, run one distance pass over the view plus 9 px of margin instead of searching around each cell. The lattice hash must wrap at 256 for the tile to be seamless. **The proof functions do not wrap yet**, and cell sizes must divide 256 (use 16 x 8 or 16 x 16 rather than 15 x 10).

**Moving cells** (powder, blood, debris) carry a 4-bit shade seed that travels with them, so falling sand does not flicker through the static pattern. Liquids sample `x + slowScroll`, at 6 to 12 px/s for water and 2 to 3 for lava, updated 10 times a second.

### 3.2 Table

Glow is 0 to 1, stored in the alpha channel of the world texture.

| Material | Ramp | Texture | Glow |
|---|---|---|---|
| `mat.loam` | LOAM | 2.6 + 3n(6,4) + 1.1g; 3.5% SLATE pebbles, thin dark cracks | 0 |
| `mat.clay` | LOAM, 38% to `#a85a44` | smooth wavy bands, almost no grain | 0 |
| `mat.sand` | SAND | 2.6 + 1.7g, no large shapes | 0 |
| `mat.gravel` | SLATE | 2 px clumps, 2.6 + 2.6g | 0 |
| `mat.stone` | SLATE | boulders 15 x 10 | 0 |
| `mat.sandstone` | OCHRE | quiet strata every 10 px, broken dark lines. Rows 4 px apart differ by 1.12 on average (it was 1.26 and hid the swarm) | 0 |
| `mat.basalt` | BASALT | 8 px vertical columns, joints every 19 px, wobble | 0 |
| `mat.quartz` | STEEL, 26% to `#8a6a90` | large rhombic facets with bright edges; kept dull so gold stands out | 0 |
| `mat.obsidian` | CHITIN 1 | flat black-violet, thin bright conchoidal lines | 0 |
| `mat.root` | TIMBER | vertical wavy fibres | 0 |
| `mat.moss` | MOSS | 2.4 + 2g, 1 to 4 px film on cold ledges | 0 |
| `mat.snow` | ICE 5 | soft lumps | 0 |
| `mat.ice` | ICE 3 | diagonal bright streaks every 23 px, darker with depth | 0 |
| `mat.ash` | STEEL, 40% to `#5a4a4a` | flat grain | 0 |
| `mat.water` | WATER | 3.6 - 0.1 depth + 2.4n(12,2.2), horizontal streaks | 0.10 |
| `mat.oil` | CHITIN, 55% to `#1a120c` | near-black; broken `#8a6a3a` sheen on row 1 only | 0 |
| `mat.acid` | ACID | streaks, 2.5% bubble pixels | 0.55 |
| `mat.lava` | EMBER | 4.7 - 0.075 depth + 5.5n(11,3.2), dark crust islands | 1 |
| `mat.cryo` | ICE | as acid, no bubbles, thin white vapour above | 0.45 |
| `mat.molten_gold` | BRASS | 4.7 + 4n(9,3) | 0.9 |
| `mat.ichor` | FLESH | 2.2 + 2n(8,3); stains rock at 30% mix | 0 |
| `mat.steam` / `mat.smoke` / `mat.methane` | `#b9c8cc` / `#3b3a44` / `#75a04c` | density in 4 steps with ordered dither; max alpha 0.55 / 0.9 / 0.45 | 0 |
| `mat.fire` | EMBER | hot at base, falls to index 3 at tips, colour by remaining life | 1 |
| `mat.built_metal` | STEEL | 8 px plates, rivets every 16 | 0 |
| `mat.platform` | STEEL 4 | flat, one brass pixel every 8 | 0 |
| `mat.bedrock` | INK | large dim boulders; reads as "nothing here" | 0 |

### 3.3 Ores: different silhouettes, not only hues

All ores are host rock plus jittered shapes, each with a dark 1 px socket.

| Ore | Host | Ramp | Shape | Extra |
|---|---|---|---|---|
| `mat.iron` | stone | STEEL | flat slabs | 20% rust pixels `#b0522c` |
| `mat.coal` | stone | INK | square blocks | one `#4a5470` glint per block |
| `mat.gold` | quartz | BRASS | round nuggets | rare white-gold pixels |
| `mat.blastspar` | sandstone | BLAST | three-way stars | glow 0.25; while fizzing pulses to 1 at 8 Hz (steady at 1 with flash reduction) |
| `mat.rimeglass` | ice | RIME | tall leaning shards | glow 0.35 |
| `mat.ember` | basalt | EMBER | vertical diamonds, hot core | glow 0.85, slow 0.4 Hz breathing |
| `mat.ember_quenched` | basalt | QUENCH | same diamonds, grey-lipped, dull red | no glow: the absence of light is the signal |

**Glint**: every 2 to 4 s one random visible ore pixel within 80 px flashes to the top of its ramp for 5 frames. It works in the dark (glow 0.6), so ore can be found by looking.

## 4. Biomes: mood, light and background

Three background layers sit behind the simulated cells:

1. **Back wall**, scroll 1.0: the biome's host texture at half strength, mixed 56% into its deep colour. Fixed to the world, so digging exposes it.
2. **Silhouettes**, scroll 0.5 and 0.25: two flat noise columns 14 to 20 px wide, seen through ragged holes in the back wall. Holes cover 25 to 45% of cave space, more in tall halls.
3. **Mist**: a vertical two-colour gradient, lightly self-lit. This is the brightest cold area on screen and makes the player's silhouette readable.

| Biome | Mist top / bottom | Deep colour | Ambient RGB | Silhouettes | Life |
|---|---|---|---|---|---|
| `biome.surface` | `#3a3358` / `#c4614a` dusk, 24 px bands | - | .42 .38 .48 | pines, far peaks, a thin orange crack glowing in the mountain | drifting snow motes, birds before the siege, smoke from the Hearth |
| `biome.rootloam` | `#3a4a44` / `#141c22` | `#0c0a10` | .19 .18 .21 | root trunks | dangling roots, glow caps, dust in lamp beams |
| `biome.tar_hollows` | `#5a4426` / `#1c1512` | `#0e0a0c` | .19 .16 .14 | derricks, pipes, dead wheels | oil drips, slow haze, sparks from wires |
| `biome.rimevault` | `#3c6e8c` / `#152844` | `#080c1a` | .17 .23 .33 | ice pillars, icicles | falling frost, breath puff every 3 s, glitter near the lamp |
| `biome.emberdeep` | `#6a2020` / `#2a0e18` | `#120810` | .22 .13 .13 | basalt columns, distant lava falls | rising embers, heat shimmer, ash |

Biome values blend over the 40 px boundary band and over 1.5 s of player movement. During the **ember tide**, ambient red rises with proximity, ash falls from 500 px away, and a 40 px glow leads the front.

The surface sky darkens in four steps with the threat clock. In the siege the mountain crack is fully lit.

## 5. Sprites

### 5.1 How sprites are written

Sprites are **character grids in Java text blocks**. A letter picks a ramp, not a shade; code adds the shading. That keeps grids editable and lighting consistent.

- **Lowercase = shaded ramp**: `o` ember cloth, `b` brass, `s` steel, `l` leather, `c` cloth, `h` chitin, `r` flesh, `g` fungus, `n` bone, `t` timber, `q` slate, `a` basalt, `w` water, `m` moss, `i` ice.
- **Uppercase = fixed colour**: `K` ink, `S B N R` bright steel, brass, bone, red. **Glowing**: `E Y F W` ember 4 to 7, `G` teal, `V` hostile eye pink, `C` pale cyan.
- `.` is empty.

```
.....bbbb.....      prospector, idle, 14 x 18, facing right
...bbbbbbbb...
..bbbbbbbbbb..
..bbbbbbbbbbb.
..bbbKKKKKKKb.
..bbbKYWYEEKb.      glowing visor
..bbbKKKKKKKb.
...bbbbbbbbb..
..ooooooooo...      scarf
ss.oooooooo...
sssccccccccc..
sEsccccccccc..      jetpack port
sEsccccccccc..
ssslllbBllll..      belt
.s.ccccccccc..
...cccc.cccc..
...lll...lll..
...llll..llll.
```

**Auto-shade**, per lowercase pixel, starting at index 3:

| Condition | Change |
|---|---|
| empty above | +1.3 |
| a different part above (not `K`) | -1.0, a contact shadow: the helmet shades the scarf |
| empty below | -1.2 |
| empty left / right | +0.5 / -0.8 |
| run of the same letter taller than 4 px | +0.9 at its top, falling to -0.9 at its bottom |
| `(7x + 13y) mod 11 == 0` | -0.35, a little grain |

Round, clamp to 1..top. Then **outline**: every empty pixel beside a filled one becomes that neighbour mixed 82% into INK 0. Glowing pixels get no outline, so they bleed light.

Rules learned from the proof:

- Java text blocks **strip trailing spaces**, which silently joined two rows of the walk frames. The parser must reject grids whose rows differ in width, naming the sprite and row. A unit test loads every sprite.
- Shade before flipping would put the light on the wrong side. Build left-facing sprites by mirroring the **grid**, then shading. (The proof draws only one facing.)
- Rotated weapons use nearest sampling at 32 angles; mirror vertically when aiming left.
- Large things (gates, buildings, boss) are drawn by small procedural parts: `brick`, `roof`, `beam`, `plate`, `window`, `ring`, with grids for details. See `Sheet.java`.
- Crystals are polygons with three flat facets and one bright edge line, not grids.

Everything is packed into one atlas at startup, in core-independent code, so a test can render sheets without GL.

### 5.2 Sizes and animations

Frames at 60 Hz ticks. "Parts" means a pose made by offsetting body parts, not a new grid. Sprites may overhang the hitbox by up to 4 px per side.

| Sprite | Grid | Animations (frames x ticks) |
|---|---|---|
| Prospector | 14 x 18 | idle 2x30 parts, run 6x5, jump 1, fall 1, fly 2x4 (legs trail), land 2x4, drill 2x2 shake, hurt 1x8, crank 4x8, teleport 6x4 dissolve, die 6x6 then helmet rolls as an object |
| Scarf | 5 linked points, 3 to 1 px wide | simulated: lags velocity, lifts with the jet |
| `enm.skitterling` | 11 x 7 | run 4x3, hop 1, chew 2x5, die: bursts into 6 to 10 ichor cells |
| `enm.cindertick` | 10 x 8 | run 4x3, fuse 2x4 swelling 1 px, dud 1 (grey) |
| `enm.gasbag` | 15 x 15 | drift 4x10, leak 2x6, lit 2x3 |
| `enm.borer` | 15 x 10 | crawl 4x5, drill 3x2, telegraph = cells shake, lunge 1 |
| `enm.spitter` | 16 x 14 | walk 4x6, inhale 3x8 (sac brightens), spit 2x4 |
| `enm.rimeback` | 22 x 16 | walk 4x9, rear 3x7, slam 2x5, armourless variant (no `i`) |
| `enm.magmaw` | 28 x 10 | swim 4x5 as 5 segments following a path, leap 2, hardened variant (EMBER to QUENCH) |
| `enm.lodeback` | 30 x 22 | walk 4x10, eat 3x8, charge 4x5, 3 load stages: more ore on the shell as it eats |
| `boss.mother_furnace` | body 64 x 48, 74 x 60 with stacks and legs | walk 4x12 parts, lob 5x6, stomp 6x5, inhale and cone 4x10, quenched (glow off, cracks white, steam), charge, death 90 ticks turning to basalt from the legs up |
| Weapons | 18 x 7 | recoil 3 px for 2 ticks then ease back over 6; reload dip 20 degrees; one moving part each |
| `tool.drill` | 14 x 6 | bit 3x2, jitter 1 px, heats to EMBER near blastspar |
| `str.platform` / `bulwark` / `turret` | 24x2 / 8x24 / 12x12 | build-in 8 ticks from bottom up; turret head turns in 16 steps |
| `str.smelter` / `bore_rig` / `relay_gate` | 16x12 / 16x16 / 24x24 | fire loop 4x5 / bit 3x3 / swirl |
| Gate | ring 58 px, swirl radius 19 | **dead**: dark, no swirl. **Cranking**: brass keys light one by one. **Powered**: teal swirl 0.5 turn/s, orange runes. **Surge**: flickers out |
| Glow cap | 12 x 10, 7 x 6 | sways 1 px, dims when picked |
| Pickups | nuggets 3 to 7 px, glimmer 2 px | nugget glint, glimmer trails 4 px and speeds up when collected |
| Icons | 7 x 7 in HUD, 16 x 16 in menus and cards | static |

World generation clears 64 x 64 for a gate, so the whole ring fits above the plinth. `str.relay_gate` is a smaller, separate sprite of 24 x 24.

### 5.3 Base buildings

Brick or timber on a steel sill, lit windows, one moving thing each. Each level adds a visible part; never swap the whole sprite. The nine must fit 420 px, so widths are fixed here.

| Building | Width | Look and moving part | Levels 2 to 5 add |
|---|---|---|---|
| `bld.hearth` | 60 | stone hall, orange roof, round furnace mouth; smoke, fire | second chimney, brass cap, banners, ember crown |
| `bld.vault` | 44 | squat brass-banded dome, round door | coin slits, side silos that show stock |
| `bld.forge` | 48 | open timber shed, anvil; sparks | bellows, trip hammer, second roof, ember crucible |
| `bld.workshop` | 44 | brick, big gear in the gable; gear turns | crane arm, drill rack, pipes |
| `bld.medbay` | 36 | cloth tent with teal lamp | wood walls, glow-cap planter, brass tank |
| `bld.gatehouse` | 56 | frame around `gate.base`; swirl | coils, cable masts, second ring |
| `bld.drafting` | 36 | glazed loft with a drawing board; lamp | model crane, telescope |
| `bld.ramparts` | 14 at each end | palisade | stone, steel, turrets on top |
| `bld.ascender` | 56 | rail tower with a bucket lift; lift rises on extraction | - |

Total 408 px. An unbuilt site shows stakes, string and a sign. The contract board stands in front of the Hearth.

## 6. Lighting and post

### 6.1 Pipeline

All at 480x270, in this order:

1. **World**: RGBA texture, alpha = glow. Background layers, then cells, then sprites, into *albedo* and *glow* targets.
2. **Light grid**: 1 light cell = 4 x 4 px, screen plus 32 px margin = 136 x 84, RGB floats, on the CPU. Seed each cell with the strongest glow inside it x 0.95, plus point lights. Then sweep, taking the maximum of 8 neighbours x transmission: **0.945 in open air, 0.70 in full rock**, mixed by the solid share, to the power 1.414 on diagonals. 4 double sweeps. Upload as a float or RGBA8 texture, sample bilinearly at pixel centres, blur by 3 px.
3. **Headlamp**: separate, because it needs sharp shadows. Cone about the aim direction, full to 0.30 rad and gone at 0.62; `0.95 exp(-d/240)`, plus a round pool `0.80 exp(-d/100)`; both forced to 0 by d = 200 as the game design requires. March each pixel in 2 px steps; each solid step keeps 90%, so light bites a few pixels into rock. Colour `1.0 .90 .70`.
   Enemies and loose loot always glow at 0.6, so that they can be made out in the dark. Creatures also get a dark 1 px rim (INK 0) at the sides and below, against light rock, and a lit one (BONE 3, glow 0.8) on the upper edge, against dark rock. Measured on the scenarios `foes_tier1` to `foes_tier4` (every creature before solid rock, WCAG contrast of the better of body and rim to the rock around it, worst and median of 16):

   | Layer | before | with rims |
   |---|---|---|
   | Rootloam | 1.4, 1.7 | 5.6, 7.1 |
   | Tar Hollows | 1.3, 1.4 | 5.1, 6.0 |
   | Rimevault | 1.2, 1.6 | 3.3, 5.1 |
   | Emberdeep | 1.5, 1.8 | 5.8, 7.4 |

   Bodies alone stay at 1.0 to 2.8: do not remove the rims.
4. **Compose**: `light = ambient + min(1.2, 1.8 x grid) + lamp + halos`; above 0.95 only 22% of the excess counts. `colour = albedo x light x (1 - 1.1 x glow) + glow colour x 0.92`.
5. **Bloom**: glow above 0.35, blurred at radius 5 (x 0.22) and 18 (x 0.50).
6. **Grade**: vignette to -42% in corners, highlight shoulder from 0.75, black lifted to about `#010103`, fixed grain of +/-1%. Ordered 4x4 dither of 3.5% on light, so gradients band like pixel art.
7. UI, drawn at full brightness, untouched by lights.

Two lessons from the proof that must survive: glowing pixels are **not** also lit (lava turned white), and the light clamp in step 4 (the player's coat turned white in his own muzzle flash).

**Measured**: the 136 x 84 sweep took 1.4 ms per frame in warm Java on the dev machine, single-threaded. Arm64 boards may need several times that; offer "light quality: low", with 2 double sweeps at 30 Hz. The per-pixel lamp march belongs in a fragment shader and was not measured there.

**Explored memory**: cells that were ever lit above 0.12 keep a minimum light of 0.10 in blue-grey, stored at 1 bit per 4 x 4. Unexplored rock shows only its light, so it is near black.

### 6.2 Lights

| Source | Colour | Radius px | Behaviour |
|---|---|---|---|
| Jet flame | EMBER 4 | 34 | flicker 10% |
| Muzzle flash | EMBER 5 | 55 | 3 ticks, halved with flash reduction |
| Tracer | EMBER 4 | 15 | follows shot |
| Explosion | EMBER 6 to 3 | 4 x blast radius | 14 ticks, squared falloff |
| Lantern, windows | EMBER 5 | 58 | flicker 4% |
| Gate, powered | FUNGUS 4 | 160 | slow 0.3 Hz swell |
| Glow cap | FUNGUS 4 | 20 | steady |
| Cryo | ICE 5 | 40 | steady |
| Arc | `#bfe8ff` | 60 | 2 ticks per bolt |
| Lava, fire, acid, ember | own glow | from grid | none needed |

**Heat shimmer**: above lava, shift rows by at most 1 px with a slow sine. **Underwater**: 1 px row wobble and a WATER 3 tint of 25%. Both off with reduced motion.

## 7. Impact: shake, hit-stop, particles

**Shake** is trauma-based: `offset = trauma^2 x 6 px`, rounded to whole pixels, no rotation, decays 1.6 per second.

| Event | Trauma | Hit-stop (ticks) |
|---|---|---|
| Rivet shot / scattergun / mortar | .04 / .16 / .20 | 0 |
| Drilling rock / ore | held at .08 / .12 | 0 |
| Enemy killed / elite killed | .03 / .30 | 0 / 4 |
| 3, 5, 8 or more kills within 6 ticks | min(.3, .05 per kill) | 2, 3, 4 |
| Level-up / vein cleared | .2 / .12 | 0 |
| Contract fulfilled | .4 | 0 |
| Player hurt | .35 | 3 |
| Explosion | min(.8, radius / 40) | 2 if radius is 18 or more |
| Objective done, surge horn | .5 | 0 |
| Boss quenched / dead | .6 / 1.0 | 6 / 20 |

Hit-stop freezes the simulation, not the input buffer, renderer or audio. At most 6 ticks in any 30, except the boss death.

Effects are started by typed events (`Exploded`, `EnemyHurt`...) or by `Cue` events named `vfx.*`. The `fx.*` ids of the game design are status effects, never visuals.

**Particles** are 1 px, 2 px or a short line; no soft sprites. Budget 2000, oldest dropped first, no effect on the simulation. Prefer real cells: blood, sand, embers from explosions and shell cases should land and stay.

| Effect | Recipe |
|---|---|
| Hit spark | 8 to 14 lines, 130 degree fan back along the shot, 6 to 15 px, EMBER 4 to 7, 6 ticks |
| Enemy hit | sprite drawn in BONE 5 for 2 ticks, 4 ichor cells |
| Dig | 1 particle per 3 cells in that cell's own colour, out of the hole; dust puff per 20 cells |
| Jet | flame body 17 px, embers fall in a 0.9 rad cone, cooling 5 to 3 |
| Explosion | 2-tick white disc, ring of real fire cells, 20 to 60 rock cells thrown, smoke gas, scorch darkening the rim 1 index |
| Pickup | nugget arcs in, 5 px brass ring. One running total for the haul follows 26 px above the head while pickups come within 60 ticks, brighter from 15 and 40; at 10, 25, 50 and 100 a ring around the player |
| Ore under the drill | up to 4 brass chips a tick on top of the chips of the rock |
| Several kills at once (`vfx.multi`, strength = kills) | ember ring, radius min(60, 20 + 4 per kill), in their middle |
| Step of a chain (`vfx.chain`, strength = kills in a row) | brass ring of 22 px and "x5" for 40 ticks where the last one fell |
| Vein cleared (`vfx.vein_done`, strength = veins so far) | two brass rings (26 px in 10 ticks, 44 in 18), 24 coins, soft light of 80 px, "Vein cleared" for 45 ticks |
| Level-up | brass rings of 40 and 90 px, 8 rays of cinders, coins, "Level 3" above the head. The run stands still for 14 ticks (4 with "Less motion") before the cards cover it |
| Bank loot | up to 90 coins fly from the bag to the Vault while it is counted; a brass ring on the Vault when the last one lands |
| Contract fulfilled | 100 ticks before the summary, up to 280 while plates of feats wait, any key ends it after 15: one warm light that only fades, steam at the Ascender, embers from above (a quarter of them with "Less motion"), "Contract fulfilled" |
| Teleport | body dissolves into 120 teal pixels that spiral into the gate |

Damage numbers: small font, EMBER 6, rise 10 px in 30 ticks, merged per enemy within 6 ticks. Can be turned off, and the total of a haul with them; words about something achieved stay. A word starts above any other word or total near it, and with large text keeps left of the panels at the top right. The lights of these rewards are dimmed to 40% by "Fewer flashes"; none of them blinks.

## 8. Fonts

One original 7 px font (caps 4 to 5 wide, x-height 5, descenders 2), written as grid strips in `Font.java`, proportional with 1 px gaps and 3 px spaces. Digits are 4 px wide except `1`, which is padded to 4 in counters so they do not jitter. Line height 11.

- Sentence case everywhere. No all-caps labels.
- **Sizes**: 1x body and HUD, 2x headings, 3x numbers on summary screens. The title logo is its own 24 px grid lettering: SLATE stone letters with EMBER light in the cracks.
- In-world text gets a 1 px INK 0 drop shadow; panel text sits on INK 1 at 84% opacity.
- Missing characters draw a visible box and fail a unit test that scans every string in the game.
- The proof has A-Z, a-z, digits and `.,:!?/-+'%()&`. Still to draw: `"`, `;`, `#`, `=`, `*`, `<`, `>`, `[`, `]`, `_`, arrows, and mouse button glyphs.

**Measured contrast** on a panel over a mid-grey world: BONE 5 15.0, BONE 4 11.0, EMBER 5 9.1, WATER 5 9.2, FLESH 5 8.2, BRASS 4 7.3, BONE 3 7.2, EMBER 4 6.0. All pass 4.5. **BONE 2 is 3.9: disabled items only**, and always with a lock icon too.

## 9. Interface

Coordinates are on the 480x270 canvas, origin top left. **Panel style**: INK 0 outline, BRASS 1 frame with BRASS 3 top edge, one BRASS 5 pixel per corner, INK 1 fill. **Focus**: EMBER 5 outline and a 1 px lift, the same for mouse and keyboard. Every screen works with keyboard alone. Menus open in 6 ticks (rise 4 px); never make the player wait.

### 9.1 HUD (as in the mock)

| Element | Rect x, y, w, h | Content |
|---|---|---|
| XP line | 0, 0, 480, 3 | EMBER fill; flashes on level-up |
| Health | 5, 7, 104, 7 | heart, 74 px bar, number. Damage leaves a pale ghost that drains in 0.5 s |
| Fuel | 5, 17, 72, 7 | flame, 58 px bar; turns FLESH 5 below 20% |
| Level | 5, 29 | "Lv 7" |
| Kills in a row | 5, 42, 42, 13 | from 5 kills: "5 in a row" (large text "x5") and a bar with the time left for the next; what is below moves down. Gone without a word when the chain ends |
| Air, status effects | 5, 41, 90, 9 | only while relevant: icon and shrinking bar |
| Contract | 329, 6, 146, 33 | name, count, bar, "Wave in 0:42", "Wave" or, while the director is off, "Quiet for now"; depth. Directly below it the current step (guide panel, or task line: 10 s after a change, for The Pour and Cold Boilers always), then the side job, then one or two short tasks |
| News | 118 to 322, y 6, on a dark strip | at most 2 lines, warnings first (`Notices`); large text: at the left, below the vitals. Waits while a banner is up |
| Task arrows | screen edge | at most 2, on a dark plate: the nearest with icon and distance, the next one small and dim without a number. Cold Boilers adds "2 left" |
| Gate compass | screen edge | teal arrow and distance, only with a bag 60% full, below half health or once the Deep is awake |
| Tool slots | 5, 241, 106, 24 | weapon 1, weapon 2, drill (RMB), utility (F) with charges. Reload sweeps across the slot |
| Bag | 339, 250, 136, 15 | top 3 ores, total / capacity. At 70% the total turns EMBER 5; full pulses and says "Bag full" |
| Payday | 339, above the bag, 136 wide | 100 ticks after banking: one row per ore, largest first, at most 5, the rest as "Other ore". The amount runs down while the total in the Vault runs up, in 24 ticks + 1 for 2 units, at most 80. It moves above hint and prompt, takes fewer rows where there is no room, and folds the guide with large text. Afterwards up to 3 buildings that can be paid for get a brass arrow while the player stays at the base, not in surge or siege, not during the guide |
| Hint line | centre, y 222 | one line, BONE 5, action key drawn as a cap |
| Boss bar | 120, 250, 210, 8 | replaces nothing; name above |
| Reticle | mouse | four 4 px ticks and a dot; opens with spread, closes on hit; shows drill reach as a ring while RMB is held |

**Hits have a side.** Every hit with a place of origin shows a red arc of 50 degrees, 2 px thick, 26 px from the player's middle, for 0.5 s; more damage, stronger arc; at most 3. With "Fewer flashes" it swells and fades instead of jumping. Attacks about to come from outside the picture (lit cindertick, borer in its tell, charging lodeback, leaping magmaw, within 260 px) get a small pink arrow at the edge, at most 2, placed before every other arrow. Small enemies on top of the player are drawn in front of him.

**Nothing on nothing.** Arrows keep clear of the contract and guide panels, the vitals, the player, the prompt, hints and captions (`Hud.makeRoom`); if the edge is full they move inwards. With large text the guide folds to its title and bar 6 s after a new step and unfolds for the next.

**Words.** "Wave" is what the director sends every 90 s. "Surge" is the phase after the contract and is never written in the interface: it is called "The Deep is awake".

The centre 280 x 180 px stays clear apart from the hint line, damage numbers and the reticle. Below 25% health the vignette turns red and slow, without flashing.

**Surge**: horn, "The Deep is awake" at 2x for 2 s, contract panel becomes the tide distance. **Siege**: contract panel shows the Ascender charge.

### 9.2 Screens

| Screen | Layout |
|---|---|
| **Title** | live simulated cave behind (lava, rain, sand), logo at 240, 62, menu column at x = 40: Play, Upgrades and records, Settings, Quit. Embers react to the pointer. First start goes straight to Play |
| **Cache** | the run dimmed 55%. Three cards 124 x 112 (large text 98 x 92) with an icon at double size: ore in brass, a card in rime, a rest in red; keys 1 to 3. Below "Opening it is loud" and "Leave it shut" |
| **Contracts** | timber wall. Three paper cards, 146 x 184 at y = 34, pinned with ember tacks: name, biome strip painted with its real textures and a tag for the kind of work, objective, condition with a mark and a sentence, side job with what it pays, reward, tier, Hazard, Seals. Top right: Seals, seed, what the Vault holds. Below: tier of the last card, Hazard, "Start the expedition", and the nearest goal (`Goals.next`: "1 more Seal and 9 coal: Hearth 2"). Large text: cards 98 x 90 with names and numbers only, the sentence of the chosen one below them. "Commissions 4 of 12" opens a tab with the three active commissions on paper strips |
| **Building** | panel on the right, 220 x 230 at 252, 20, so the building stays visible on the left. Level pips, what the next level changes as "1100 -> 1450", costs as icon with have / need. Missing amounts in FLESH 5 with a minus sign. Hold E 0.4 s to buy; the new part slams onto the building with dust |
| **Forge, Workshop** | same panel with recipe rows, 196 x 20: icon, name, one line on what it does to material, always the price, or "1 2" to equip. The recipe with the focus opens a box beside the panel: damage per second with the reload in it, reach and magazine as bars, the weapon in hand as a pale line below each, the whole text and have / need. Locked recipes can be looked at too and say which level they need. With large text the box takes the place of the Vault list. "Health 100 > 110" also for a building that is not there yet |
| **Level-up** | world frozen and desaturated 50%. Three cards, 124 x 150 at y = 54: 16 px icon at 2x, the equipped item it works with, name, each number now and afterwards (from `Stats.with`), its rule, rank pips. Rarity by frame, ground **and** corners: common steel on grey with none, rare cyan on night blue with one, epic ember on dark red with four. Below: reroll (R) and skip (4), then the cards taken so far, those the focused card builds on lit. After a reroll the focus is on the middle card. Keys 1 2 3. The cards rise 14 px into place one after the other, 5 ticks apart, each with a higher tone; a rare one has a light run round its frame once, embers rise along the edges of an epic one, and with "Less motion" or "Fewer flashes" both have a still, brighter frame. Input is ignored until all can be read (20 ticks, 15 without the rise) |
| **Map** | explored world at 1:8 (256 x 768), scrolls vertically, 256 x 230 window at 112, 20. The legend stands in the right margin; with large text there is none. The pointer names what it is on, with its depth, in the line below. Enter or a click sets or takes away one mark of the player's own; the HUD points to it until 40 px away. Caches and shrines show once their place has been seen, dim when used; the nearest unused one within 300 px gets a small arrow. A pulsing ring around the player (still with "Less motion"). Material colours, biome names at the left, gates as teal rings (hollow if unpowered), base, contract marks, player. Choosing a gate from a gate uses this same screen |
| **Build mode** | strip of 6 at bottom centre, pixel ghost: teal if valid, FLESH hatch if not, reason in the hint line |
| **Pause** | left column: Resume, Map, Settings, How to play, Leave expedition (states exactly what is lost: units in the bag, and the sealed crate by name unless at the base), Quit to title, on a panel. Right: current upgrades as icons, below them the commissions with their count (left out if there is no room). A menu below another one shows only its backdrop |
| **How to play** | tabs, in two rows: The job, Staying alive, Ores, Creatures (each with its own first picture), Contracts, Tools and building, Controls (every action with the keys it has now) |
| **Settings** | tabs: Video, Sound, Controls, Accessibility, Assists. Rows 14 px, changes apply at once. The mouse sets a bar where it clicks or drags, in steps of 5%; keys move it by 10%. `<` goes back, `>` on. Volumes let themselves be heard. A key that has a job already asks: swap, keep both or cancel |
| **First start** | the question about flashing lights, with text size, captions, enemy outline and a way to all settings. Escape does not answer it |
| **Summary** | ore counted up by method (drilled, melted, blasted, lost), Seals stamped onto paper, kills, time, seed. On death, under the counts: what killed the player, one line on what helps against it (the same sentence as in the handbook, `Causes`), and the three largest sources of damage; large text drops how the ore was won to make room. On the right "Lost with the bag", or "Lost: the bag and the crate" with both added up, then "Safe in the Vault". Skippable with any key after 0.5 s |

### 9.3 Accessibility

| Option | Values | Default |
|---|---|---|
| Rebind every action, keyboard and mouse, two bindings each; conflicts are shown, not blocked | - | game-design controls |
| Hold or toggle, for drill, jetpack, fire | hold / toggle | hold |
| Screen shake | 0 to 100% | 100% |
| Flash reduction: no full-screen flash, light pulses capped at 2 per second, flashes x 0.4 | on / off | off; asked once on first start |
| Reduced motion: no shimmer, wobble, parallax drift, hit-stop | on / off | off |
| Text size | 1x, large | 1x |
| Large text: the UI is laid out on a 320 x 180 grid instead, so text is 1.5x bigger. Panels wrap or scroll | | |
| Interface opacity | 60 to 100% | 84% |
| Enemy outline: 1 px hot pink; ore outline: BONE | on / off each | off |
| Brighter caves: ambient x 1.6 | on / off | off |
| Reticle size and colour | 3 / 5 | 1 |
| Sound captions: short text with a direction arrow for the horn, borer, cindertick fuse, tide | on / off | off |
| Volumes: master, effects, music, ambience; mono | 0 to 100% | 80, 100, 70, 80 |

No information is carried by colour alone. Even with flash reduction off, no full-screen flash repeats more than 3 times per second.

## 10. Audio

**Character**: heavy, close, mechanical, in a big cold room. Low thuds and dry clicks near the player; long dark reverb far away. Metal and stone, not arcade bleeps. The only pure tones are rewards and gates.

### 10.1 Engine

- Synthesised in plain Java in a GL-free package (`client.audio`), 44.1 kHz mono 16-bit, seeded so output is repeatable and testable.
- **Effects** are rendered at startup on a thread pool, 3 variants each for frequent sounds, and handed to libGDX `Sound` through an in-memory `FileHandle` whose name ends in `.wav`. *This hand-over has not been tried yet; test it first. Fallback: write WAVs to the cache folder.*
- **Music and loops** go through one `AudioDevice` thread mixing stems, which allows sample-exact layering. Render at 22.05 kHz and upsample by 2 to save memory; bake in the background, title track first.
- **Measured** (single thread, unoptimised proof): 4 effects took 150 ms cold; 33 s of full music took 1.8 s. No clipping or NaN.
- 32 voices, at most 3 of one id, and no repeat of an id within 30 ms. Priority: player hurt, warnings, explosions, enemies, the rest. Pitch varies +/-6%, volume +/-1.5 dB.
- Pan by `dx / 240`, gain `1 / (1 + (d / 120)^2)`, silent past 420 px. When rock blocks the line, -6 dB.
- Ducking: explosions of radius 18 or more and the horn lower music by 5 dB for 0.4 s. With the head under liquid, music goes through a 500 Hz low-pass and effects drop 6 dB.
- Mix targets, measured on the dry sound: frequent effects peak 0.35 to 0.5, big ones 0.8, music about -17 dB RMS before its volume setting.

### 10.2 Building blocks

`O(wave f0>f1/T)` oscillator with exponential pitch sweep. `N` white noise. `LP / BP / HP(f0>f1/T, q)` state-variable filter, 2x oversampled. `e(a, d)` attack and exponential decay in seconds. `drive` tanh. `rev(w)` four combs and two all-passes, w = wet share. `x@t` starts at time t. All sounds end with a DC blocker, a 5 ms fade and normalising. Working versions are in `Synth.java`; the four recipes marked * exist there, the others are written but not yet rendered.

### 10.3 Sound ids and recipes

**Player and tools**

| Id | Recipe |
|---|---|
| `sfx.step` (by surface: stone, soft, metal, ice) | N BP(900 / 300 / 1800 / 3200, 3) e(.001,.03) + O(sine 110>70/.03) e(.001,.04) x.4 |
| `sfx.jump` / `sfx.land` | N LP(1200>400/.08) e(.002,.08) / O(sine 120>50/.08) e(.001,.1) + N LP(500) e(.001,.06) |
| `sfx.jet_loop` | N LP(700 + 200 wobble at 11 Hz) + O(saw 58) x.2, loop .8 s; pitch +15% as fuel runs out |
| `sfx.jet_empty` | 3 x N BP(1400,4) e(.001,.02) @0, .07, .15 |
| `sfx.drill_idle_loop` / `sfx.drill_bite_loop` | O(saw 92) LP(900) with 23 Hz tremolo / same + N BP(by rock: loam 500, stone 1500, ice 2600, quartz 2900; the last two quieter; 3), drive 2 |
| `sfx.ore_chip`* (`pick_stone`) | N BP(2600,4) e(.001,.05) x.9 + O(sine 1870) e(.001,.05) x.25 + O(tri 240>110/.05) e(.001,.08) x.7 |
| `sfx.cache_open` | O(saw 90>160/.25) LP(500>1100) + clank @.24 + bells D5, A5 @.32, .4, rev(.25) |
| `sfx.glutton_chew` / `sfx.glutton_die` | the Glutton at its meal, and its belly bursting; see `SoundTable` |
| `sfx.bell_toll` / `sfx.shift_done` | the bell that starts an overtime shift, and its end; see `SoundTable` |
| `sfx.commission` | bells A4, D5, A5 @0, .1, .2 + clank @.34, rev(.3) |
| `sfx.pickup`* | O(tri A5) e(.002,.2) + O(tri E6) @.055; combo raises along D dorian, up to 8 steps |
| `sfx.glimmer` | O(sine 1760>2100/.05) e(.001,.06), quiet; same rising scale |
| `sfx.bag_full` | O(square 196) LP(800) e(.005,.09) @0, .12 |
| `sfx.hurt` / `sfx.low_health_loop` | O(tri 300>90/.12) e(.001,.15) + N LP(1500) e(.001,.08), drive 3 / heartbeat O(sine 62>44/.1) @0, .22, every 1.1 s |
| `sfx.drown_tick` | O(sine 300>700/.08) e(.01,.07), 3 at random pitch |
| `sfx.death` | O(saw 110>30/1.2) LP(900>120/1.2) e(.01,1.3) + helmet clank at .5, rev(.4) |
| `sfx.recall_charge` / `sfx.build` / `sfx.dismantle` | O(sine 110>440/5) + tremolo 4>14 Hz / anvil hit + N LP(600) thud / build reversed |
| `sfx.siphon_loop` | N BP(500>900 wobble at 6 Hz, 5) + bubbles |

**Weapons**

| Id | Recipe |
|---|---|
| `sfx.rivet_shot`* | N LP(6500>700/.12, 1.2) e(.001,.12) + O(sine 210>55/.09) e(.001,.13) x1.1 + O(square 2400) e(.0005,.02) x.18, drive 1.8 |
| `sfx.scatter_shot` | rivet with noise .28 s, LP 4500>350, sine 150>38, drive 3; pump click @.32 |
| `sfx.mortar_shot` | O(sine 160>45/.15) e(.002,.2) + N LP(900) e(.004,.12), a hollow "thoomp" |
| `sfx.flamer_loop` | N LP(1100 wobble at 9 Hz) + N HP(4000) x.1 with random crackle |
| `sfx.cryo_loop` | N HP(3500) x.4 + O(sine 2300, 2317, 3110) x.1 |
| `sfx.arc_zap` | O(square 90, pitch jumps every 4 ms by up to x3) HP(700) e(.001,.12), drive 4 |
| `sfx.reload_start` / `sfx.reload_end` | N BP(1800,6) click / two clicks 40 ms apart, second lower and louder |
| `sfx.hit_flesh` / `sfx.hit_armor` / `sfx.hit_rock` | N LP(900) e(.001,.05) + O(sine 180>80/.04) / O(sine 1240, 1990, 3170) e(.001,.12) / N BP(2000,2) e(.001,.03) |
| `sfx.satchel_stick` / `sfx.satchel_beep` | wet click + O(tri 200) / O(square 1100) LP(3000) e(.001,.04) |
| `sfx.turret_shot` | rivet, 20% higher, -8 dB |

**World**

| Id | Recipe |
|---|---|
| `sfx.explosion_s`, `_m`, `_l`* (`explosion` is `_l`) | N LP(3200>90/.8) e(.002,.9) x1.4 + O(sine 120>28/.5) e(.002,.8) x1.2, drive 2.6, rev(.12); s and m use .35x and .6x times |
| `sfx.collapse` | 12 to 30 grains of N LP(300 to 900) e(.002,.08) over .8 s + O(sine 45) |
| `sfx.sand_loop` / `sfx.water_loop` / `sfx.lava_loop` | N HP(2500) x.3 / N BP(600 and 1400, 2) with slow wobble / N LP(180) + random O(sine 90>50/.1) plops |
| `sfx.fire_loop` | N LP(500) x.5 + 14 random N HP(2000) e(.0005,.006) crackles per second |
| `sfx.sizzle` (lava meets water) | N HP(3000>1200/.7) e(.01,.7) |
| `sfx.acid_eat` | N BP(4200,3) with 30 Hz random gate, .3 s |
| `sfx.freeze` / `sfx.shatter` | O(sine 2000>4200/.25) with 40 Hz tremolo / 9 x O(sine 2500 to 6000) e(.0005,.1 to .4), scattered over .08 s |
| `sfx.blastspar_fizz` | N HP(2000>6000/.6) rising + O(square 60>240/.6); the pitch **is** the countdown |
| `sfx.gold_pour` | water at half speed + O(sine 520 to 900) slow bubbles |

**Enemies**

| Id | Recipe |
|---|---|
| `sfx.skitter_run` / `_bite` / `_die` | 6 clicks N BP(3000,8) e(.0005,.008) / N BP(1200,3) e(.001,.04) / N LP(1800>300/.1) squelch |
| `sfx.borer_rumble` / `_lunge` | N LP(140) x1.5 with 17 Hz gate, .7 s telegraph / O(saw 70>210/.15) LP(1200) |
| `sfx.tick_fuse` | O(square 700>1500/.5) gated at 12>30 Hz |
| `sfx.gasbag_leak` / `_pop` | N BP(900,2) e(.05,.5) / N LP(2500>200/.15) + O(sine 90) |
| `sfx.spitter_inhale` / `_spit` | N BP(300>1200/.35, 4) rising / O(sine 380>120/.1) + N LP(1400) |
| `sfx.rimeback_slam` | explosion_s + shatter at -8 dB |
| `sfx.magmaw_leap` | O(saw 55>120/.3) LP(500), drive 3 + lava plop |
| `sfx.lodeback_eat` / `_charge` / `_die` | ore_chip x4 at half pitch / O(saw 48) LP(300) growl with 9 Hz tremolo / collapse + 8 pickup tones falling |
| `sfx.boss_step` / `_lob` / `_inhale` / `_cone` / `_quench` / `_roar` / `_die` | O(sine 70>30/.2) + metal ring / mortar at half pitch / N BP(200>2000/2, 3) / flamer x2, drive 3 / sizzle + shatter + collapse / O(saw 41, 43.5, 61) LP(700 sweep), drive 5, 1.6 s, rev(.5) / roar falling to 15 Hz over 4 s, then silence for 1 s |

**Base, gates and interface**

| Id | Recipe |
|---|---|
| `sfx.gate_hum_loop` | O(sine 110, 165, 220.7) with .3 Hz swell; heard from 200 px, helps find gates |
| `sfx.gate_crank` / `sfx.gate_power` | ratchet: N BP(1500,6) every .12 s, pitch rises with progress / D2 A2 D3 A3 stacked at .08 s, e(.02,1.4), rev(.5) |
| `sfx.gate_travel` | N BP(300>3000/.6, 5) + reversed gate_power; arrival is the same, falling |
| `sfx.gate_dead` | gate_power falling an octave, LP closing |
| `sfx.bank_tick` / `sfx.bank_done` | pickup at fixed pitch, -6 dB / D5 F5 A5 D6 at .06 s. While the payday counts, a tick every 4 ticks up the scale, then the chord |
| `sfx.chain_tick` / `sfx.chain_step` | O(tri 440) e(.001,.05), .06 s, very soft, from the third kill in a row, one note of the scale higher every 3 kills, at most every 4 ticks / bells A4, E5 @.06, higher with each step |
| `sfx.multi` | O(sine 90>45/.12) e(.001,.15) |
| `sfx.vein_done` | bells D5, F#5, A5 @0, .09, .18, rev(.25); one note higher per vein, at most 5 |
| `sfx.haul_step` | bells A5, D6 @.04; higher with each step |
| `sfx.card_rare_show` / `sfx.card_epic_show` | bells E5, A5 / D4, D5, A5, D6 at .05 s, rev(.3); as the card arrives |
| `sfx.upgrade` | anvil: O(sine 420, 1130, 1790, 2610) e(.001,.9) + thud, then D minor-9 chord swell, rev(.4) |
| `sfx.level_up` | D4 A4 D5 E5 at .07 s, tri + sine, rev(.4) |
| `sfx.card_hover` / `sfx.card_pick` | O(tri 660) e(.001,.02) / anvil at -6 dB + rare or epic adds a fifth or an octave |
| `sfx.ui_move` / `_ok` / `_back` / `_deny` | O(tri 520) e(.001,.02) / 520 then 780 / 520 then 390 / O(square 130) LP(600) e(.002,.1) |
| `sfx.surge_horn` | O(saw 73.4, 73.9, 110) LP(200>1100/.8) e(.25,2.5), drive 2, rev(.6), 3 s |
| `sfx.wake` (objective done) | O(sine 36>24/3) + collapse x3 + horn an octave lower |
| `sfx.tide_loop` | lava_loop + O(sine 32) x1.2; volume by distance from 700 px |
| `sfx.ascender_loop` / `sfx.extracted` | O(saw 55>110/75) LP(400), rises with charge / D major resolution: D3 A3 D4 F#4 A4, rev(.6); with `sfx.vein_done` the only major chord in the game |

### 10.4 Music

Generative, in stems that share key, tempo and bar line, so the game can fade layers without a seam. 72 bpm, D as the centre. 16-bar loops are 53.3 s.

| Track | Mode and chords (4 bars each, cycled) | Colour |
|---|---|---|
| `mus.title` | D dorian: Dm9, Bb maj7, G, Am | pad, slow bell motif D A E F |
| `mus.base` | D dorian, F centre | warm plucks, soft anvil on 3, fire crackle |
| `mus.rootloam` | Dm9, Bb, G, Am | wooden plucks (FM ratio 2), root-note drone |
| `mus.tar_hollows` | D phrygian: Dm, Eb, Cm, Dm | detuned bass, ticking machinery in 5 against 4 |
| `mus.rimevault` | D lydian fragments, no third in the bass | glassy sines, long rev(.6), wide silence |
| `mus.emberdeep` | D phrygian, tritone Ab pedal | driven low saw, metal hits, breath noise |
| `mus.boss` | D phrygian at 144 (double time) | all percussion, saw riff D D Eb D Ab G |
| `mus.siege` | title chords at 144 | drums, title motif played by the horn |

| Stem | Content | Audible when |
|---|---|---|
| A drone and pad | 4 notes, 2 pulses of width .38 detuned +/-0.22%, LP(500 +/- 260 slow) | always |
| B motif | plucks on 8 steps with chances .53 .14 .32 .21 .42 .18 .35 .25, FM index .35, echo at .75 beat, e(.003,1.0) | Lull and exploring; fades after 40 s without danger so silence can work |
| C pulse | O(sine 95>42/.12) on 1 and 3, bass root | Build, or 6 or more enemies near |
| D drums | N BP hats, metal hits, tom O(sine 160>70), 16-step patterns with a fill every 4 bars | Surge, siege, boss |

Intensity follows the director, not the raw enemy count, so it does not flutter. Layers fade in over 1 bar and out over 4, always on a bar line. Each expedition's seed picks the motif order: the same seed plays the same music. After a surge, everything but A stops for 2 bars.

**Ambience** beds, one 20 s loop per biome: surface wind N BP(400 slow, 2); rootloam drips and creaks; tar hollows gurgle and far metal; rimevault high air plus ice cracks; emberdeep lava_loop and distant booms every 15 to 40 s.

## 11. Checks

- **Unit tests, no GL**: every grid parses at equal row width, uses known letters, and only hostile sprites use `V`; every string has glyphs; every material has a colour; every sound renders without NaN, peaks at or below 0.95, stays inside its stated length and, unless it is a loop, ends below -50 dB; loops join without a step; same seed gives the same bytes.
- **Sheets**: a task renders `mock-sprites`- and `mock-materials`-style sheets from the live assets, so agents can look at them.
- **Captures** to compare with `mock-scene.png`: one per biome, base at Hearth 1 and 5, surge, boss, every screen in 9.2, and the HUD in large-text mode.
- **Judging a capture**: Is the player found within a second? Are solid rock and back wall distinct? Is most of the screen dark but not unreadable? Is each saturated colour there for a reason from section 1?

## 12. Open points

| Point | Who |
|---|---|
| Baked texture tiles must wrap, which the proof does not do (3.1) | rendering |
| No one has listened to the sounds; levels and spectrograms were checked, taste was not | first playable |
| Colour-blind safety rests on shape rules; no simulation was run | accessibility pass |
| Biomes other than the cold and warm mix in the mock exist as numbers only | first captures |
| First-build cut order for art: load stages of the lodeback, building levels 4 and 5 details, silhouettes' second layer, captions | scope |
