# Lode & Ember

A pixel-art mining game for Linux. Every cell of the mountain is simulated: sand slides, water runs, gold melts, coal
burns, and blastspar takes the tunnel with it. Take a contract, dig down, fill the bag, get home, build the base up, and
get out before the Deep wakes.

![Title](docs/images/title.png)

| | |
|---|---|
| ![The base](docs/images/base.png) | ![Rootloam](docs/images/rootloam.png) |
| ![Tar Hollows](docs/images/tar-hollows.png) | ![Rimevault](docs/images/rimevault.png) |

![The Mother Furnace, quenched](docs/images/furnace.png)

## An expedition

1. **Pick a contract**: bring together a quota of ore, fill a crucible with molten gold, restart three boilers, or quench
   the Mother Furnace at the bottom.
2. **Dig.** The mountain is new every time: four layers, each more reactive than the last. Drill the ore, or blast, burn,
   flood or freeze your way to it.
3. **Fight.** A swarm comes in waves and grows by the minute. Every level gives a choice of three cards.
4. **Go home.** Power the old gates with ore, or crank them by hand, and jump to the base on the surface. Loot in the
   Vault is yours for good and pays for upgrades, weapons and tools on the spot.
5. **Get out.** Fulfilling the contract wakes the Deep. Lava climbs after you. Reach the base, start the Ascender and
   hold on until it is ready.

If you die, you lose what is in the bag. The Vault and everything you built stay.

## Controls

| Key | |
|---|---|
| A, D | walk |
| Space | jump, hold to fly |
| S | drop through platforms |
| Mouse | aim |
| Left button | fire |
| Right button | drill |
| 1, 2, Q | choose or change weapon |
| R | reload; reroll the cards at a level-up |
| F, G | use tool, change tool |
| E | interact: buildings, gates, Ascender |
| B, T | build mode, turn the piece |
| Tab | map |
| H | hold for the emergency recall, which costs half the bag |
| Esc | pause |

All keys can be changed in the settings, which also have large text, fewer flashes, less motion, brighter caves, outlines
and captions.

## Build and run

Needs Linux on amd64 or arm64, a graphics card with OpenGL, and a Java 25 JDK. Gradle comes with the repository.

    ./gradlew :desktop:run

For a start script without Gradle:

    ./gradlew :desktop:installDist
    desktop/build/install/lode-and-ember/bin/lode-and-ember

The save and the settings are in `~/.local/share/lode-and-ember` (or `$XDG_DATA_HOME/lode-and-ember`).

The game has been run on amd64 only. arm64 is built from the same code and libraries, but nobody has tried it on real
hardware yet.

## For developers

| Folder | |
|---|---|
| `core` | the whole simulation, without graphics and without dependencies; the same seed and keys give the same run |
| `client` | drawing, sound, screens (libGDX). All pictures and sounds are made in code |
| `desktop` | window, launcher, capture and remote control |

- `scripts/check.sh` runs the checks: tests, architecture rules, two captures.
- `./gradlew slowTest` plays every kind of contract from start to end, among other long tests.
- `scripts/capture.sh --scenario tier3 --screenshot captures/x.png` takes a picture without opening a window.
- `scripts/play.py` plays the real game from the command line. See [docs/testing.md](docs/testing.md).

Design: [game](docs/design/game-design.md), [engine](docs/design/engine.md), [art and sound](docs/design/art-audio.md),
[modules](docs/design/modules.md).
