package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Commissions;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SideJob;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** What the guild asks for besides the contracts. */
class CommissionsTest {
    private static final RunSpec HAUL = new RunSpec(1, "msn.haul", 2, "res.gold", 40, 1, false, Conditions.GASSY);

    /** Everything before these is done, so they are the active ones. */
    private static Profile upTo(String id, int hearth) {
        Profile p = Profile.fresh(1).withBuildings(Map.of("bld.hearth", hearth));
        for (Commissions.Commission c : Commissions.ALL.all()) {
            if (c.id().equals(id)) {
                break;
            }
            p = p.withRecord(c.id(), 1);
        }
        return p;
    }

    private static Expedition start(Profile p) {
        Expedition run = Scenario.named("test", "").withWorld(new Arena()).withProfile(p).withSpec(HAUL).start(1);
        RunRules.idle(run, 1);
        return run;
    }

    private static CommissionView view(Expedition run, String id) {
        return run.commissions().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void threeAreActiveInOrderAndOnlyThoseTheHearthAllows() {
        List<String> first = Commissions.active(Profile.fresh(1)).stream().map(Commissions.Commission::id).toList();
        assertEquals(List.of("com.home", "com.side_job", "com.caches"), first);
        assertEquals(List.of("com.home", "com.caches", "com.shrine"), Commissions.active(Profile.fresh(1).withRecord("com.side_job", 1))
                .stream().map(Commissions.Commission::id).toList());
        assertTrue(Commissions.active(upTo("com.on_foot", 1)).stream().allMatch(c -> c.hearth() == 1));
        assertEquals("com.quench", Commissions.active(upTo("com.quench", 4)).getFirst().id());
        assertTrue(Commissions.active(upTo("com.quench", 3)).isEmpty());
        assertEquals(12, Commissions.ALL.all().size());
    }

    @Test
    void oneThatIsDonePaysAnnouncesItselfAndIsRemembered() {
        try (Expedition run = start(Profile.fresh(1))) {
            RunRules.events(run);
            Map<String, Integer> before = run.profile().bank();
            run.loot().stow("res.iron", 90);
            run.bank().bringHome(Map.of("res.coal", 249));
            RunRules.idle(run, 1);
            assertFalse(view(run, "com.home").finished());
            assertEquals(249, view(run, "com.home").done());
            run.bank().bringHome(Map.of("res.coal", 6));
            RunRules.idle(run, 3);
            assertTrue(view(run, "com.home").finished());
            assertEquals(250, view(run, "com.home").done());
            assertEquals(3, run.commissions().size(), "the next one waits for the next expedition");
            List<GameEvent> events = RunRules.events(run);
            assertEquals(1, events.stream().filter(new GameEvent.Notice("msg.com.home")::equals).count());
            assertEquals(1, events.stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals("sfx.commission")).count());
            assertEquals(1, run.profile().records().get("com.home"));
            assertEquals(before.getOrDefault("res.iron", 0) + 60 + RunRules.feats(run, "res.iron"), run.profile().banked("res.iron"));
            assertEquals(before.getOrDefault("res.coal", 0) + 255 + 30 + RunRules.feats(run, "res.coal"), run.profile().banked("res.coal"));
        }
    }

