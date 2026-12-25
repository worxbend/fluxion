package io.worxbend.lodeember.client.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Writes every sound and piece of music as WAV and prints level, length and brightness, for looking at what cannot be
 * listened to. Not a test: run {@code main} with a folder.
 */
public final class SoundSheet {
    private SoundSheet() {}

    public static void main(String[] args) throws IOException {
        Path out = Path.of(args[0]);
        Files.createDirectories(out);
        System.out.printf("%-26s %7s %6s %7s %7s %8s%n", "id", "seconds", "peak", "rms dB", "loudest", "centroid");
        long start = System.nanoTime();
        for (SoundDef d : SoundTable.ALL.all()) {
            for (int v = 0; v < d.variants(); v++) {
                short[] s = d.render(v);
                Files.write(out.resolve(d.id() + (v == 0 ? "" : "-" + v) + ".wav"), Wav.encode(s, SoundDef.RATE));
                if (v == 0) {
                    row(d.id(), s, SoundDef.RATE);
                }
            }
        }
        System.out.printf("All effects in %.1f s%n", (System.nanoTime() - start) / 1e9);
        for (Score score : Score.ALL.all()) {
            start = System.nanoTime();
            short[][] stems = Composer.render(score, 1);
            double seconds = (System.nanoTime() - start) / 1e9;
            short[] all = new short[stems[0].length];
            int over = 0;
            for (int i = 0; i < all.length; i++) {
                int sum = 0;
                for (short[] stem : stems) {
                    sum += stem[i];
                }
                over += Math.abs(sum) > 32767 ? 1 : 0;
                all[i] = (short) Math.clamp(sum, -32768, 32767);
            }
            for (int i = 0; i < stems.length; i++) {
                row(score.id() + "." + "abcd".charAt(i), stems[i], Composer.RATE);
                Files.write(out.resolve(score.id() + "." + "abcd".charAt(i) + ".wav"), Wav.encode(stems[i], Composer.RATE));
            }
            row(score.id(), all, Composer.RATE);
            Files.write(out.resolve(score.id() + ".wav"), Wav.encode(all, Composer.RATE));
            System.out.printf("    rendered in %.1f s, %d samples over full scale%n", seconds, over);
        }
        for (String biome : new String[] {"surface", "rootloam", "tar_hollows", "rimevault", "emberdeep"}) {
            short[] s = Composer.ambience("biome." + biome, 1);
            row("amb." + biome, s, Composer.RATE);
            Files.write(out.resolve("amb." + biome + ".wav"), Wav.encode(s, Composer.RATE));
        }
    }

    private static void row(String id, short[] s, int rate) {
        double peak = 0;
        double sum = 0;
        for (short x : s) {
            peak = Math.max(peak, Math.abs(x) / 32767.0);
            sum += x / 32767.0 * x / 32767.0;
        }
        System.out.printf(Locale.ROOT, "%-26s %7.2f %6.2f %7.1f %7.1f %8.0f%n", id, s.length / (double) rate, peak,
                10 * Math.log10(sum / s.length + 1e-12), loudest(s, rate), centroid(s, rate));
    }

    /** RMS of the loudest 50 ms, which is closer to how loud a short sound seems than the average. */
    static double loudest(short[] s, int rate) {
        int window = Math.min(s.length, rate / 20);
        double best = 0;
        for (int from = 0; from + window <= s.length; from += Math.max(1, window / 2)) {
            double sum = 0;
            for (int i = from; i < from + window; i++) {
                sum += s[i] / 32767.0 * s[i] / 32767.0;
            }
            best = Math.max(best, sum / window);
        }
        return 10 * Math.log10(best + 1e-12);
    }

    /** Where the energy sits, in Hz, from the size of the slope against the size of the signal: a rough brightness. */
    static double centroid(short[] s, int rate) {
        double signal = 0;
        double slope = 0;
        for (int i = 1; i < s.length; i++) {
            signal += (double) s[i] * s[i];
            double d = s[i] - s[i - 1];
            slope += d * d;
        }
        return signal == 0 ? 0 : Math.asin(Math.min(1, Math.sqrt(slope / signal) / 2)) * rate / Math.PI;
    }
}
