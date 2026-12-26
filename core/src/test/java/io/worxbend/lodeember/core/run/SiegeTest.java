package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.ArrayList;
import java.util.List;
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
}
