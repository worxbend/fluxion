package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Caches;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SideJob;
import io.worxbend.lodeember.core.meta.UpgradeDef;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The three other contracts, the vein guard, places of interest, and the way out. */
class ContractsTest {
    private static List<Prop> props(Expedition run, String type) {
        return run.props().stream().filter(p -> p.type().equals(type)).toList();
    }

    private static void press(Expedition run) {
        RunRules.idle(run, 1);
        RunRules.hold(run, PlayerInput.INTERACT, 1);
        RunRules.idle(run, 1);
    }

    private static void healthy(Expedition run, int ticks) {
        for (int i = 0; i < ticks; i++) {
            // Glimmer comes from more than fights, and a hand of cards would stop everything.
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
            run.player().heal(100);
        }
    }

    /** The same with a defender who never misses: whatever comes near dies at once. */
    private static void defended(Expedition run, int ticks) {
        for (int i = 0; i < ticks; i++) {
            // Glimmer comes from more than fights, and a hand of cards would stop everything.
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
            run.enemies().stream().map(EnemyView::id).toList()
                    .forEach(id -> run.swarm().damage(id, Damage.of(100_000, Damage.Kind.BULLET, 0)));
            run.player().heal(100);
        }
    }

    @Test
    void numbersOfABoilerComeWithTheBoiler() {
        try (Expedition run = RunRules.scenario("boilers")) {
            Prop boiler = run.props().stream().filter(p -> p.type().equals("prop.boiler")).findFirst().orElseThrow();
            run.player().teleport(run.layout().baseX(), run.layout().groundY());
            assertEquals("Find the boilers: 0 of 3", run.mission().task());
            run.player().teleport(boiler.x(), boiler.y());
            assertTrue(run.mission().task().startsWith("Coal "), run.mission().task());
        }
    }

    @Test
    void threeBoilersAreFedLitHeldAndDone() {
        try (Expedition run = RunRules.scenario("boilers")) {
            assertEquals("tool.siphon", lent(run), "a loaner siphon");
            for (int i = 0; i < 3; i++) {
                Prop b = props(run, "prop.boiler").get(i);
                run.player().teleport(b.x(), b.y());
                press(run);
                assertTrue(run.mission().task().startsWith("Coal 8/8"), run.mission().task());
                // While the others were served it won a little from the air.
                float before = props(run, "prop.boiler").get(i).value01();
                assertTrue(i == 0 ? before < 0.05f : before > 0.1f && before < 0.6f, "before: " + before);
                pour(run, b, 120);
                healthy(run, 30);
                // The water that reaches it runs in, and up to a second of condensing may have come on top.
                assertEquals(Math.min(1, before + 130 / 200f), props(run, "prop.boiler").get(i).value01(), 0.08f);
                // It condenses the rest by itself, faster with no water left around it.
                healthy(run, 60 * 10);
                assertEquals("Light the boiler", run.mission().task());
                press(run);
                healthy(run, 5);
                assertEquals(DirectorView.Beat.SURGE, run.director().beat());
                defended(run, 10 * 60);
                assertEquals(0.5f, props(run, "prop.boiler").get(i).value01(), 0.02f);
                run.player().teleport(i == 0 ? b.x() + 200 : b.x() - 200, b.y());
                defended(run, 60);
                assertEquals(0.5f, props(run, "prop.boiler").get(i).value01(), 0.02f, "pauses, keeps");
                run.player().teleport(b.x(), b.y());
                defended(run, 11 * 60);
                assertEquals(i + 1, run.mission().done());
            }
            assertEquals(RunPhase.SURGE, run.phase());
            assertTrue(RunRules.noticed(run, "msg.wake_warning"));
        }
    }

    private static String lent(Expedition run) {
        RunRules.idle(run, 2);
        return run.player().utility();
    }

    private static void pour(Expedition run, Prop at, int cells) {
        for (int i = 0; i < cells; i++) {
            run.world().put(at.x() - 10 + i % 20, at.y() - 30 + i / 20, Mat.WATER);
        }
    }

