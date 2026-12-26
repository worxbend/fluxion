package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Card;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** What is dealt, and what else can be done with a hand. */
class CardsTest {
    private static Profile with(Map<String, Integer> buildings, String... loadout) {
        Map<String, String> slots = new java.util.TreeMap<>();
        for (int i = 0; i < loadout.length; i++) {
            if (loadout[i] != null) {
                slots.put("slot." + i, loadout[i]);
            }
        }
        return Profile.fresh(1).withBuildings(buildings).withLoadout(slots);
    }

    private static final List<Profile> TYPICAL = List.of(with(Map.of(), "wpn.rivet_gun"),
            with(Map.of("bld.drafting", 1), "wpn.rivet_gun", "wpn.scattergun"),
            with(Map.of("bld.ramparts", 1), "wpn.rivet_gun", "wpn.mortar", "tool.satchel"),
            with(Map.of(), "wpn.rivet_gun", null, "tool.satchel"),
            with(Map.of("bld.drafting", 2), "wpn.flamer", "wpn.cryo_lance", "tool.siphon"),
            with(Map.of("bld.drafting", 2), "wpn.arc_coil", "wpn.mortar", "tool.siphon"));

    /** The rules once more, by hand, so that a slip in the table shows. */
    private static boolean dead(String card, Profile p) {
        boolean bombs = p.loadout().containsValue("wpn.mortar") || p.loadout().containsValue("tool.satchel");
        boolean streamsOnly = p.loadout().containsValue("wpn.flamer") && p.loadout().containsValue("wpn.cryo_lance");
        return switch (card) {
            case "up.demolitionist", "up.clean_break" -> !bombs;
            case "up.foreman" -> p.level("bld.drafting") == 0 && p.level("bld.ramparts") == 0;
            case "up.combustor", "up.cold_snap" -> streamsOnly;
            default -> false;
        };
    }

    private static List<List<Card>> hands(Profile p, int n) {
        List<List<Card>> hands = new ArrayList<>();
        try (Expedition run = RunRules.arena(p)) {
            run.levels().freeChoice();
            for (int i = 0; i < n; i++) {
                hands.add(run.offer());
                run.levels().dealAgain();
            }
        }
        return hands;
    }

    @Test
    void noHandHoldsACardThatDoesNothing() {
        for (Profile p : TYPICAL) {
            List<List<Card>> hands = hands(p, 1000);
            Set<String> seen = new HashSet<>();
            for (List<Card> hand : hands) {
                for (Card c : hand) {
                    seen.add(c.upgradeId());
                    assertFalse(dead(c.upgradeId(), p), c + " with " + p.loadout());
                    assertTrue(Upgrades.ALL.get(c.upgradeId()).needs().met(p, 1), c + " with " + p.loadout());
                }
            }
            long possible = Upgrades.ALL.all().stream().filter(u -> !u.id().equals(Upgrades.FILLER) && u.needs().met(p, 1)).count();
            assertEquals(possible, seen.size(), "all others do come up");
            assertEquals(hands.subList(0, 50), hands(p, 50));
        }
    }

    @Test
    void aRerollShowsThreeOthers() {
        List<List<Card>> hands = hands(TYPICAL.getFirst(), 300);
        for (int i = 1; i < hands.size(); i++) {
            Set<String> before = new HashSet<>(hands.get(i - 1).stream().map(Card::upgradeId).toList());
            assertTrue(hands.get(i).stream().noneMatch(c -> before.contains(c.upgradeId())), hands.get(i - 1) + " then " + hands.get(i));
        }
    }

    @Test
    void gearPutOnDuringTheRunCounts() {
        Profile p = RunRules.RICH.withBuildings(Map.of("bld.workshop", 1)).withUnlocked(Set.of("tool.satchel"));
        try (Expedition run = RunRules.arena(p)) {
            RunRules.stand(run, 0);
            run.command(new Command.Equip(2, "tool.satchel"));
            RunRules.idle(run, 1);
            run.levels().freeChoice();
            boolean seen = false;
            for (int i = 0; i < 300; i++) {
                seen |= run.offer().stream().anyMatch(c -> c.upgradeId().equals("up.demolitionist"));
                run.levels().dealAgain();
            }
            assertTrue(seen);
        }
    }

