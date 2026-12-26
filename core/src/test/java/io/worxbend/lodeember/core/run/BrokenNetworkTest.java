package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.LayeredWorldGen;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Gates under {@code cond.broken_gates}, in a real mountain. */
class BrokenNetworkTest {
    private static final RunSpec SPEC = new RunSpec(1, "msn.haul", 3, "res.rimeglass", 30, 1, false, Conditions.BROKEN_GATES);

    private static Expedition start() {
        return Scenario.named("test", "").withWorld(new LayeredWorldGen()).withSpec(SPEC).start(3);
    }

    private static GateView gate(Expedition run, String id) {
        return run.gates().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    /** Nobody gets hurt while he works. */
    private static void crank(Expedition run, String id) {
        GateView g = gate(run, id);
        for (int i = 0; i < 25 * 60 && !gate(run, id).powered(); i++) {
            run.player().teleport(g.x(), g.y());
            run.player().shield(1);
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
        }
        assertTrue(gate(run, id).powered(), id + " can be cranked");
    }

    private static void wait(Expedition run, int ticks) {
        for (int i = 0; i < ticks; i++) {
            run.player().shield(1);
            run.command(new Command.SkipCards());
            RunRules.idle(run, 1);
        }
    }

    @Test
    void aGateTakesNoFuelAndBeforeTheSurgeLeadsAnywhere() {
        try (Expedition run = start()) {
            GateView g = gate(run, "gate.t3_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 2);
            run.loot().stow("res.coal", 25);
            RunRules.events(run);
            run.command(new Command.FuelGate(g.id(), "res.coal"));
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.network_broken"));
            assertEquals(25, run.bag().count("res.coal"));
            assertFalse(gate(run, g.id()).powered());
            crank(run, g.id());
            run.command(new Command.Teleport("gate.base"));
            wait(run, 100);
            assertTrue(run.atBase());
        }
    }

    @Test
    void inTheSurgeAGateLeadsOneLayerUpAndAllOfThemLeadHome() {
        try (Expedition run = start()) {
            run.player().teleport(gate(run, "gate.t3_b").x(), gate(run, "gate.t3_b").y());
            RunRules.idle(run, 2);
            run.loot().stow("res.rimeglass", 30);
            RunRules.idle(run, 2);
            assertEquals(RunPhase.SURGE, run.phase());
            String here = "gate.t3_b";
            List<String> way = new ArrayList<>();
            for (int hop = 0; hop < 5 && !run.atBase(); hop++) {
                crank(run, here);
                int y = gate(run, here).y();
                String next = run.gates().stream().filter(g -> g.powered() && g.y() < y && !g.id().equals("gate.base")).map(GateView::id)
                        .findFirst().orElse("gate.base");
                if (!next.equals("gate.base")) {
                    RunRules.events(run);
                    run.command(new Command.Teleport("gate.base"));
                    RunRules.idle(run, 1);
                    assertTrue(RunRules.noticed(run, "msg.gate_too_far"));
                }
                wait(run, 9 * 60);
                run.player().teleport(gate(run, here).x(), gate(run, here).y());
                run.command(new Command.Teleport(next));
                wait(run, 100);
                way.add(next);
                here = next;
            }
            assertTrue(run.atBase(), way.toString());
            assertEquals(3, way.size(), way.toString());
            assertTrue(way.get(0).startsWith("gate.t2") && way.get(1).startsWith("gate.t1"), way.toString());
        }
    }

    @Test
    void whatTheTideHasTakenIsSkipped() {
        try (Expedition run = start()) {
            GateView g = gate(run, "gate.t2_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 2);
            run.loot().stow("res.rimeglass", 30);
            RunRules.idle(run, 2);
            crank(run, g.id());
            long lit = run.gates().stream().filter(GateView::powered).count();
            assertEquals(3, lit, "this one, the base, and the one above");
            assertTrue(run.gates().stream().filter(GateView::powered).anyMatch(v -> v.id().startsWith("gate.t1")));
        }
    }
}
