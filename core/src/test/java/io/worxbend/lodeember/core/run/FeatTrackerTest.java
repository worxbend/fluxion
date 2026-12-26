package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Feats, the records behind them, and what the dead leave behind. */
class FeatTrackerTest {
    private static final RunSpec HAUL = new RunSpec(1, "msn.haul", 2, "res.gold", 40, 3, false);

    private static Expedition start(Profile p) {
        Expedition run = Scenario.named("test", "").withWorld(new Arena()).withProfile(p).withSpec(HAUL).start(1);
        RunRules.idle(run, 1);
        return run;
    }

    private static FeatView view(Expedition run, String id) {
        return run.feats().stream().filter(v -> v.id().equals(id)).findFirst().orElseThrow();
    }

    /** Kills in a row, with the drill in hand; they go on with those of the last seconds. */
    private static void chain(Expedition run, int kills) {
        RunRules.hold(run, PlayerInput.DRILL, 1);
        for (int i = 0; i < kills; i++) {
            run.events().emit(new GameEvent.EnemyKilled("enm.skitterling", 0, 0, 0));
        }
    }

    private static void dig(Expedition run, int cells) {
        run.events().emit(new GameEvent.Dug(Mat.LOAM, cells, 0, 0));
    }

    private static long told(List<GameEvent> events, String feat) {
        return events.stream().filter(new GameEvent.Notice("msg.joy." + feat)::equals).count();
    }