    @Test
    void skippingHealsAndGoesOnToTheNextChoice() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            RunRules.stand(run, 300);
            run.player().damage(1, Damage.of(60, Damage.Kind.CRUSH, 0));
            run.levels().freeChoice();
            run.levels().freeChoice();
            float before = run.player().health();
            run.command(new Command.SkipCards());
            assertEquals(before + 20, run.player().health(), 0.01f);
            assertTrue(run.paused(), "the second one");
            run.command(new Command.SkipCards());
            assertFalse(run.paused());
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
            assertEquals(before + 40, run.player().health(), 0.01f, "nothing to skip");
        }
    }

    @Test
    void aHandKnowsWhetherALevelBroughtIt() {
        try (Expedition run = RunRules.arena(Profile.fresh(1)); Expedition other = RunRules.arena(Profile.fresh(1))) {
            assertFalse(run.offerFree(), "no hand at all");
            run.levels().freeChoice();
            run.levels().gain(LevelSystem.glimmerFor(1));
            run.levels().freeChoice();
            assertTrue(run.offerFree());
            run.command(new Command.RerollCards());
            assertTrue(run.offerFree(), "a reroll changes nothing about it");
            run.command(new Command.PickCard(0));
            assertFalse(run.offerFree(), "the one of level 2");
            run.command(new Command.SkipCards());
            assertTrue(run.offerFree());
            run.command(new Command.SkipCards());
            assertFalse(run.offerFree());
            other.levels().gain(LevelSystem.glimmerFor(1));
            int level = other.levels().hiddenState();
            other.command(new Command.SkipCards());
            other.levels().freeChoice();
            assertTrue(level != other.levels().hiddenState());
        }
    }

    @Test
    void aBetterHandHasNoCommonCard() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            run.levels().freeChoice(UpgradeDef.Rarity.RARE);
            for (int i = 0; i < 200; i++) {
                assertTrue(run.offer().stream().noneMatch(c -> Upgrades.ALL.get(c.upgradeId()).rarity() == UpgradeDef.Rarity.COMMON));
                run.levels().dealAgain();
            }
        }
    }

    @Test
    void everyFifthLevelDealsNoCommonCard() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            for (int level = 2; level <= 10; level++) {
                run.levels().gain(LevelSystem.glimmerFor(run.level()));
                assertEquals(level, run.level());
                boolean common = false;
                for (int i = 0; i < 20; i++) {
                    common |= run.offer().stream().anyMatch(c -> Upgrades.ALL.get(c.upgradeId()).rarity() == UpgradeDef.Rarity.COMMON);
                    run.levels().dealAgain();
                }
                assertEquals(level % 5 != 0, common, "level " + level);
                run.command(new Command.SkipCards());
            }
        }
    }

    /** At home with the contract done: the siege has begun and nobody picks cards. */
    private static Expedition siege() {
        Expedition run = Scenario.named("siege", "").withWorld(new Arena()).withSpec(new RunSpec(1, "msn.haul", 1, "res.iron", 60, 1, true)).start(1);
        RunRules.stand(run, 0);
        run.loot().stow("res.iron", 60);
        while (run.phase() != RunPhase.SIEGE) {
            assertTrue(run.tick() < 60);
            RunRules.idle(run, 1);
            skipAll(run);
        }
        // The hands above may have started a wait.
        RunRules.idle(run, 1);
        return run;
    }

    private static void skipAll(Expedition run) {
        while (run.paused()) {
            run.command(new Command.SkipCards());
        }
    }

    @Test
    void inTheSiegeTwoHandsLieApartAndNoneIsLost() {
        try (Expedition run = siege()) {
            int level = run.level();
            run.levels().gain(LevelSystem.glimmerFor(level) + LevelSystem.glimmerFor(level + 1));
            assertEquals(level + 2, run.level());
            assertTrue(run.paused(), "the first at once");
            run.command(new Command.PickCard(0));
            assertFalse(run.paused());
            run.levels().freeChoice();
            long then = run.tick();
            for (int hand = 0; hand < 2; hand++) {
                for (int i = 0; i < 400 && !run.paused(); i++) {
                    run.player().heal(100);
                    RunRules.idle(run, 1);
                }
                assertTrue(run.paused(), "hand " + hand);
                assertTrue(run.tick() - then >= LevelSystem.SIEGE_BREAK, "after " + (run.tick() - then));
                then = run.tick();
                run.command(new Command.SkipCards());
            }
        }
    }

    /** The bot of the benches gives input only: a hand it does not take would stop its run for ever. */
    @Test
    void theBotTakesAHandThatTheSiegeHeldBack() {
        Scenario bot = Scenarios.all().get("play_first");
        try (Expedition run = siege()) {
            bot.setup().accept(run);
            int level = run.level();
            run.levels().gain(LevelSystem.glimmerFor(level) + LevelSystem.glimmerFor(level + 1));
            assertFalse(run.paused(), "the first is taken at once");
            long then = run.tick();
            for (int i = 0; i < LevelSystem.SIEGE_BREAK + 30; i++) {
                run.player().heal(100);
                RunRules.idle(run, 1);
            }
            assertEquals(LevelSystem.SIEGE_BREAK + 30, run.tick() - then, "it stands still");
        }
    }

    @Test
    void whenTheSiegeIsOverNoHandWaits() {
        try (Expedition run = siege()) {
            while (run.siegeLeft() > 1) {
                run.player().heal(100);
                run.player().shield(1);
                skipAll(run);
                RunRules.idle(run, 1);
            }
            skipAll(run);
            run.levels().freeChoice();
            run.levels().freeChoice();
            run.command(new Command.SkipCards());
            int hands = 0;
            for (int i = 0; i < 70; i++) {
                run.player().heal(100);
                RunRules.idle(run, 1);
                hands += run.paused() ? 1 : 0;
                run.command(new Command.SkipCards());
            }
            assertTrue(hands >= 1, "well before the time is up");
        }
    }
}