    @Test
    void theSideJobPaysOnTopButOnlyWhenDone() {
        RunSpec spec = new RunSpec(1, "msn.haul", 1, "res.iron", 40, 1, false);
        SideJob side = SideJob.of(spec);
        assertEquals("res.coal", side.resourceId());
        int[] paid = new int[2];
        for (int k = 0; k < 2; k++) {
            try (Expedition run = Scenario.named("test", "").withWorld(new Arena()).withSpec(spec).start(1)) {
                run.loot().stow("res.coal", side.units() - 1 + k);
                assertEquals(side.units() - 1 + k, run.mission().sideDone());
                run.loot().stow("res.iron", 40);
                RunRules.idle(run, 2);
                assertEquals(RunPhase.SIEGE, run.phase());
                Prop ascender = props(run, "prop.ascender").getFirst();
                for (int i = 0; i < 101 * 60; i++) {
                    run.player().heal(100);
                    run.command(new Command.PickCard(0));
                    run.player().teleport(ascender.x(), ascender.y());
                    RunRules.idle(run, 1);
                }
                press(run);
                assertEquals(RunPhase.EXTRACTED, run.phase());
                paid[k] = run.summary().reward().units().get("res.iron");
            }
        }
        assertEquals(40, paid[0]);
        assertEquals(70, paid[1]);
    }

    @Test
    void aBittenBoilerStallsAndTheDrillRepairsIt() {
        try (Expedition run = RunRules.scenario("boilers")) {
            RunRules.idle(run, 2);
            Prop b = props(run, "prop.boiler").getFirst();
            run.player().teleport(b.x(), b.y());
            press(run);
            pour(run, b, 220);
            healthy(run, 10);
            press(run);
            for (int i = 0; i < 400 && !props(run, "prop.boiler").getFirst().state().equals("broken"); i++) {
                if (run.enemies().size() < 12) {
                    run.swarm().spawn("enm.borer", b.x(), b.y());
                }
                // They would push somebody who just stands there out of the way.
                run.player().teleport(b.x(), b.y());
                healthy(run, 10);
            }
            assertEquals("broken", props(run, "prop.boiler").getFirst().state());
            run.targets().blast(new Blast(b.x(), b.y() - 8, 200, 0, 100_000, 0, false));
            healthy(run, 30);
            run.player().teleport(b.x(), b.y());
            for (int i = 0; i < 100; i++) {
                run.tick(new PlayerInput(PlayerInput.DRILL, b.x(), b.y() - 20));
                run.player().heal(100);
            }
            assertEquals("repair", run.channel().id());
            for (int i = 0; i < 90; i++) {
                run.tick(new PlayerInput(PlayerInput.DRILL, b.x(), b.y() - 20));
                run.player().heal(100);
            }
            assertEquals("work", props(run, "prop.boiler").getFirst().state());
        }
    }

    @Test
    void theCrucibleFillsWithMoltenGoldAndTakesSolidGoldAtHalfValue() {
        try (Expedition run = RunRules.scenario("crucible")) {
            healthy(run, 240);
            assertEquals(28 * 20, run.mission().done(), 28, "what was poured in, less what splashed");
            Prop vessel = props(run, "prop.crucible").getFirst();
            run.blast(new Blast(vessel.x() - 22, vessel.y() - 20, 18, 60, 400, 0, false));
            healthy(run, 12);
            assertEquals(Mat.BUILT_METAL, run.world().mat(vessel.x() - 23, vessel.y() - 20), "it cannot be broken");
            int before = run.mission().done();
            run.player().teleport(vessel.x() - 36, vessel.y());
            healthy(run, 2);
            assertEquals("Throw in solid gold, no bonus", run.focus().prompt());
            press(run);
            healthy(run, 10);
            int used = 60 - run.bag().count("res.gold");
            assertTrue(used >= (900 - before) / 8 - 1, "used " + used);
            assertEquals(RunPhase.SURGE, run.phase());
            assertEquals(900, run.mission().done());
        }
    }

