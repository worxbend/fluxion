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

## The first shift

A new player gets a short briefing and then a guide: twelve steps in the top right corner, one at a time, with an arrow to
where each is done, from the first jump to boarding the Ascender. The swarm waits until there is some ore in the bag. The
first contract stays on the board until it has been completed once. *How to play*, on the title and in the pause menu,
explains the job, staying alive, ores, creatures, contracts, tools and the keys.

## An expedition

1. **Pick a contract**: bring together a quota of ore, fill a crucible with molten gold, restart three boilers, or quench
   the Mother Furnace at the bottom. Later ones may have a **condition**: more gas, richer veins, a broken gate network.
2. **Dig.** The mountain is new every time: four layers, each more reactive than the last, and each with a second face
   that turns up now and then: loose sandstone, gas-filled works, drowned halls, glass. Drill the ore, or blast, burn,
   flood or freeze your way to it.
3. **Fight.** A swarm comes in waves and grows by the minute. From the second tier on nearly every wave has a theme and
   says so. Every level gives a choice of three cards, or a rest; the best ones change how a weapon works.
4. **Go home.** Power the old gates with ore, or crank them by hand, and jump to the base on the surface. The guild pays
   for your very first gate. Loot in the Vault is yours for good and pays for upgrades, weapons and tools on the spot.
5. **Get out.** Fulfilling the contract wakes the Deep. Lava climbs after you. Reach the base, start the Ascender and
   hold on through three waves until it is ready. Then board, or ring the bell for **overtime**: every further shift pays
   more ore, and dying loses all of that pay. A quota of ore is safe in the Vault by then.

When a run ends, the summary counts what it brought, feat by feat, and sells you the next building right there.

From the second contract on there is a **side job**: some of another ore for three quarters more pay, if you dare to stay.
Short tasks come up during a run, chains of kills and veins cleared to the last bit bring glimmer, and 35 **feats** each
pay once and are kept for good. The guild adds **commissions**, small goals that each pay once. Caches in the caves offer ore, a card or a rest, and
shrines a good card for whoever deals with the guardian.
Four seconds without a scratch and your health comes back, up to one half.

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
and captions, and assists: less damage taken and a slower game. Assists cost nothing; the summary names them.

## Install

The packages bring their own Java. They need a graphics driver with OpenGL 3.2. Pick `amd64` for Intel and AMD, `arm64` for
ARM.

| File | How to start it |
|---|---|
| `lode-and-ember-…-linux-….tar.gz` | unpack it anywhere, run `lode-and-ember` inside |
| `lode-and-ember-….AppImage` | `chmod +x` it, run it. If it complains about FUSE, add `--appimage-extract-and-run` |
| `lode-and-ember-….flatpak` | `flatpak install --user FILE`, then start it from the menu. Fetches its runtime from Flathub |

The tar.gz and the AppImage need glibc: 2.17 or newer on amd64, 2.34 or newer (Ubuntu 22.04, Debian 12) on arm64. They
save in `~/.local/share/lode-and-ember`. The Flatpak saves in `~/.var/app/io.worxbend.LodeAndEmber/data/lode-and-ember`,
so the two do not share progress.

## Build and run

Needs Linux on amd64 or arm64, a graphics card with OpenGL, and a Java 25 JDK. Gradle comes with the repository.

    ./gradlew :desktop:run

For a start script without Gradle:

    ./gradlew :desktop:installDist
    desktop/build/install/lode-and-ember/bin/lode-and-ember

The save and the settings are in `~/.local/share/lode-and-ember` (or `$XDG_DATA_HOME/lode-and-ember`).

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

## Making packages

    scripts/package.sh                      # everything, into dist/
    scripts/package.sh arm64 appimage       # one architecture, one kind
    scripts/smoke-test.sh dist/FILE         # run a package in an empty home folder and take a picture

Both architectures can be built on either one. The JDK and the AppImage tools are downloaded once, pinned by checksum in the
script. The menu entry, description and launcher are in `packaging/`; the icon is drawn by the game's own code.

A tag `v0.1.0` that matches the version in `build.gradle.kts` makes the release workflow build and try all packages on amd64
and arm64 machines and put them on a draft release.

What has been tried so far:

- **amd64**: all three packages were run on one Linux machine with software drawing and no sound device.
- **arm64**: the game itself is built, tested and photographed on a real arm64 machine by every push to `main`. The arm64
  packages have only been run under emulation (QEMU).
- **The release workflow** has not run yet.

## Licence

[MIT](LICENSE). The libraries inside the packages have their own: see [THIRD-PARTY.txt](packaging/THIRD-PARTY.txt).

Design: [game](docs/design/game-design.md), [engine](docs/design/engine.md), [art and sound](docs/design/art-audio.md),
[modules](docs/design/modules.md).
