package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The whole haul contract, played headless from the first step to the Ascender. */
class HaulRunTest {
    private static final int LIMIT = 14_000;

    private static List<GameEvent> drain(Expedition run) {
        List<GameEvent> events = new ArrayList<>();
        run.drain(events::add);
        return events;
    }

    @Test
    void aScriptedPlayerFinishesAHaulAndItsRecordingReplays() {
        Scenario s = Scenarios.all().get("haul");
        List<PlayerInput> tape = new ArrayList<>();
        List<GameEvent> events = new ArrayList<>();
        long hash;
        try (Expedition run = s.start(5)) {
            while (!run.phase().ended() && run.tick() < LIMIT) {
                PlayerInput in = s.script().input(run.tick(), run);
                tape.add(in);
                step(run, in);
                events.addAll(drain(run));
            }
            assertEquals(RunPhase.EXTRACTED, run.phase(), "tick " + run.tick() + " foot " + run.player().body().footY()
                    + " x " + run.player().body().centerX() + " iron " + run.mission().done());
            List<RunPhase> phases = events.stream().filter(GameEvent.PhaseChanged.class::isInstance)
                    .map(e -> ((GameEvent.PhaseChanged) e).to()).toList();
            assertEquals(List.of(RunPhase.DEPLOY, RunPhase.OBJECTIVE, RunPhase.SURGE, RunPhase.SIEGE, RunPhase.EXTRACTED), phases);
            assertTrue(events.contains(new GameEvent.Notice("msg.wake_warning")));
            assertEquals(60, run.mission().done());
            // The quota goes to the guild; the reward and what was mined beyond it are banked.
            assertEquals(40 + run.summary().banked() + RunRules.feats(run, "res.iron"), run.profile().banked("res.iron"));
            assertEquals(20 + 20 + RunRules.feats(run, "res.coal"), run.profile().banked("res.coal"), "the welcome gift, the reward and the feats");
            assertEquals(1, run.profile().seals());
            assertEquals(1, run.profile().extractions());
            assertTrue(run.summary().unitsByMethod().get("DRILLED") >= 60);
            hash = run.hash();
        }
        try (Expedition again = s.start(5)) {
            tape.forEach(in -> step(again, in));
            assertEquals(hash, again.hash(), "a recording replays");
        }
    }

    /** The way home is the subject here, not the fight: other workstreams decide how hard the swarm hits. */
    private static void step(Expedition run, PlayerInput in) {
        // Every kill brings glimmer, and the run waits for each card.
        while (run.paused()) {
            run.command(new Command.SkipCards());
        }
        run.tick(in);
        run.player().heal(100);
        // A hit would break off the journey by gate.
        run.enemies().stream().map(EnemyView::id).toList()
                .forEach(id -> run.swarm().damage(id, Damage.of(100_000, Damage.Kind.BULLET, 0)));
    }

    @Test
    void theGateIsTheOtherWayHome() {
        Scenario s = Scenarios.all().get("tide");
        try (Expedition run = s.start(2)) {
            step(run, PlayerInput.NONE);
            step(run, PlayerInput.NONE);
            assertEquals(RunPhase.SURGE, run.phase());
            assertEquals(0, run.bag().count("res.iron"), "the quota is sealed into the crate");
            int waited = 0;
            while (!run.gates().get(1).powered() && waited++ < 21 * 60) {
                step(run, PlayerInput.NONE);
            }
            assertTrue(run.gates().get(1).powered(), "cranked in 20 s, before the tide comes");
            run.command(new Command.Teleport("gate.base"));
            for (int i = 0; i < 95; i++) {
                step(run, PlayerInput.NONE);
            }
            assertTrue(run.atBase());
            assertEquals(RunPhase.SURGE, run.phase(), "the siege waits for the Ascender");
            for (int i = 0; i < 40 * 60; i++) {
                step(run, PlayerInput.NONE);
            }
            assertTrue(run.gates().get(1).dead(), "drowned");
            assertEquals(320 + 256, run.tideY());
        }
    }
}