    @Test
    void goldBlastsAndFireAreCounted() {
        try (Expedition run = start(upTo("com.melt_gold", 3))) {
            assertEquals(List.of("com.melt_gold", "com.blast", "com.fire"), run.commissions().stream().map(CommissionView::id).toList());
            for (int i = 0; i < 40 * 16; i++) {
                run.events().emit(new GameEvent.Reaction(CellEvents.Type.ORE_MELTED, 10, 10, Mat.GOLD));
                run.events().emit(new GameEvent.Reaction(CellEvents.Type.ORE_MELTED, 10, 10, Mat.RIMEGLASS));
            }
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
            assertTrue(view(run, "com.melt_gold").finished());
            assertEquals(30, run.profile().banked("res.gold"), "gold too from Hearth 3");

            int x = run.layout().baseX() + 420;
            int y = run.layout().groundY();
            run.player().teleport(x - 160, y);
            for (int i = 0; i < 8; i++) {
                assertTrue(run.swarm().spawn("enm.skitterling", x + i * 5, y) != 0);
            }
            run.events().emit(new GameEvent.Exploded(x + 200, y, 20));
            RunRules.idle(run, 1);
            assertEquals(0, view(run, "com.blast").done());
            for (EnemyView e : run.enemies()) {
                run.swarm().damage(e.id(), Damage.of(999, Damage.Kind.BLAST, 0));
            }
            run.events().emit(new GameEvent.Exploded(x + 17, y, 20));
            RunRules.idle(run, 1);
            assertEquals(8, view(run, "com.blast").done());

            for (int i = 0; i < 90 && view(run, "com.fire").done() == 0; i++) {
                run.command(new Command.SkipCards());
                run.player().shield(1);
                RunRules.idle(run, 1);
            }
            int before = view(run, "com.fire").done();
            int id = run.swarm().spawn("enm.skitterling", x, y);
            run.swarm().damage(id, new Damage(999, Damage.Kind.FIRE, 0, 0, 0, Status.BURNING, 0));
            id = run.swarm().spawn("enm.skitterling", x, y);
            run.swarm().damage(id, Damage.of(999, Damage.Kind.BULLET, 0));
            assertEquals(before + 1, view(run, "com.fire").done());
        }
    }

    @Test
    void aContractWonWellSettlesSeveralAtOnce() {
        Profile p = Profile.fresh(1).withBuildings(Map.of("bld.hearth", 2)).withRecord("com.home", 1).withRecord("com.caches", 1)
                .withRecord("com.shrine", 1).withRecord("com.melt_gold", 1).withRecord("com.blast", 1).withRecord("com.fire", 1);
        try (Expedition run = Scenario.named("test", "").withWorld(new Arena()).withProfile(p).withSpec(HAUL).start(1)) {
            assertEquals(List.of("com.side_job", "com.unhurt", "com.quick"), run.commissions().stream().map(CommissionView::id).toList());
            SideJob side = SideJob.of(run.spec());
            run.bank().bringHome(Map.of(side.resourceId(), side.units()));
            run.loot().stow("res.gold", 40);
            RunRules.idle(run, 2);
            assertEquals(RunPhase.SIEGE, run.phase());
            Prop ascender = run.props().stream().filter(o -> o.type().equals("prop.ascender")).findFirst().orElseThrow();
            for (int i = 0; i < 101 * 60; i++) {
                run.player().heal(100);
                run.command(new Command.SkipCards());
                run.player().teleport(ascender.x(), ascender.y());
                RunRules.idle(run, 1);
            }
            RunRules.hold(run, PlayerInput.INTERACT, 1);
            assertEquals(RunPhase.EXTRACTED, run.phase());
            assertTrue(run.commissions().stream().allMatch(CommissionView::finished), run.commissions().toString());
            Map<String, Integer> records = run.profile().records();
            assertEquals(1, records.get("won.cond.gassy"));
            assertEquals(run.tick() / 60, (long) records.get("best.msn.haul.2.1"));
            assertEquals(9, Commissions.finished(run.profile()));
        }
    }

    @Test
    void theGuildThanksWithARerollAndLaterWithACard() {
        try (Expedition few = start(upTo("com.shrine", 1)); Expedition four = start(upTo("com.unhurt", 1));
                Expedition eight = start(upTo("com.quick", 1))) {
            assertEquals(1, few.rerollsLeft());
            assertEquals(2, four.rerollsLeft());
            for (Expedition run : List.of(four, eight)) {
                run.player().teleport(run.layout().baseX() + 260, run.layout().groundY());
                RunRules.idle(run, 2);
                assertEquals(RunPhase.OBJECTIVE, run.phase());
            }
            assertTrue(four.offer().isEmpty());
            assertEquals(3, eight.offer().size());
            assertEquals(1, eight.level());
            eight.command(new Command.PickCard(0));
            RunRules.idle(eight, 30);
            assertTrue(eight.offer().isEmpty(), "once");
        }
    }
}
