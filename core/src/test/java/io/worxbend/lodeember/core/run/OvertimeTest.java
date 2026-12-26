package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** One more shift after the siege: more pay for more danger, as often as the player likes. */
class OvertimeTest {
    private static final RunSpec SPEC = new RunSpec(1, "msn.haul", 1, "res.iron", 40, 1, false);
    private static final int BELL = Base.ASCENDER + PhaseSystem.BELL;

    private final List<GameEvent> events = new ArrayList<>();
    private int offers;

    /** A run whose siege has been held. */
    private Expedition held(RunSpec spec) {
        Expedition run = Scenario.named("test", "").withWorld(new Arena()).withSpec(spec).start(1);
        run.loot().stow("res.iron", spec.target());
        RunRules.idle(run, 2);
        assertEquals(RunPhase.SIEGE, run.phase());
        fight(run, 101);
        assertEquals(0, run.siegeLeft());
        return run;
    }

    /** Stands by the Ascender, kills whatever comes and takes every card. */
    private void fight(Expedition run, float seconds) {
        for (int i = 0; i < seconds * 60; i++) {
            if (!run.offer().isEmpty()) {
                offers++;
                run.command(new Command.PickCard(0));
            }
            RunRules.stand(run, Base.ASCENDER);
            RunRules.idle(run, 1);
            run.enemies().stream().map(EnemyView::id).toList()
                    .forEach(id -> run.swarm().damage(id, Damage.of(100_000, Damage.Kind.BULLET, 0)));
            run.player().heal(100);
            run.drain(events::add);
        }
    }

    private static Prop bell(Expedition run) {
        return run.props().stream().filter(p -> p.type().equals("prop.bell")).findFirst().orElse(null);
    }

    private void press(Expedition run, int at) {
        while (!run.offer().isEmpty()) {
            run.command(new Command.PickCard(0));
        }
        RunRules.stand(run, at);
        RunRules.idle(run, 1);
        RunRules.hold(run, PlayerInput.INTERACT, 1);
        run.drain(events::add);
    }

    private void shifts(Expedition run, int n) {
        for (int i = 0; i < n; i++) {
            press(run, BELL);
            assertTrue(run.shift() > 0 && run.siegeLeft() > 29, "shift " + run.shift());
            fight(run, PhaseSystem.SHIFT + 0.5f);
            assertEquals(0, run.shift());
        }
    }

    @Test
    void everyFinishedShiftAddsToThePay() {
        try (Expedition run = held(SPEC)) {
            shifts(run, 3);
            press(run, Base.ASCENDER);
            assertEquals(RunPhase.EXTRACTED, run.phase());
            Cost pay = ContractTypes.reward(SPEC);
            assertEquals(pay.plus(pay.times(0.45f)), run.summary().reward());
            assertEquals(ContractTypes.seals(SPEC), run.summary().seals(), "no more Seals");
        }
    }

    @Test
    void theEndOfAShiftSaysWhichItWas() {
        try (Expedition run = held(SPEC)) {
            events.clear();
            offers = 0;
            shifts(run, 2);
            assertEquals(List.of(1f, 2f), events.stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals("vfx.shift_done"))
                    .map(e -> ((GameEvent.Cue) e).strength()).toList());
            assertEquals(2, events.stream().filter(new GameEvent.Notice("msg.joy.shift")::equals).count());
            assertTrue(offers >= 1 || !run.offer().isEmpty(), "a card after the second shift");
        }
    }

    @Test
    void buildingsAreSilentWhileThereIsAFight() {
        try (Expedition run = held(SPEC)) {
            assertTrue(buildings(run) > 5, "between shifts");
            press(run, BELL);
            assertTrue(run.siegeLeft() > 0);
            assertEquals(0, buildings(run));
            RunRules.stand(run, 79);
            RunRules.idle(run, 1);
            assertTrue(run.focus() == null || !run.focus().type().startsWith("bld."));
        }
    }

    private static long buildings(Expedition run) {
        return run.props().stream().filter(p -> p.type().startsWith("bld.") && p.prompt() != null).count();
    }

    @Test
    void boardingIsRefusedDuringAShiftAndDeathPaysNothing() {
        try (Expedition run = held(SPEC)) {
            shifts(run, 1);
            press(run, BELL);
            assertEquals(2, run.shift());
            press(run, Base.ASCENDER);
            assertEquals(RunPhase.SIEGE, run.phase());
            float left = run.siegeLeft();
            press(run, BELL);
            assertTrue(run.shift() == 2 && run.siegeLeft() < left, "ringing again changes nothing");
            for (int i = 0; i < 120 && !run.player().dead(); i++) {
                run.targets().damage(TargetGroup.PLAYER, Damage.of(100_000, Damage.Kind.BULLET, 0));
                RunRules.idle(run, 1);
            }
            RunRules.idle(run, 2);
            assertEquals(RunPhase.FAILED, run.phase());
            assertEquals(Cost.FREE, run.summary().reward());
        }
    }

    @Test
    void nobodyNewComesUntilTheBellIsRung() {
        try (Expedition run = held(SPEC)) {
            fight(run, 1);
            for (int round = 0; round < 2; round++) {
                for (int i = 0; i < 40 * 60; i++) {
                    RunRules.stand(run, 0);
                    RunRules.idle(run, 1);
                    assertEquals(0, run.enemies().size(), "between shifts");
                }
                press(run, BELL);
                int most = 0;
                for (int i = 0; i < 8 * 60; i++) {
                    RunRules.stand(run, 0);
                    RunRules.idle(run, 1);
                    run.player().heal(100);
                    most = Math.max(most, run.enemies().size());
                }
                assertTrue(most > 0, "somebody comes to a shift");
                fight(run, PhaseSystem.SHIFT);
            }
        }
    }

    @Test
    void theClockOfAShiftWaitsWhileNobodyIsHome() {
        try (Expedition run = held(SPEC)) {
            press(run, BELL);
            RunRules.stand(run, 230);
            RunRules.idle(run, 1);
            float left = run.siegeLeft();
            for (int i = 0; i < 120; i++) {
                RunRules.stand(run, 230);
                RunRules.idle(run, 1);
                run.player().heal(100);
            }
            assertEquals(left, run.siegeLeft());
        }
    }

    @Test
    void theFirstExpeditionHasNoBell() {
        try (Expedition run = held(new RunSpec(1, "msn.haul", 1, "res.iron", 40, 1, true))) {
            assertNull(bell(run));
        }
    }

    @Test
    void shiftsRepeatWithTheSameSeed() {
        long[] hash = new long[2];
        for (int k = 0; k < 2; k++) {
            try (Expedition run = held(SPEC)) {
                press(run, BELL);
                assertFalse(run.shift() == 0);
                RunRules.idle(run, 600);
                hash[k] = run.hash();
            }
        }
        assertEquals(hash[0], hash[1]);
    }
}