    @Test
    void totalsGrowOverTwoRunsAndALostOneCountsToo() {
        Profile after;
        try (Expedition run = start(Profile.fresh(1))) {
            dig(run, 120);
            chain(run, 10);
            RunRules.idle(run, 1);
            assertEquals(120, view(run, "feat.dig").done());
            assertEquals(0, view(run, "feat.dig").before());
            assertFalse(run.profile().records().containsKey("sum.cells"), "only at the end");
            run.player().damage(TargetGroup.PLAYER, Damage.of(9999, Damage.Kind.FIRE, 1));
            RunRules.idle(run, 3);
            assertEquals(RunPhase.FAILED, run.phase());
            assertEquals(120, view(run, "feat.dig").done(), "not counted twice");
            after = run.profile();
        }
        assertEquals(120, after.records().get("sum.cells"));
        assertEquals(10, after.records().get("top.chain"));
        try (Expedition run = start(after)) {
            RunRules.events(run);
            assertEquals(120, view(run, "feat.dig").before());
            dig(run, 79);
            chain(run, 5);
            RunRules.idle(run, 1);
            assertFalse(view(run, "feat.dig").finished());
            int iron = run.profile().banked("res.iron");
            dig(run, 1);
            RunRules.idle(run, 5);
            assertTrue(view(run, "feat.dig").fresh());
            assertEquals(iron + 20, run.profile().banked("res.iron"));
            List<GameEvent> events = RunRules.events(run);
            assertEquals(1, told(events, "feat.dig"));
            assertEquals(1, events.stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals("sfx.feat")).count());
            assertEquals(1, run.profile().records().get("feat.dig"));
            assertEquals(5, run.marks().get("chain"));
            assertFalse(run.marks().containsKey("best.chain"));
            chain(run, 15);
            run.command(new Command.Abandon());
            RunRules.idle(run, 1);
            assertEquals(RunPhase.ABANDONED, run.phase());
            assertEquals(10, run.marks().get("best.chain"), "the record it beat");
            assertTrue(view(run, "feat.chain").fresh(), "also in the last tick");
            after = run.profile();
        }
        assertEquals(200, after.records().get("sum.cells"));
        assertEquals(20, after.records().get("top.chain"));
        try (Expedition run = start(after)) {
            dig(run, 500);
            RunRules.idle(run, 2);
            assertTrue(view(run, "feat.dig").finished());
            assertFalse(view(run, "feat.dig").fresh());
            assertEquals(0, told(RunRules.events(run), "feat.dig"), "once in a career");
        }
    }

    @Test
    void aWonContractSettlesWhatOnlyTheEndCanTell() {
        try (Expedition run = start(Profile.fresh(1))) {
            run.loot().stow("res.gold", 40);
            RunRules.idle(run, 2);
            assertEquals(RunPhase.SIEGE, run.phase());
            Prop ascender = run.props().stream().filter(o -> o.type().equals("prop.ascender")).findFirst().orElseThrow();
            for (int i = 0; i < 101 * 60; i++) {
                run.player().heal(100);
                run.player().shield(1);
                run.command(new Command.SkipCards());
                run.player().teleport(ascender.x(), ascender.y());
                RunRules.idle(run, 1);
            }
            run.command(new Command.SkipCards());
            RunRules.hold(run, PlayerInput.INTERACT, 1);
            assertEquals(RunPhase.EXTRACTED, run.phase());
            assertTrue(view(run, "feat.win").fresh());
            assertTrue(view(run, "feat.hazard").fresh());
            assertTrue(view(run, "feat.pacifist").fresh(), "nobody fired");
            assertEquals(1, view(run, "feat.tiers").done());
            assertFalse(view(run, "feat.close").finished());
            assertEquals(run.bank().broughtHome(), run.profile().records().get("top.home"));
            assertEquals(run.bank().broughtHome(), run.profile().records().get("sum.banked"));
        }
    }

    @Test
    void whatAFeatPaidStaysAfterTheHearthHasGrown() {
        try (Expedition run = start(Profile.fresh(1).withBuildings(Map.of("bld.hearth", 2)).withRecord("sum.kills", 2499))) {
            chain(run, 1);
            RunRules.idle(run, 1);
            assertEquals(Map.of("res.iron", 60), view(run, "feat.exterminator").paid().units());
            run.bank().change(run.profile().withBuildings(Map.of("bld.hearth", 3)));
            assertEquals(Map.of("res.iron", 60), view(run, "feat.exterminator").paid().units());
            assertEquals(Map.of(), view(run, "feat.queen").paid().units());
        }
    }

    @Test
    void aGateThatIsCrankedAgainIsNoNewGate() {
        try (Expedition run = start(Profile.fresh(1))) {
            run.events().emit(new GameEvent.GatePowered("gate.t1_a"));
            RunRules.idle(run, 1);
            run.gateSystem().powerDown();
            run.events().emit(new GameEvent.GatePowered("gate.t1_a"));
            RunRules.idle(run, 1);
            assertEquals(1, view(run, "feat.gates").done());
            long before = run.hash();
            run.events().emit(new GameEvent.GatePowered("gate.t2_a"));
            assertTrue(before != run.hash());
            RunRules.idle(run, 1);
            assertEquals(2, view(run, "feat.gates").done());
        }
    }

    @Test
    void aShotIsAShot() {
        try (Expedition run = start(Profile.fresh(1))) {
            RunRules.stand(run, 260);
            RunRules.hold(run, PlayerInput.FIRE, 30);
            long before = run.hash();
            assertTrue(run.player().weapons().getFirst().ammo() < run.player().weapons().getFirst().magazine());
            run.command(new Command.Abandon());
            RunRules.idle(run, 1);
            assertFalse(run.profile().records().containsKey("sum.no_shots"));
            assertTrue(before != run.hash());
        }
    }

    @Test
    void anOldSaveIsPaidForWhatItHas() {
        Profile old = new Profile(Map.of(), Map.of("bld.hearth", 3), Set.of(), Map.of("slot.0", "wpn.rivet_gun"), 7, 12, 8, 2,
                Set.of(), 5);
        try (Expedition run = start(old)) {
            assertTrue(view(run, "feat.win").finished());
            assertTrue(view(run, "feat.building").finished());
            assertTrue(view(run, "feat.hearth_3").finished());
            assertFalse(view(run, "feat.hearth_5").finished());
        }
    }

    @Test
    void twoLodebacksCarrySomethingRareAndEveryKindIsNewOnce() {
        try (Expedition run = start(Profile.fresh(1))) {
            RunRules.stand(run, 260);
            RunRules.events(run);
            int hands = 0;
            for (int i = 0; i < 3; i++) {
                int id = run.swarm().spawn(Bounties.LODEBACK, run.layout().baseX() + 420, run.layout().groundY());
                run.swarm().damage(id, Damage.of(99_999, Damage.Kind.BULLET, 0));
                RunRules.idle(run, 1);
                while (!run.offer().isEmpty()) {
                    hands++;
                    run.command(new Command.SkipCards());
                }
            }
            assertEquals(Bounties.RARE, hands);
            List<GameEvent> events = RunRules.events(run);
            assertEquals(2, events.stream().filter(new GameEvent.Notice("msg.joy.lodeback")::equals).count());
            assertEquals(1, events.stream().filter(new GameEvent.Notice("msg.joy.seen.enm.lodeback")::equals).count());
            assertEquals(1, run.profile().records().get("seen.enm.lodeback"));
            assertTrue(EnemyTypes.ALL.has(Bounties.LODEBACK));
        }
    }
}
