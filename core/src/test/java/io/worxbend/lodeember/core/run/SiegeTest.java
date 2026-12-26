package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The three acts of the siege follow the charge of the Ascender. */
class SiegeTest {
    private static List<String> hold(Expedition run, int ticks) {
        List<String> said = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            RunRules.idle(run, 1);
            run.enemies().stream().map(EnemyView::id).toList()
                    .forEach(id -> run.swarm().damage(id, Damage.of(100_000, Damage.Kind.BULLET, 0)));
            run.player().heal(100);
            run.drain(e -> {
                if (e instanceof GameEvent.Notice n && n.id().startsWith("msg.siege_")) {
                    said.add(n.id());
                }
            });
        }
        return said;
    }

    @Test
    void theActsFollowTheChargeAndWaitWhileNobodyIsHome() {
        try (Expedition run = RunRules.scenario("finale")) {
            List<String> first = hold(run, 240);
            assertEquals(RunPhase.SIEGE, run.phase());
            assertEquals(1, first.size());
            assertTrue(List.of("msg.siege_left", "msg.siege_right").contains(first.getFirst()));
            assertEquals(List.of(), hold(run, 28 * 60));
            run.player().teleport(run.layout().baseX() + 230, run.layout().groundY());
            assertEquals(List.of(), hold(run, 20 * 60), "held up while away");
            RunRules.stand(run, 0);
            assertEquals(List.of("msg.siege_heavy"), hold(run, 10 * 60));
            assertEquals(List.of("msg.siege_all"), hold(run, 40 * 60));
        }
    }

    /** Eight whole mountains, which take more than the usual limit on a busy machine. */
    @Test
    @Timeout(240)
    void theSideIsDrawnFromTheSeed() {
        List<List<String>> said = new ArrayList<>();
        for (int seed = 1; seed <= 8; seed++) {
            try (Expedition run = Scenarios.all().get("finale").start(seed)) {
                said.add(hold(run, 240));
            }
        }
        assertEquals(2, said.stream().distinct().count(), said.toString());
    }

    /** 60 s: a new act with 40 and with 20 left, and the lift is seen to fill to the top. */
    @Test
    void theFirstSiegeIsShorterAndItsActsFollow() {
        try (Expedition run = Scenario.named("test", "").withWorld(new Arena()).withSpec(new RunSpec(1, "msn.haul", 1, "res.iron", 40, 1, true)).start(1)) {
            RunRules.stand(run, 230);
            RunRules.idle(run, 2);
            run.loot().stow("res.iron", 40);
            RunRules.idle(run, 2);
            assertEquals(RunPhase.SURGE, run.phase());
            while (!run.offer().isEmpty()) {
                run.command(new Command.SkipCards());
            }
            RunRules.stand(run, Base.ASCENDER);
            RunRules.idle(run, 1);
            RunRules.hold(run, PlayerInput.INTERACT, 1);
            assertEquals(RunPhase.SIEGE, run.phase());
            assertEquals(60, run.siegeLeft(), 0.1f);
            assertEquals(0, lift(run), 0.01f);
            Map<String, Float> at = new HashMap<>();
            for (int i = 0; i < 70 * 60 && run.siegeLeft() > 0; i++) {
                while (!run.offer().isEmpty()) {
                    run.command(new Command.SkipCards());
                }
                RunRules.stand(run, Base.ASCENDER);
                hold(run, 1).forEach(id -> at.put(id, run.siegeLeft()));
                assertEquals(1 - run.siegeLeft() / 60, lift(run), 0.001f);
            }
            assertEquals(40, at.get("msg.siege_heavy"), 0.1f);
            assertEquals(20, at.get("msg.siege_all"), 0.1f);
            assertEquals(1, lift(run));
        }
    }

    private static float lift(Expedition run) {
        return run.props().stream().filter(p -> p.type().equals("prop.ascender")).findFirst().orElseThrow().value01();
    }
}
