package io.worxbend.lodeember.core.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.run.Expedition;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

/** Whole runs, headless. */
class ScenarioTest {
    private static Expedition play(String name, long seed, int ticks) {
        Scenario s = Scenarios.all().get(name);
        Expedition run = s.start(seed);
        for (int i = 0; i < ticks; i++) {
            run.tick(s.script().input(run.tick(), run));
        }
        return run;
    }

    @Test
    void sameSeedAndInputGiveTheSameRun() {
        for (String name : List.of("sandbox", "skitterlings", "jetpack", "glutton", "boss")) {
            try (Expedition a = play(name, 3, 240); Expedition b = play(name, 3, 240)) {
                assertEquals(a.hash(), b.hash(), name);
            }
        }
    }

    @Test
    void jetpackLiftsThePlayer() {
        try (Expedition run = play("jetpack", 1, 85)) {
            assertTrue(run.player().body().footY() < run.layout().groundY() - 60, "foot at " + run.player().body().footY());
            assertTrue(run.player().fuel() < 0.6f);
        }
    }

    @Test
    void rivetsKillAndReport() {
        try (Expedition run = play("skitterlings", 1, 400)) {
            List<GameEvent> events = new ArrayList<>();
            run.drain(events::add);
            assertTrue(events.stream().anyMatch(e -> e instanceof GameEvent.EnemyKilled k && k.type().equals("enm.skitterling")));
            run.drain(_ -> { throw new AssertionError("drained twice"); });
        }
    }

    @Test
    @ResourceLock("big-world")
    void playerReachesTheShaftAndDigsInAFullWorld() {
        try (Expedition run = play("descend", 1, 700)) {
            assertEquals(RunPhase.OBJECTIVE, run.phase());
            assertTrue(run.player().body().y > run.layout().groundY() + 90);
            float x = run.player().body().x;
            Scenario s = Scenarios.all().get("descend");
            for (int i = 0; i < 300; i++) {
                run.tick(s.script().input(run.tick(), run));
            }
            assertTrue(run.player().body().x > x + 40, "the drill opens a way, moved " + (run.player().body().x - x));
        }
    }

    @Test
    void pauseStopsTimeAndAbandonEndsTheRun() {
        try (Expedition run = play("sandbox", 1, 5)) {
            long before = run.tick();
            run.command(new Command.Pause(true));
            run.tick(PlayerInput.NONE);
            assertTrue(run.paused());
            assertEquals(before + 1, run.tick() + 1, "no time passes");
            assertFalse(run.phase().ended());
            run.command(new Command.Abandon());
            assertEquals(RunPhase.ABANDONED, run.phase());
        }
    }

    @Test
    void differentSeedsDiffer() {
        try (Expedition a = play("sandbox", 1, 60); Expedition b = play("sandbox", 2, 60)) {
            assertNotEquals(a.hash(), b.hash());
        }
    }

    /** A staged fight has no gates. */
    @Test
    void theBotFightsInAStagedArena() {
        try (Expedition run = Scenarios.all().get("boss").start(1)) {
            Miner miner = new Miner();
            boolean met = false;
            for (int i = 0; i < 600; i++) {
                run.player().heal(100);
                run.tick(miner.input(i, run));
                met |= run.enemies().stream().anyMatch(e -> e.type().startsWith("boss") && e.health01() < 1);
            }
            assertTrue(met, "it finds her and shoots");
        }
    }
}
