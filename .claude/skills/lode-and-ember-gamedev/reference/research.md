# What others have found out

Collected December 2026, in our own words. Evidence grades: **[page]** the page itself was read (some through an automatic
summary); **[snippet]** only a search summary was seen, because the site refused the fetch. Reviews are opinions; the studies
are few. The column "here" is our conclusion, not the source's.

## Survivors-likes: pace and choice

| Finding | Source | Here |
|---|---|---|
| Vampire Survivors rewards roughly every 23 s by one analysis, in many small steps instead of few big ones; the pause for a choice is also a rest | [The secret sauce of Vampire Survivors](https://jboger.substack.com/p/the-secret-sauce-of-vampire-survivors) [page] | We have 4 to 12 picks a run. Mining, gates and banking must fill the gaps with rewards that are seen and heard |
| There, single picks matter little because cards come back; the strategy is in combining items | same [page] | With few picks each must matter: fewer plain stats, more cards that change play |
| Tools such as reroll, skip and banish exist against arbitrary offers | [Banish mechanic](https://gmdq.substack.com/p/vampire-survivors-banish-mechanic), [Escapist](https://www.escapistmagazine.com/best-vampire-survivors-powerup-order/) [snippet] | Reroll without repeats, a skip that pays something |

## Deep Rock Galactic: Survivor

- Praised: digging your own way through destructible rock is what sets it apart; tunnels are arena, shortcut and escape at
  once; slow, shiny minerals are a risk taken on purpose; overclocks change how a weapon works.
  [PC Gamer](https://www.pcgamer.com/games/roguelike/deep-rock-galactic-survivor-review) [page, first part],
  [XboxEra, now PlayDay](https://playday.one/2025/09/17/deep-rock-galactic-survivor-review) [page]
- Criticised: build variety is smaller in practice than it looks (same review [page]); early runs feel awkward until meta
  upgrades arrive, and big swarms cost frames ([GamingBolt](https://gamingbolt.com/deep-rock-galactic-survivor-review-rock-and-stone) [page]);
  grind, above all early ([Game8](https://game8.co/articles/reviews/deep-rock-galactic-survivor-review),
  [Twinfinite](https://twinfinite.net/reviews/deep-rock-galactic-survivor-review/) [snippet]).
- A thread from early access in 2024: spikes of power are not felt because difficulty rises with them, weapons are dull until
  their overclock, digging is a need more than a choice.
  [Steam discussion](https://steamcommunity.com/app/2321470/discussions/0/6292161380806441869) [page; few voices, an old version]

Here: our manual aim and reactive ores already make digging a choice; keep it so. Let an upgrade be felt for a minute or
two before the threat catches up. Make a weapon interesting from its first shot, not at its last rank.

## Noita

- Praised: every pixel reacts, and experimenting with it makes the stories.
  [Metacritic quotes](https://www.metacritic.com/game/pc/noita) [page]
- Criticised: little instruction, no difficulty settings, and dying to one's own spells more than to enemies
  ([Screen Rant](https://screenrant.com/noita-game-review/) [page]); a run decided by luck and a steep curve
  (RPGamer, quoted on Metacritic [page]); placement of hard enemies at the start of a level feels unfair
  ([GameSpot](https://www.gamespot.com/reviews/noita-review/1900-6417589/) [snippet]).

Here: the systems are the attraction, unexplained death is the price others paid. Explain after the fact (cause of death),
warn before it (fizz, tell, caption), and let a clever trick be found in a safe place first.

## Game feel

- Swink: control in real time over things in a simulated space, with polish on top. If the response is late, nothing else
  helps. The often-quoted limit of 100 ms was found only in secondary sources. [Overview](https://en.wikipedia.org/wiki/Game_feel) [snippet]
- A survey of the field sorts it into tuning, streamlining and juice. Streamlining means helping what the player meant:
  coyote time, jump buffering, kind hit boxes. It warns that very rich feedback makes it hard to see which effects matter.
  [Pichlmair and Johansen, Designing Game Feel](https://arxiv.org/abs/2011.09201) [page, searched for these topics]
- Nijman's talk on screen shake shows about thirty small changes, one after another, on a dull shooter; summaries name animation, sound,
  more and weaker enemies, bigger blasts and lasting traces. [Notes](https://dev.to/selfish_dev/the-art-of-screen-shake-33bi) [snippet]

Here: coyote time and buffer are 0.10 s, input acts on the next tick, hit-stop is capped. Before adding more juice, ask which
event it makes *clearer*. Lasting traces are our strength: real cells that land and stay.

## Reading dense 2D scenes

- 20XX: round bold shapes, enemies and shots recognised without looking straight at them, own actions at once, enemy
  attacks with long tells, none without warning.
  [Developer's article](https://www.gamedeveloper.com/design/crafting-the-visuals-of-i-20xx-i-for-maximum-comprehensibility) [page]
- Separate layers by lightness first, colour second. Squint at a mock-up of tiles, enemies and items together.
  [Reducing visual confusion](https://gamedeveloper.com/design/how-to-reduce-visual-confusion-in-your-game) [snippet]
- Cuphead keeps the background sparse where the action is. [Clarity in Cuphead](https://medium.com/super-jump/creating-clarity-in-cuphead-b938eabb89f3) [snippet]

Here: the light system darkens everything alike, so enemies need their own floor of brightness and an edge.

## Teaching

George Fan's ten points from Plants vs. Zombies, condensed: teach inside the game, let people do instead of read, spread new things out,
once is often enough, few words, no interruption, speak up only when someone goes wrong, no noise, looks that show the function,
build on what people know. [GDC summary](https://gamedeveloper.com/design/gdc-2012-10-tutorial-tips-from-i-plants-vs-zombies-i-creator-george-fan) [page]

Here: guide and hints follow most of it. Weakest are "only when someone goes wrong" (hints come by place, not by mistake) and
"spread out": bag, bank, gate, siege and two meanings of surge all come in the first five minutes.

## Accessibility

| Rule | Value | Source |
|---|---|---|
| Text height on PC, ascender to descender | 18 px at 1080p by default, resizable to 200% | [XAG 101](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/101) [page] |
| Contrast | 4.5:1, large and disabled text 3:1, high-contrast mode 7:1 | [XAG 102](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/102) [page] |
| Shake and other camera effects | avoidable or switched off by an option | [XAG 117](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/117) [page] |
| Flashes | not more than about 3 a second over 20% of the screen; saturated red is worse | [XAG 118](https://learn.microsoft.com/en-us/gaming/accessibility/xbox-accessibility-guidelines/118) [page] |
| Basics | remapping, game speed, separate volumes, nothing by colour or sound alone, several difficulty levels, settings remembered | [Game accessibility guidelines, basic](https://gameaccessibilityguidelines.com/basic/) [page] |

Microsoft now keeps the current text on docs.xbox.com; the pages above are its archive.

Here: the font is about 9 px high and the world is shown at 4x on a 1080p screen, so body text is about 36 px: enough. At 2x
(a 960 x 540 window) it is 18. Missing are game speed, assist options, 200% text and a high-contrast mode.
