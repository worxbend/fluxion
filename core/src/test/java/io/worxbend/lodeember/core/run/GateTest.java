package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.scenario.Scenarios;
import org.junit.jupiter.api.Test;

/** Finding, powering and using gates, and the recall. The yard has one gate, in its gallery. */
class GateTest {
    private static GateView gate(Expedition run, String id) {
        return run.gates().stream().filter(g -> g.id().equals(id)).findFirst().orElseThrow();
    }

    /** At the foot of the shaft, 150 px from the gate. */
    private static Expedition yard() {
        return yard(false);
    }

    private static Expedition yard(boolean first) {
        Expedition run = Scenarios.all().get("nuggets").withSpec(new RunSpec(1, "msn.haul", 1, "res.iron", 120, 1, first)).start(1);
        run.player().teleport(run.layout().shaftX(), 680);
        return run;
    }

    @Test
    void aGateIsFoundFedAndTakesThePlayerHomeAndBack() {
        try (Expedition run = yard()) {
            assertFalse(gate(run, "gate.t1_a").found());
            RunRules.idle(run, 2);
            assertTrue(gate(run, "gate.t1_a").found());
            GateView g = gate(run, "gate.t1_a");
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.not_ready"), "too far away");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 1);
            assertEquals("prop.gate", run.focus().type());
            assertEquals(g.id(), run.focus().ref());
            run.command(new Command.FuelGate(g.id(), "res.coal"));
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.cannot_pay"));
            run.loot().stow("res.coal", 12);
            run.command(new Command.FuelGate(g.id(), "res.coal"));
            RunRules.idle(run, 1);
            assertTrue(gate(run, g.id()).powered());
            assertEquals(2, run.bag().count("res.coal"), "coal counts double");

            run.command(new Command.Teleport("gate.base"));
            RunRules.idle(run, 30);
            assertEquals("teleport", run.channel().id());
            RunRules.idle(run, 65);
            assertTrue(run.atBase());
            assertTrue(RunRules.events(run).contains(new GameEvent.Teleported("gate.base")));
            run.command(new Command.Teleport(g.id()));
            RunRules.idle(run, 100);
            assertTrue(run.atBase(), "8 s to cool down");
            RunRules.idle(run, 8 * 60);
            run.command(new Command.Teleport(g.id()));
            RunRules.idle(run, 100);
            assertFalse(run.atBase());
        }
    }

