package io.worxbend.lodeember.client.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.DirectorView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RunAudioTest {
    private record Played(String id, float gain, float pan, float pitch) {}

    /** Writes down what is asked for. */
    private static final class Ear implements AudioOut {
        final List<Played> once = new ArrayList<>();
        final List<Played> loops = new ArrayList<>();
        String track;
        int layers;
        boolean muffled;

        @Override
        public void play(String id, float gain, float pan, float pitch) {
            once.add(new Played(id, gain, pan, pitch));
        }

        @Override
        public void loop(String id, float gain, float pan, float pitch) {
            loops.add(new Played(id, gain, pan, pitch));
        }

        @Override
        public void music(String newTrack, int intensity) {
            track = newTrack;
            layers = intensity;
        }

        @Override
        public void muffle(boolean on) {
            muffled = on;
        }

        @Override
        public void tick() {}

        boolean heard(String id) {
            return once.stream().anyMatch(p -> p.id().equals(id));
        }
    }

    private final Ear ear = new Ear();
    private final RunAudio audio = new RunAudio(ear);

    private static Expedition arena() {
        return Scenarios.all().get("jetpack").start(1);
    }

    @Test
    void soundsComeFromWhereTheyHappen() {
        try (Expedition run = arena()) {
            float x = run.player().body().centerX();
            float y = run.player().body().centerY();
            audio.event(new GameEvent.Cue("sfx.shatter", x + 120, y, 1), run);
            audio.event(new GameEvent.Cue("sfx.shatter", x - 240, y, 1), run);
            audio.event(new GameEvent.Cue("sfx.shatter", x + 500, y, 1), run);
            assertEquals(2, ear.once.size(), "out of earshot is silent");
            assertEquals(0.5f, ear.once.get(0).pan(), 0.01f);
            assertEquals(-1, ear.once.get(1).pan(), 0.01f);
            assertTrue(ear.once.get(0).gain() > ear.once.get(1).gain() * 1.5f);
        }
    }

    @Test
    void rockInBetweenHalvesASound() {
        try (Expedition run = arena()) {
            int x = (int) run.player().body().centerX();
            int y = (int) run.player().body().centerY();
            assertFalse(RunAudio.rockBetween(run.world(), x, y, x + 150, y));
            for (int yy = y - 40; yy < y + 8; yy++) {
                for (int xx = x + 50; xx < x + 90; xx++) {
                    run.world().put(xx, yy, Mat.STONE);
                }
            }
            assertTrue(RunAudio.rockBetween(run.world(), x, y, x + 150, y));
        }
    }

    @Test
    void pickupsClimbTheScaleAndStartOverAfterAPause() {
        try (Expedition run = arena()) {
            for (int i = 0; i < 3; i++) {
                audio.event(new GameEvent.PickedUp("res.iron", 1, 0, 0), run);
                // The same pickup told a second time, as a cue.
                audio.event(new GameEvent.Cue("sfx.pickup", 0, 0, 1), run);
                for (int t = 0; t < 10; t++) {
                    audio.tick(run);
                }
            }
            assertEquals(3, ear.once.size());
            assertTrue(ear.once.get(2).pitch() > ear.once.get(1).pitch() && ear.once.get(1).pitch() > ear.once.get(0).pitch());
            for (int t = 0; t < 80; t++) {
                audio.tick(run);
            }
            audio.event(new GameEvent.PickedUp("res.iron", 1, 0, 0), run);
            assertEquals(1, ear.once.getLast().pitch(), 0.001f);
        }
    }

    @Test
    void theHornSoundsWithACaption() {
        try (Expedition run = arena()) {
            audio.event(new GameEvent.BeatChanged(DirectorView.Beat.SURGE), run);
            assertTrue(ear.heard("sfx.surge_horn"));
            assertEquals(1, audio.captions().lines().size());
            for (int t = 0; t < Captions.LIFE; t++) {
                audio.tick(run);
            }
            assertTrue(audio.captions().lines().isEmpty());
        }
    }

    @Test
    void aRunHasMusicAndTheJetIsHeard() {
        Scenario s = Scenarios.all().get("jetpack");
        try (Expedition run = arena()) {
            boolean jet = false;
            for (int i = 0; i < 120; i++) {
                run.tick(s.script().input(run.tick(), run));
                run.drain(e -> audio.event(e, run));
                ear.loops.clear();
                audio.tick(run);
                jet |= ear.loops.stream().anyMatch(p -> p.id().equals("sfx.jet_loop"));
            }
            assertTrue(jet);
            assertTrue(ear.heard("sfx.jump"));
            assertEquals("mus.base", ear.track);
        }
    }

    @Test
    void aChainClimbsAndIsNeverHurried() {
        try (Expedition run = arena()) {
            run.tick(PlayerInput.NONE);
            for (int i = 0; i < 12; i++) {
                GameEvent.EnemyKilled k = new GameEvent.EnemyKilled("enm.skitterling", 0, 100, 100);
                run.events().emit(k);
                audio.event(k, run);
                audio.tick(run);
                audio.tick(run);
            }
            List<Played> ticks = ear.once.stream().filter(p -> p.id().equals("sfx.chain_tick")).toList();
            assertEquals(5, ticks.size(), "from the third on, every four ticks");
            assertTrue(ticks.getLast().pitch() > ticks.getFirst().pitch());
            audio.event(new GameEvent.Cue("vfx.chain", 100, 100, 10), run);
            audio.event(new GameEvent.Cue("vfx.multi", run.player().body().centerX(), 100, 5), run);
            audio.event(new GameEvent.Cue("vfx.vein_done", 100, 100, 3), run);
            assertTrue(ear.heard("sfx.chain_step") && ear.heard("sfx.multi") && ear.heard("sfx.vein_done"));
        }
    }

    @Test
    void boardingCountsTheCrateAndNoLoopHangs() {
        for (boolean hurried : new boolean[] {false, true}) {
            ear.once.clear();
            Scenario s = Scenarios.all().get("jetpack");
            try (Expedition run = arena()) {
                // Flies and drills at the very end.
                for (int i = 0; i < 60; i++) {
                    run.tick(s.script().input(run.tick(), run));
                }
                run.tick(new PlayerInput(PlayerInput.DRILL | PlayerInput.JUMP, 0, 0));
                assertTrue(run.player().drilling());
                RunView won = (RunView) Proxy.newProxyInstance(RunView.class.getClassLoader(), new Class<?>[] {RunView.class},
                        (_, method, args) -> method.getName().equals("phase") ? RunPhase.EXTRACTED : method.invoke(run, args));
                audio.event(new GameEvent.Banked(40), won);
                audio.event(new GameEvent.PhaseChanged(RunPhase.SIEGE, RunPhase.EXTRACTED), won);
                ear.loops.clear();
                for (int i = 0; i < (hurried ? 20 : 100); i++) {
                    audio.tick(won);
                }
                audio.closeBank();
                audio.closeBank();
                assertEquals(hurried ? 5 : 11, ear.once.stream().filter(p -> p.id().equals("sfx.bank_tick")).count());
                assertEquals(1, ear.once.stream().filter(p -> p.id().equals("sfx.bank_done")).count());
                assertTrue(ear.loops.stream().noneMatch(p -> p.id().contains("drill") || p.id().contains("jet") || p.id().contains("low_health")));
                assertEquals("mus.base", ear.track);
            }
        }
    }

    @Test
    void bankingCountsUpAndEndsWithAChord() {
        try (Expedition run = arena()) {
            audio.event(new GameEvent.Banked(40), run);
            for (int i = 0; i < 100; i++) {
                audio.tick(run);
            }
            List<Played> ticks = ear.once.stream().filter(p -> p.id().equals("sfx.bank_tick")).toList();
            assertEquals(11, ticks.size());
            assertTrue(ticks.getLast().pitch() > ticks.getFirst().pitch());
            assertEquals("sfx.bank_done", ear.once.getLast().id());
            assertEquals(1, ear.once.stream().filter(p -> p.id().equals("sfx.bank_done")).count());
        }
    }

    @Test
    void goodNewsMakesNoSoundOfItsOwn() {
        try (Expedition run = arena()) {
            audio.event(new GameEvent.Notice("msg.joy.test"), run);
            assertTrue(ear.once.isEmpty());
            audio.event(new GameEvent.Notice("msg.not_ready"), run);
            assertTrue(ear.heard("sfx.ui_deny"));
        }
    }

    @Test
    void everyIdAskedForExists() {
        for (String mat : List.of("stone", "soft", "metal", "ice")) {
            assertTrue(SoundTable.ALL.has("sfx.step_" + mat));
        }
        assertEquals("ice", RunAudio.surface(Mat.ICE));
        assertEquals("soft", RunAudio.surface(Mat.LOAM));
    }
}