    @Test
    void aPressTakesCoalOnlyAndNamesWhatWouldBurnInstead() {
        try (Expedition run = RunRules.scenario("boilers")) {
            RunRules.idle(run, 2);
            Prop b = props(run, "prop.boiler").getFirst();
            run.player().teleport(b.x(), b.y());
            run.loot().empty();
            run.loot().stow("res.coal", 3);
            run.loot().stow("res.gold", 40);
            run.loot().stow("res.iron", 7);
            RunRules.idle(run, 1);
            assertEquals("Put in coal, 8 missing", run.focus().prompt());
            press(run);
            assertEquals(Map.of("res.gold", 40, "res.iron", 7), run.bag().contents(), "coal only");
            assertEquals("Burn 6 iron instead of 3 coal", run.focus().prompt());
            // Whoever walks away and comes back is asked again.
            run.player().teleport(b.x() + 150, b.y());
            RunRules.idle(run, 2);
            run.player().teleport(b.x(), b.y());
            RunRules.idle(run, 2);
            assertEquals("Put in coal, 5 missing", run.focus().prompt());
            press(run);
            assertEquals(Map.of("res.gold", 40, "res.iron", 7), run.bag().contents());
            press(run);
            assertEquals(Map.of("res.gold", 40, "res.iron", 1), run.bag().contents(), "one kind in a press");
            assertEquals("Burn 4 gold instead of 2 coal", run.focus().prompt());
            press(run);
            assertEquals(Map.of("res.gold", 36, "res.iron", 1), run.bag().contents());

            String prompt = run.focus().prompt();
            assertTrue(prompt.matches("Needs water, \\d+ more: pour it with \\{UTILITY}"), prompt);
            RunRules.events(run);
            press(run);
            assertTrue(RunRules.noticed(run, "msg.needs_water"));
            assertEquals(36, run.bag().count("res.gold"));
        }
    }

    /** Ends The Pour and boards; returns the pay. */
    private static Map<String, Integer> paid(boolean molten) {
        try (Expedition run = RunRules.scenario("crucible")) {
            Prop vessel = props(run, "prop.crucible").getFirst();
            for (int x = vessel.x() - 80; x < vessel.x() + 80; x++) {
                for (int y = vessel.y() - 70; y < vessel.y() - 36; y++) {
                    if (run.world().mat(x, y) == Mat.MOLTEN_GOLD) {
                        run.world().put(x, y, Mat.AIR);
                    }
                }
            }
            run.loot().empty();
            run.player().teleport(vessel.x() - 36, vessel.y());
            healthy(run, 2);
            for (int i = 0; i < 40 && run.phase() != RunPhase.SURGE; i++) {
                if (molten) {
                    for (int x = vessel.x() - 10; x < vessel.x() + 10; x++) {
                        run.world().put(x, vessel.y() - 40, Mat.MOLTEN_GOLD);
                        run.world().put(x, vessel.y() - 41, Mat.MOLTEN_GOLD);
                    }
                } else {
                    run.loot().stow("res.gold", 30);
                    press(run);
                }
                healthy(run, 30);
                if (run.phase() != RunPhase.SURGE) {
                    assertTrue(molten ? !run.mission().task().contains("+0%") : run.mission().task().endsWith("Poured molten: +0% pay"),
                            run.mission().task());
                }
            }
            assertEquals(RunPhase.SURGE, run.phase());
            assertEquals(molten ? 0.5f : 0, run.contract().bonus(), 0.001f);
            RunRules.stand(run, 0);
            Prop ascender = props(run, "prop.ascender").getFirst();
            run.loot().empty();
            run.player().teleport(ascender.x(), ascender.y());
            press(run);
            for (int i = 0; i < 80 * 60; i++) {
                run.player().heal(100);
                run.command(new Command.PickCard(0));
                run.player().teleport(ascender.x(), ascender.y());
                RunRules.idle(run, 1);
            }
            press(run);
            assertEquals(RunPhase.EXTRACTED, run.phase());
            return run.summary().reward().units();
        }
    }

    @Test
    void goldPouredMoltenPaysUpToHalfMoreAndSolidGoldNothing() {
        Map<String, Integer> plain = ContractTypes.reward(new RunSpec(1, "msn.crucible", 2, "res.gold", 900, 1, false)).units();
        assertEquals(plain, paid(false));
        Map<String, Integer> more = paid(true);
        plain.forEach((id, n) -> assertEquals((int) Math.ceil(n * 1.5), more.get(id), id));
    }