    @Test
    void theGuildPaysForTheFirstGateOfAFirstExpedition() {
        try (Expedition run = yard(true)) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 1);
            run.loot().take("res.iron", run.bag().count("res.iron"));
            assertTrue(run.gateGift());
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            RunRules.idle(run, 1);
            assertTrue(gate(run, g.id()).powered(), "with an empty bag too");
            assertFalse(run.gateGift());
        }
        try (Expedition run = yard(true)) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 120);
            int more = 50 - run.bag().count("res.iron");
            run.loot().stow("res.iron", more);
            RunRules.idle(run, 1);
            int had = run.bag().count("res.iron");
            int quota = run.mission().done();
            assertTrue(had >= 50 && quota >= 50, had + " and " + quota);
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            RunRules.idle(run, 1);
            assertTrue(gate(run, g.id()).powered());
            assertEquals(had, run.bag().count("res.iron"));
            assertEquals(quota, run.mission().done());
            // Dark again, it stands for a second gate.
            ((GateSystem) run.gateNetwork()).powerDown();
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            RunRules.idle(run, 1);
            assertTrue(gate(run, g.id()).powered());
            assertEquals(had - 20, run.bag().count("res.iron"));
            assertEquals(quota - 20, run.mission().done());
        }
    }

    @Test
    void aGateOffersFuelOnlyWhileItTakesIt() {
        RunSpec small = new RunSpec(1, "msn.haul", 1, "res.iron", 40, 1, true);
        try (Expedition run = Scenarios.all().get("nuggets").withSpec(small).start(1)) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 1);
            assertEquals("Wake the gate: the guild pays", run.focus().prompt());
            run.loot().stow("res.iron", 40);
            RunRules.idle(run, 2);
            assertEquals(RunPhase.SURGE, run.phase());
            RunRules.idle(run, 1);
            assertEquals("Stand by to crank the gate", run.focus().prompt());
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            RunRules.idle(run, 1);
            assertFalse(gate(run, g.id()).powered(), "nobody pays in the surge");
        }
    }

    @Test
    void crankingTheFirstGateUsesUpTheGift() {
        try (Expedition run = yard(true)) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 21 * 60);
            assertTrue(gate(run, g.id()).powered());
            assertFalse(run.gateGift());
        }
    }

    @Test
    void anOrdinaryExpeditionPaysForItsFirstGate() {
        try (Expedition run = yard()) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 120);
            run.loot().stow("res.iron", 30);
            int had = run.bag().count("res.iron");
            assertFalse(run.gateGift());
            long before = run.hash();
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            RunRules.idle(run, 1);
            assertTrue(gate(run, g.id()).powered());
            assertTrue(run.bag().count("res.iron") < had, "paid");
            assertTrue(before != run.hash());
        }
    }

    @Test
    void damageBreaksTheJourney() {
        try (Expedition run = yard()) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 2);
            run.loot().stow("res.iron", 20);
            run.command(new Command.Teleport("gate.base"));
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.not_ready"), "it has no power");
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            run.command(new Command.Teleport("gate.base"));
            RunRules.idle(run, 60);
            run.player().damage(1, Damage.of(1, Damage.Kind.MELEE, 0));
            RunRules.idle(run, 120);
            assertFalse(run.atBase());
            assertEquals(null, run.channel());
        }
    }

    @Test
    void aBiteDoesNotKeepABeginnerFromTheFirstTripHome() {
        try (Expedition run = yard(true)) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 2);
            run.command(new Command.FuelGate(g.id(), "res.iron"));
            run.command(new Command.Teleport("gate.base"));
            RunRules.idle(run, 60);
            run.player().damage(1, Damage.of(1, Damage.Kind.MELEE, 0));
            RunRules.idle(run, 120);
            assertTrue(run.atBase());
        }
    }

    @Test
    void crankingKeepsItsProgress() {
        try (Expedition run = yard()) {
            GateView g = gate(run, "gate.t1_a");
            run.player().teleport(g.x() + 30, g.y());
            RunRules.idle(run, 10 * 60);
            float half = gate(run, g.id()).crank01();
            assertEquals(0.46f, half, 0.03f);
            assertEquals("crank", run.channel().id());
            run.player().teleport(run.layout().shaftX(), g.y());
            RunRules.idle(run, 120);
            assertEquals(half, gate(run, g.id()).crank01(), 0.001f);
            run.player().teleport(g.x(), g.y());
            RunRules.idle(run, 12 * 60);
            assertTrue(gate(run, g.id()).powered());
        }
    }

    @Test
    void recallCostsHalfTheBagAndIsBrokenByDamage() {
        try (Expedition run = yard()) {
            run.loot().stow("res.iron", 11);
            RunRules.hold(run, PlayerInput.RECALL, 200);
            assertEquals("recall", run.channel().id());
            run.player().damage(1, Damage.of(1, Damage.Kind.MELEE, 0));
            RunRules.hold(run, PlayerInput.RECALL, 200);
            assertFalse(run.atBase());
            RunRules.hold(run, PlayerInput.RECALL, 110);
            assertTrue(run.atBase());
            assertEquals(5, run.bag().count("res.iron"));
            assertEquals(180, run.recallWait(), 1);
        }
    }

    @Test
    void theSurgeTakesPowerFuelAndRecall() {
        try (Expedition run = RunRules.scenario("tide")) {
            run.loot().stow("res.coal", 20);
            RunRules.idle(run, 3);
            run.command(new Command.FuelGate("gate.t1_a", "res.coal"));
            RunRules.idle(run, 1);
            assertTrue(RunRules.noticed(run, "msg.gate_unpowered"));
            assertEquals(20, run.bag().count("res.coal"));
            RunRules.hold(run, PlayerInput.RECALL, 320);
            assertFalse(run.atBase());
        }
    }

    @Test
    void aRelayIsPoweredAtOnceAndGoesWithItsStructure() {
        try (Expedition run = yard()) {
            run.gateNetwork().addRelay(700, 680);
            assertTrue(gate(run, "gate.relay").powered());
            run.events().emit(new GameEvent.StructureLost(1000, "str.relay_gate", 690, 656));
            assertEquals(2, run.gates().size());
        }
    }

    @Test
    void waterDoesNotStayInAGateRoom() {
        try (Expedition run = yard()) {
            GateView g = gate(run, "gate.t1_a");
            for (int y = g.y() - 20; y < g.y(); y++) {
                run.world().put(g.x(), y, io.worxbend.lodeember.core.cell.Mat.WATER);
            }
            RunRules.idle(run, 60);
            for (int x = g.x() - 32; x < g.x() + 32; x++) {
                assertEquals(0, run.world().mat(x, g.y() - 1));
            }
        }
    }
}
