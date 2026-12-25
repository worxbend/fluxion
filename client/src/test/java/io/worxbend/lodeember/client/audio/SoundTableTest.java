package io.worxbend.lodeember.client.audio;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.util.List;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;

/** Nobody can listen to a build, so these check what can be measured. */
class SoundTableTest {
    @Test
    void everySoundIsLoudEnoughNeverClipsAndEndsQuietly() {
        for (SoundDef d : SoundTable.ALL.all()) {
            for (int v = 0; v < d.variants(); v++) {
                short[] s = d.render(v);
                String what = d.id() + " take " + v;
                int peak = 0;
                for (short x : s) {
                    peak = Math.max(peak, Math.abs(x));
                }
                assertEquals(d.peak(), peak / 32767.0, 0.001, what + " misses its peak, so something went wrong inside");
                assertTrue(d.peak() <= 0.95, what);
                assertTrue(s.length <= 6 * SoundDef.RATE, what + " is too long");
                if (!d.loop()) {
                    assertTrue(Math.abs(s[s.length - 1]) < 104, what + " clicks at the end");
                    assertTrue(Math.abs(s[0]) < 0.35 * peak, what + " clicks at the start");
                }
            }
        }
    }

    @Test
    void loopsRunIntoTheirStartWithoutAStep() {
        for (SoundDef d : SoundTable.ALL.all()) {
            if (d.loop()) {
                assertNoStep(d.id(), d.render(0));
            }
        }
        for (short[] stem : Composer.render(Score.ALL.get("mus.siege"), 1)) {
            assertNoStep("mus.siege", stem);
        }
        assertNoStep("ambience", Composer.ambience("biome.rimevault", 1));
    }

    private static void assertNoStep(String id, short[] s) {
        int usual = 0;
        for (int i = 1; i < s.length; i++) {
            usual = Math.max(usual, Math.abs(s[i] - s[i - 1]));
        }
        assertTrue(Math.abs(s[0] - s[s.length - 1]) <= usual, id + " jumps from " + s[s.length - 1] + " to " + s[0]);
    }

    @Test
    void theSameSeedGivesTheSameSamplesAndTakesDiffer() {
        SoundDef shot = SoundTable.ALL.get("sfx.rivet_shot");
        assertArrayEquals(shot.render(1), shot.render(1));
        assertTrue(!java.util.Arrays.equals(shot.render(0), shot.render(1)));
        Score boss = Score.ALL.get("mus.siege");
        assertArrayEquals(Composer.render(boss, 5)[3], Composer.render(boss, 5)[3]);
    }

    @Test
    void theCuesOfTheCoreHaveASound() {
        // Ids that systems emit as cues; a typo here would be a silent game.
        for (String id : List.of("jump", "land", "rivet_shot", "scatter_shot", "mortar_shot", "arc_zap", "reload_start", "reload_end",
                "satchel_throw", "satchel_stick", "satchel_beep", "turret_shot", "hit_rock", "collapse", "shatter", "freeze", "blastspar_fizz",
                "jet_empty", "drown_tick", "death", "revive", "ui_deny", "pickup", "glimmer", "bag_full", "bank_done", "gate_crank",
                "gate_power", "gate_dead", "gate_travel", "recall_charge", "level_up", "card_pick", "upgrade", "wake", "extracted", "surge_horn",
                "gold_pour", "ore_chip", "build", "explosion_s", "siphon_loop", "skitter_bite", "skitter_die", "borer_rumble", "borer_lunge",
                "tick_fuse", "gasbag_leak", "gasbag_pop", "spitter_inhale", "spitter_spit", "rimeback_slam", "magmaw_leap", "lodeback_eat",
                "lodeback_charge", "boss_step", "boss_lob", "boss_inhale", "boss_cone", "boss_quench", "boss_roar", "boss_die")) {
            assertTrue(SoundTable.ALL.has("sfx." + id), id);
        }
    }

    @Test
    void stemsOfAPieceFitOnTopOfEachOther() {
        for (String id : List.of("mus.rimevault", "mus.boss")) {
            Score score = Score.ALL.get(id);
            short[][] stems = Composer.render(score, 9);
            for (short[] stem : stems) {
                assertEquals(stems[0].length, stem.length);
                assertEquals(0, stem.length % Score.BARS, "a bar is a whole number of samples");
            }
            double sum = 0;
            for (int i = 0; i < stems[0].length; i++) {
                double x = 0;
                for (short[] stem : stems) {
                    x += stem[i] / 32768.0;
                }
                sum += x * x;
            }
            assertEquals(-17, 10 * Math.log10(sum / stems[0].length), 1.5, id + " is as loud as the others");
        }
    }

    @Test
    void theFileInMemoryIsAWav() throws Exception {
        short[] samples = {0, 1000, -1000, 32767, -32768};
        try (AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(Wav.encode(samples, 44100)))) {
            assertEquals(44100, in.getFormat().getSampleRate());
            assertEquals(1, in.getFormat().getChannels());
            assertEquals(5, in.getFrameLength());
        }
        Wav file = new Wav("sfx.jump", samples, 44100);
        assertEquals("wav", file.extension());
        assertEquals(54, file.readBytes().length);
    }
}