    @Test
    void theQueenContractEndsWithHerDeath() {
        RunSpec spec = new RunSpec(1, "msn.queen", 4, "res.heartstone", 1, 1, false);
        try (Expedition run = Scenario.named("q", "").withWorld(new Arena()).withSpec(spec).start(1)) {
            RunRules.stand(run, 300);
            RunRules.idle(run, 2);
            assertEquals(0, run.mission().done());
            run.events().emit(new GameEvent.EnemyKilled("boss.mother_furnace", 0, 800, 300));
            RunRules.idle(run, 1);
            assertEquals(RunPhase.SURGE, run.phase());
            assertEquals(3, run.profile().hazardUnlocked());
        }
    }

    @Test
    void finishingAtHomeSkipsTheClimbAndLeavingTheBasePausesTheCharge() {
        try (Expedition run = RunRules.finale(false)) {
            healthy(run, 3);
            assertEquals(RunPhase.SIEGE, run.phase());
            assertEquals(100, run.siegeLeft(), 0.2f);
            assertEquals(DirectorView.Beat.SURGE, run.director().beat());
            healthy(run, 60);
            float left = run.siegeLeft();
            run.player().teleport(run.layout().baseX() + 230, run.layout().groundY());
            healthy(run, 60);
            assertEquals(left, run.siegeLeft(), 0.03f);
            assertEquals("Back to the base", run.mission().task());
        }
    }

    @Test
    void theFirstSiegeIsShortAlsoForWhoIsAlreadyHome() {
        try (Expedition run = RunRules.finale(true)) {
            healthy(run, 3);
            assertEquals(60, run.siegeLeft(), 0.2f);
        }
    }

    @Test
    void aSpentMountainGrowsANewVein() {
        Scenario yard = Scenarios.all().get("haul");
        try (Expedition run = yard.withSpec(new RunSpec(1, "msn.haul", 1, "res.coal", 60, 1, false)).start(3)) {
            // The gallery is 350 px deep in rock on one side, and there is no coal at all.
            run.player().teleport(run.layout().shaftX(), 680);
            healthy(run, 120);
            List<Marker> veins =
                    run.markers().stream().filter(m -> m.type().equals("vein")).toList();
            assertFalse(veins.isEmpty());
            int cells = 0;
            for (int i = 0; i < run.world().cells.length; i++) {
                cells += (run.world().cells[i] & 0xFF) == Mat.COAL ? 1 : 0;
            }
            assertTrue(cells >= 1.5 * 960, "enough for the quota: " + cells);
            float dx = veins.getFirst().x() - run.layout().shaftX();
            float dy = veins.getFirst().y() - 672;
            assertTrue(Math.sqrt(dx * dx + dy * dy) < 520);
            int known = veins.size();
            healthy(run, 300);
            assertEquals(known, run.markers().stream().filter(m -> m.type().equals("vein")).count(), "and then it stops");
        }
    }

    @Test
    void aHandMadeWorldWithoutVeinsIsLeftAlone() {
        try (Expedition run = RunRules.arena(Profile.fresh(1))) {
            RunRules.stand(run, 300);
            long before = run.world().hash();
            healthy(run, 200);
            assertEquals(before, run.world().hash());
        }
    }

    @Test
    void chestsShrinesAndGlowCapsGiveOnce() {
        try (Expedition run = RunRules.scenario("nuggets")) {
            Prop chest = props(run, "poi.cache").getFirst();
            run.player().teleport(chest.x(), chest.y());
            press(run);
            assertEquals("open", props(run, "poi.cache").getFirst().state());
            healthy(run, 90);
            int got = run.bag().count(chest.ref());
            assertEquals(Caches.ore(1).units(), got, "the bot and the bare key take the ore");
            press(run);
            healthy(run, 90);
            assertEquals(got, run.bag().count(chest.ref()));

            Prop shrine = props(run, "poi.shrine").getFirst();
            run.player().teleport(shrine.x(), shrine.y());
            freeFromGuardians(run, shrine);
            int level = run.level();
            press(run);
            assertTrue(run.paused());
            assertEquals(level, run.level(), "a card without a level");
            run.command(new Command.PickCard(0));
            assertFalse(run.paused());

            Prop cap = props(run, "prop.glowcap").getFirst();
            healthy(run, 70);
            run.player().damage(1, Damage.of(40, Damage.Kind.CRUSH, 0));
            float hurt = run.player().health();
            run.player().teleport(cap.x(), cap.y());
            RunRules.idle(run, 30);
            assertEquals(hurt + 20, run.player().health(), 0.01f);
        }
    }

