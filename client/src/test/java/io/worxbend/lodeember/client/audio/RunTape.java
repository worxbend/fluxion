package io.worxbend.lodeember.client.audio;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Records what a run played by the bot sounds like, mixed as the game mixes it, and prints which sounds take up the most
 * room. Not a test: run {@code main} with a WAV file, a scenario such as {@code play_haul1}, a seed and minutes.
 */
public final class RunTape implements AudioOut {
    private static final int PER_TICK = SoundDef.RATE / 60 / 2 * 2;
    private static final float MASTER = 0.8f;
    private static final float MUSIC = 0.7f;
    private static final float AMBIENCE = 0.8f;

    private static final class Voice {
        final String id;
        final short[] s;
        double at;
        float gain;
        float pitch;
        final boolean loop;
        boolean asked = true;

        Voice(String id, short[] s, float gain, float pitch, boolean loop) {
            this.id = id;
            this.s = s;
            this.gain = gain;
            this.pitch = pitch;
            this.loop = loop;
        }
    }

    private final Map<String, short[]> takes = new HashMap<>();
    private final List<Voice> voices = new ArrayList<>();
    private final Mixer mixer = new Mixer();
    private final Map<String, double[]> energy = new HashMap<>();
    private final double[] block = new double[PER_TICK];
    private final short[] music = new short[PER_TICK];
    private String track;
    private String bed;
    private long seed = 1;
    private int over;
    private long now;
    private final VoicePool pool = new VoicePool();

    private short[] take(String id) {
        return takes.computeIfAbsent(id, k -> SoundTable.ALL.has(k) ? SoundTable.ALL.get(k).render(0) : new short[0]);
    }

    @Override
    public void play(String id, float gain, float pan, float pitch) {
        // The same doorman as in the game, or the tape would hear what a player does not.
        if (take(id).length > 0 && gain * MASTER >= 0.004f && pool.admit(id, SoundTable.ALL.get(id).priority(), now)) {
            Voice v = new Voice(id, take(id), gain, pitch, false);
            voices.add(v);
            pool.add(new VoicePool.Voice(id, SoundTable.ALL.get(id).priority(), now, now + (long) (v.s.length * 60L / SoundDef.RATE / pitch) + 1,
                    () -> voices.remove(v)));
            energy.computeIfAbsent(id, _ -> new double[2])[1]++;
        }
    }

    @Override
    public void loop(String id, float gain, float pan, float pitch) {
        for (Voice v : voices) {
            if (v.loop && v.id.equals(id)) {
                v.asked = true;
                v.gain = gain;
                v.pitch = pitch;
                return;
            }
        }
        if (take(id).length > 0) {
            voices.add(new Voice(id, take(id), gain, pitch, true));
        }
    }

    @Override
    public void music(String wanted, int intensity) {
        mixer.intensity(intensity);
        if (wanted != null && !wanted.equals(track) && Score.ALL.has(wanted)) {
            short[][] stems = Composer.render(Score.ALL.get(wanted), seed);
            mixer.play(new Mixer.Track(wanted, stems, stems[0].length / Score.BARS));
        }
        track = wanted;
    }

    @Override
    public void seed(long s) {
        seed = s;
    }

    @Override
    public void ambience(String biome) {
        if (biome != null && !biome.equals(bed)) {
            mixer.bed(Composer.ambience(biome, 1));
        }
        bed = biome;
    }

    @Override
    public void calm() {
        mixer.calm();
    }

    @Override
    public void duck() {
        mixer.duck();
    }

    @Override
    public void tick() {
        now++;
        voices.removeIf(v -> v.loop && !v.asked);
        mixer.volume(MASTER * MUSIC, MASTER * AMBIENCE);
        mixer.fill(music);
        for (int i = 0; i < PER_TICK; i++) {
            block[i] = music[i] / 32768.0;
        }
        add("music and ambience", block);
        double[] own = new double[PER_TICK];
        for (Voice v : voices) {
            for (int i = 0; i < PER_TICK; i++) {
                int at = (int) v.at;
                own[i] = at < v.s.length ? v.s[at] / 32768.0 * v.gain * MASTER : 0;
                block[i] += own[i];
                v.at += v.pitch;
                if (v.loop && v.at >= v.s.length) {
                    v.at -= v.s.length;
                }
            }
            add(v.id, own);
            v.asked = false;
        }
        voices.removeIf(v -> !v.loop && v.at >= v.s.length);
    }

    private void add(String id, double[] samples) {
        double sum = 0;
        for (double x : samples) {
            sum += x * x;
        }
        energy.computeIfAbsent(id, _ -> new double[2])[0] += sum;
    }

    public static void main(String[] args) throws IOException {
        Scenario scenario = Scenarios.all().get(args[1]);
        long seed = Long.parseLong(args[2]);
        int ticks = Math.round(Float.parseFloat(args[3]) * 3600);
        RunTape tape = new RunTape();
        tape.seed(seed);
        short[] out = new short[ticks * PER_TICK];
        int length = 0;
        Map<String, Integer> loud = new HashMap<>();
        try (Expedition run = scenario.start(seed)) {
            RunAudio audio = new RunAudio(tape);
            for (int t = 0; t < ticks && !run.phase().ended(); t++) {
                run.tick(scenario.script().input(t, run));
                run.drain(e -> audio.event(e, run));
                audio.tick(run);
                tape.tick();
                if (!run.offer().isEmpty()) {
                    // Cards are picked by the setup of the scenario.
                    run.tick(PlayerInput.NONE);
                }
                for (double x : tape.block) {
                    if (Math.abs(x) > 1) {
                        tape.over++;
                        tape.voices.forEach(v -> loud.merge(v.id, 1, Integer::sum));
                    }
                    out[length++] = (short) Math.round(Math.clamp(x, -1, 1) * 32767);
                }
            }
        }
        Files.write(Path.of(args[0]), Wav.encode(Arrays.copyOf(out, length), SoundDef.RATE));
        System.out.println("Sounding while over full scale: " + loud);
        int n = length;
        System.out.printf("%.1f min, %d samples over full scale%n", n / 60.0 / SoundDef.RATE, tape.over);
        tape.energy.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue()[0], a.getValue()[0])).limit(22)
                .forEach(e -> System.out.printf("%-24s %6.1f dB  played %d%n", e.getKey(), 10 * Math.log10(e.getValue()[0] / n + 1e-12),
                        (int) e.getValue()[1]));
    }
}
