package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.meta.Profile;
import java.util.List;
import org.junit.jupiter.api.Test;

class KillChainTest {
    private static void kill(Expedition run) {
        run.events().emit(new GameEvent.EnemyKilled("enm.skitterling", 0, 200, 300));
    }

    /** Has killed one before: the first of a kind pays glimmer of its own. */
    private static final Profile KNOWN = Profile.fresh(1).withRecord("seen.enm.skitterling", 1);

    private static List<Float> cues(List<GameEvent> events, String id) {
        return events.stream().filter(e -> e instanceof GameEvent.Cue c && c.id().equals(id)).map(e -> ((GameEvent.Cue) e).strength()).toList();
    }

    private static int glimmer(Expedition run) {
        return run.nuggets().stream().filter(n -> n.resourceId().equals("res.glimmer")).mapToInt(n -> n.units()).sum();
    }

    @Test
    void stepsPayMoreAndMore() {
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 0, 3, 3), List.of(4, 5, 10, 20, 35, 50, 60, 75, 100).stream().map(KillChain::pay).toList());
    }

    @Test
    void fiveQuickKillsPayOneAndTheChainEndsInSilence() {
        try (Expedition run = RunRules.arena(KNOWN)) {
            RunRules.hold(run, PlayerInput.DRILL, 1);
            for (int i = 0; i < 5; i++) {
                kill(run);
                RunRules.idle(run, 20);
            }
            assertEquals(5, run.chain());
            assertTrue(run.chainLeft01() > 0.8f && run.chainLeft01() < 0.9f, "left " + run.chainLeft01());
            assertEquals(1, glimmer(run));
            assertEquals(List.of(5f), cues(RunRules.events(run), "vfx.chain"));
            RunRules.idle(run, KillChain.GAP);
            assertEquals(0, run.chain());
            assertEquals(0, run.chainLeft01());
            assertTrue(RunRules.events(run).stream().noneMatch(e -> e instanceof GameEvent.Notice || e instanceof GameEvent.Cue));
            kill(run);
            assertEquals(1, run.chain());
        }
    }

    @Test
    void theLongestChainCountsEveryKillAndNoneOfThoseLeftToTurrets() {
        try (Expedition run = RunRules.arena(KNOWN)) {
            for (int i = 0; i < 19; i++) {
                RunRules.hold(run, PlayerInput.DRILL, 5);
                kill(run);
            }
            RunRules.idle(run, KillChain.GAP + 5);
            assertEquals(19, run.marks().get("chain"));
            for (int i = 0; i < 30; i++) {
                kill(run);
                RunRules.idle(run, 5);
            }
            assertEquals(30, run.chain());
            assertEquals(19, run.marks().get("chain"));
        }
    }

    @Test
    void idlingBehindTurretsPaysNothing() {
        try (Expedition run = RunRules.arena(KNOWN)) {
            RunRules.hold(run, PlayerInput.FIRE, 1);
            RunRules.idle(run, KillChain.GAP + 5);
            for (int i = 0; i < 12; i++) {
                kill(run);
                RunRules.idle(run, 10);
            }
            assertEquals(0, glimmer(run));
            assertTrue(cues(RunRules.events(run), "vfx.chain").isEmpty());
        }
    }

    @Test
    void severalAtOnceAreToldOnceInTheirMiddle() {
        try (Expedition run = RunRules.arena(KNOWN)) {
            RunRules.idle(run, 1);
            for (int i = 0; i < 4; i++) {
                run.events().emit(new GameEvent.EnemyKilled("enm.skitterling", 0, 200 + i * 20, 300));
            }
            RunRules.idle(run, 10);
            List<GameEvent> events = RunRules.events(run);
            assertTrue(events.contains(new GameEvent.Cue("vfx.multi", 230, 300, 4)), events::toString);
            kill(run);
            kill(run);
            RunRules.idle(run, 10);
            assertTrue(cues(RunRules.events(run), "vfx.multi").isEmpty());
        }
    }

    @Test
    void theHashSeesTheChain() {
        try (Expedition a = RunRules.arena(KNOWN); Expedition b = RunRules.arena(KNOWN)) {
            RunRules.idle(a, 3);
            RunRules.idle(b, 3);
            assertEquals(a.hash(), b.hash());
            kill(a);
            assertNotEquals(a.hash(), b.hash());
        }
    }
}