    /** Kills them, and passes on the cards that come of it. */
    private static void freeFromGuardians(Expedition run, Prop shrine) {
        for (int i = 0; i < 40; i++) {
            for (EnemyView e : run.enemies()) {
                run.swarm().damage(e.id(), Damage.of(9999, Damage.Kind.CRUSH, 0));
            }
            run.command(new Command.SkipCards());
            run.player().teleport(shrine.x(), shrine.y());
            run.player().shield(1);
            RunRules.idle(run, 1);
        }
        run.command(new Command.SkipCards());
        RunRules.idle(run, 1);
    }

    @Test
    void aCacheGivesOneOfThreeThings() {
        for (int choice = 0; choice < Caches.CHOICES; choice++) {
            try (Expedition run = RunRules.scenario("nuggets")) {
                Prop chest = props(run, "poi.cache").getFirst();
                run.command(new Command.OpenCache(chest.id(), choice));
                RunRules.idle(run, 1);
                assertTrue(RunRules.noticed(run, "msg.not_ready"), "out of reach");
                run.player().teleport(chest.x(), chest.y());
                run.player().damage(1, Damage.of(50, Damage.Kind.CRUSH, 0));
                RunRules.idle(run, 1);
                run.command(new Command.OpenCache(chest.id(), 7));
                RunRules.idle(run, 1);
                assertEquals("idle", props(run, "poi.cache").getFirst().state(), "there is no such choice");
                int iron = run.bag().count(chest.ref());
                run.command(new Command.OpenCache(chest.id(), choice));
                RunRules.idle(run, 1);
                assertEquals("open", props(run, "poi.cache").getFirst().state());
                assertEquals(choice == Caches.CARD, !run.offer().isEmpty());
                assertEquals(choice == Caches.REST, run.player().health() == run.player().maxHealth());
                run.command(new Command.SkipCards());
                run.command(new Command.OpenCache(chest.id(), choice));
                healthy(run, 90);
                assertEquals(choice == Caches.ORE ? 45 : 0, run.bag().count(chest.ref()) - iron, "and only once");
            }
        }
    }

    @Test
    void aGuardianKeepsTheShrineShutUntilItIsGoneOrFarAway() {
        try (Expedition run = RunRules.scenario("nuggets")) {
            Prop shrine = props(run, "poi.shrine").getFirst();
            run.player().teleport(shrine.x(), shrine.y());
            RunRules.idle(run, 1);
            for (int i = 0; i < 60 && run.enemies().isEmpty(); i++) {
                RunRules.idle(run, 1);
            }
            assertEquals("The guardian wards it", run.focus().prompt());
            press(run);
            assertTrue(RunRules.noticed(run, "msg.guardian"));
            assertFalse(run.paused());
            freeFromGuardians(run, shrine);
            assertEquals("Touch the shrine", run.focus().prompt());
            press(run);
            assertEquals(3, run.offer().size());
            assertTrue(run.offer().stream().allMatch(c -> Upgrades.ALL.get(c.upgradeId()).rarity() != UpgradeDef.Rarity.COMMON));
            assertEquals("open", props(run, "poi.shrine").getFirst().state());
        }
    }

    @Test
    void theTideNeedsAboutFortySecondsToReachWhoStaysAndHoldsOnceForHim() {
        try (Expedition run = RunRules.scenario("tide")) {
            healthy(run, 3);
            assertEquals(1024, run.tideY());
            healthy(run, 24 * 60);
            assertEquals(1024, run.tideY(), "it waits first");
            healthy(run, 13 * 60);
            int close = run.tideY();
            assertTrue(close > 780 && close < 900, "at " + close);
            healthy(run, 8 * 60);
            assertTrue(run.tideY() > 680, "slow when close, and held once for a player who does not get away, at " + run.tideY());
            healthy(run, 45 * 60);
            assertEquals(576, run.tideY());
            assertEquals(Mat.LAVA, run.world().mat(run.layout().shaftX(), 600));
            assertEquals(Mat.STONE, run.world().mat(200, 900), "rock stays");
        }
    }
}
