package io.worxbend.lodeember.client.audio;

import static io.worxbend.lodeember.client.audio.Curve.flat;
import static io.worxbend.lodeember.client.audio.Curve.hit;
import static io.worxbend.lodeember.client.audio.Curve.swell;
import static io.worxbend.lodeember.client.audio.Curve.sweep;
import static io.worxbend.lodeember.client.audio.Curve.wobble;

import io.worxbend.lodeember.client.audio.Synth.Wave;
import io.worxbend.lodeember.client.audio.Tape.Pass;
import io.worxbend.lodeember.core.util.Rng;

/**
 * Renders a {@link Score} into four loops of equal length that fit on top of each other: pad, motif, pulse, drums.
 * The same score and seed always give the same samples.
 */
final class Composer {
    static final int RATE = 22_050;
    static final int STEMS = 4;

    /** Chance of a note on each eighth of a bar. */
    private static final float[] CHANCE = {0.53f, 0.14f, 0.32f, 0.21f, 0.42f, 0.18f, 0.35f, 0.25f};
    /** Average loudness of each stem; together about -17 dB. */
    private static final double[] LEVEL = {-21, -24, -25, -22};
    private static final double TOP = 0.85;

    private final Score score;
    private final long seed;

    private Composer(Score score, long seed) {
        this.score = score;
        this.seed = seed;
    }

    static short[][] render(Score score, long seed) {
        Composer c = new Composer(score, seed);
        short[][] stems = new short[STEMS][];
        for (int i = 0; i < STEMS; i++) {
            stems[i] = c.stem(i);
        }
        return stems;
    }

    private short[] stem(int index) {
        Synth s = new Synth(RATE, Rng.mix(seed + index * 7919L + score.id().hashCode()));
        Tape loop = s.silence(score.seconds());
        switch (index) {
            case 0 -> pad(s, loop);
            case 1 -> motif(s, loop);
            case 2 -> pulse(s, loop);
            default -> drums(s, loop);
        }
        double wet = index == 2 ? 0 : index == 3 ? score.room() * 0.4 : score.room();
        if (wet > 0) {
            loop.reverbAround(wet);
        }
        return loop.level(LEVEL[index], TOP).toShorts();
    }

    private void pad(Synth s, Tape loop) {
        double hold = 4 * score.bar();
        for (int c = 0; c < score.chords().size(); c++) {
            int[] chord = score.chords().get(c);
            double at = c * hold;
            Curve loud = swell(1.2, hold - 1.2, 1.5);
            for (int k = 1; k < chord.length; k++) {
                loop.addAround(padNote(s, Synth.midi(chord[k]), hold + 1.5, loud), 0.07, at);
            }
            // Small speakers do not carry the lowest octave, so the bass has overtones to be heard by.
            Tape bass = s.osc(Wave.SAW, hold + 1.5, Synth.midi(chord[0]), loud).low(260);
            loop.addAround(bass, score.pad() == Score.Pad.GLASS ? 0.05 : 0.08, at);
        }
    }

    private Tape padNote(Synth s, double f, double seconds, Curve loud) {
        double turn = s.rng.range(0.06f, 0.14f);
        double edgeAt = s.rng.range(0, 6);
        Curve slow = t -> 500 + 260 * Math.sin(2 * Math.PI * turn * t + edgeAt);
        return switch (score.pad()) {
            case WARM -> twins(s, Wave.PULSE, f, 0.0022, seconds, loud).filter(Pass.LOW, slow, 0.8);
            case GLASS -> {
                Curve breathe = loud.times(wobble(0.7, 0.3, turn * 2));
                yield s.sine(seconds, f, breathe).add(s.sine(seconds, f * 2.003, breathe), 0.35)
                        .add(s.sine(seconds, f * 3.01, breathe), 0.08);
            }
            case MACHINE -> twins(s, Wave.SAW, f, 0.006, seconds, loud).filter(Pass.LOW, t -> slow.at(t) * 0.8, 1.2);
            case LOW_SAW -> twins(s, Wave.SAW, f / 2, 0.004, seconds, loud).drive(1.6)
                    .filter(Pass.LOW, t -> slow.at(t) * 0.7, 1.4)
                    .add(s.noise(seconds, loud.times(wobble(0.5, 0.5, 0.11))).filter(Pass.BAND, t -> slow.at(t) * 1.4, 2), 0.25);
        };
    }

    private static Tape twins(Synth s, Wave wave, double f, double apart, double seconds, Curve loud) {
        return s.osc(wave, seconds, f * (1 - apart), loud).add(s.osc(wave, seconds, f * (1 + apart), loud), 1);
    }

    private void motif(Synth s, Tape loop) {
        double step = score.beat() / 2;
        int last = score.scale().length / 2;
        // Four bars are made up and come back with small changes, so that there is something to remember.
        int[] phrase = new int[32];
        for (int i = 0; i < phrase.length; i++) {
            if (s.rng.chance(CHANCE[i % 8])) {
                last = Math.clamp(last + s.rng.between(-2, 2), 0, score.scale().length - 1);
                phrase[i] = score.scale()[last] + (s.rng.chance(0.12f) ? 12 : 0);
            }
        }
        for (int bar = 0; bar < Score.BARS; bar++) {
            for (int e = 0; e < 8; e++) {
                int note;
                if (score.riff().length > 0) {
                    note = score.riff()[(bar * 8 + e) % score.riff().length];
                } else {
                    note = phrase[(bar * 8 + e) % phrase.length];
                    // The second and fourth time round leave notes out.
                    note = bar / 4 % 2 == 1 && s.rng.chance(0.3f) ? 0 : note;
                }
                if (note == 0) {
                    continue;
                }
                Tape tone = tone(s, fit(note, score.chordOfBar(bar)));
                double at = bar * score.bar() + e * step;
                double loud = s.rng.range(0.75f, 1);
                loop.addAround(tone, loud, at);
                if (score.voice() != Score.Voice.SAW) {
                    loop.addAround(tone, loud * 0.4, at + 0.75 * score.beat());
                }
            }
        }
    }

    /** Moves a note that would rub against the bass of the chord by a half tone to the nearest chord note. */
    private int fit(int note, int[] chord) {
        if (score.riff().length > 0) {
            return note;
        }
        int off = Math.floorMod(note - chord[0], 12);
        return off == 1 ? note - 1 : off == 11 ? note + 1 : note;
    }

    private Tape tone(Synth s, int note) {
        double f = Synth.midi(note);
        return switch (score.voice()) {
            case PLUCK -> s.fm(1.1, f, 1, 0.8, hit(0.004, 1)).low(2600);
            case WOOD -> s.fm(0.9, f, 2, 0.9, hit(0.003, 0.7)).add(s.noise(0.03, hit(0.001, 0.02)).band(900, 2), 0.3);
            case BELL -> s.fm(2.4, f, 3.5, 0.5, hit(0.003, 2.3)).add(s.sine(2.4, f, hit(0.003, 2)), 0.6);
            case GLASS -> s.sine(3, f * 2, hit(0.02, 2.8)).add(s.sine(2, f * 5.4, hit(0.005, 0.8)), 0.12);
            case MACHINE -> s.osc(Wave.SQUARE, 0.5, f / 2, hit(0.002, 0.35)).filter(Pass.LOW, sweep(1800, 300, 0.2), 1.5);
            case METAL -> s.fm(1.6, f / 2, 1.41, 2.2, hit(0.002, 1.3)).low(2200);
            case SAW -> twins(s, Wave.SAW, f, 0.004, 0.3, hit(0.003, 0.28)).filter(Pass.LOW, sweep(1600, 350, 0.18), 1.6).drive(2);
            case HORN -> twins(s, Wave.SAW, f / 2, 0.003, 1.1, swell(0.09, 0.5, 0.5))
                    .filter(Pass.LOW, sweep(300, 1300, 0.25), 1).drive(1.8);
        };
    }

    private void pulse(Synth s, Tape loop) {
        for (int bar = 0; bar < Score.BARS; bar++) {
            double root = Synth.midi(score.chordOfBar(bar)[0]);
            for (int beat = 0; beat < Score.BEATS; beat += 2) {
                double at = bar * score.bar() + beat * score.beat();
                loop.addAround(s.osc(Wave.SINE, 0.32, sweep(95, 42, 0.12), hit(0.004, 0.28)), 0.8, at);
                Tape bass = s.osc(Wave.TRIANGLE, score.beat() * 1.6, root * 2, hit(0.01, score.beat() * 1.5)).low(400);
                loop.addAround(bass, 0.5, at + (beat == 2 ? score.beat() / 2 : 0));
            }
        }
    }

    private void drums(Synth s, Tape loop) {
        double step = score.beat() / 4;
        Score.Drums kind = score.drums();
        for (int bar = 0; bar < Score.BARS; bar++) {
            boolean fill = bar % 4 == 3;
            for (int i = 0; i < 16; i++) {
                double at = bar * score.bar() + i * step;
                boolean strong = i % 4 == 0;
                if (kind == Score.Drums.WAR ? i % 2 == 0 : i % 4 == 2 || s.rng.chance(0.15f)) {
                    loop.addAround(hat(s, kind), strong ? 0.35 : 0.25, at);
                }
                if (kind == Score.Drums.MACHINE && (bar * 16 + i) % 5 == 0) {
                    // Five against four: the machinery never quite falls in step.
                    loop.addAround(s.noise(0.04, hit(0.0005, 0.02)).band(1700, 8), 1.2, at);
                }
                if (i == 0 || i == (kind == Score.Drums.WAR ? 6 : 10) || kind == Score.Drums.WAR && i == 8) {
                    loop.addAround(tom(s, 1), 0.9, at);
                }
                if (i == 8 || kind == Score.Drums.WAR && i == 14) {
                    loop.addAround(accent(s, kind), 0.55, at);
                }
                if (fill && i >= 10) {
                    loop.addAround(tom(s, 1.6 - 0.1 * (i - 10)), 0.35 + 0.08 * (i - 10), at);
                }
            }
        }
    }

    private static Tape hat(Synth s, Score.Drums kind) {
        double edge = kind == Score.Drums.WOOD || kind == Score.Drums.SOFT ? 3500 : 6000;
        return s.noise(0.06, hit(0.001, 0.045)).band(edge, 1.5);
    }

    private static Tape tom(Synth s, double pitch) {
        return s.osc(Wave.SINE, 0.36, sweep(160 * pitch, 70 * pitch, 0.12), hit(0.002, 0.32))
                .add(s.noise(0.03, hit(0.001, 0.02)).low(1200), 0.4);
    }

    private static Tape accent(Synth s, Score.Drums kind) {
        return switch (kind) {
            case SOFT -> s.sine(0.7, 420, hit(0.002, 0.6)).add(s.sine(0.5, 1130, hit(0.002, 0.4)), 0.4);
            case WOOD -> s.fm(0.14, 520, 1.5, 1, hit(0.001, 0.1));
            case MACHINE, METAL -> s.sine(0.5, 610, hit(0.001, 0.4)).add(s.sine(0.4, 1493, hit(0.001, 0.3)), 0.6)
                    .add(s.sine(0.3, 2377, hit(0.001, 0.2)), 0.4);
            case ICE -> s.sine(0.9, 3100, hit(0.001, 0.8)).add(s.sine(0.6, 4720, hit(0.001, 0.5)), 0.5).gain(0.6);
            case WAR -> s.noise(0.22, hit(0.001, 0.18)).filter(Pass.LOW, sweep(5000, 900, 0.1), 1).drive(2)
                    .add(s.sine(0.4, 610, hit(0.001, 0.3)), 0.4);
        };
    }

    /** A 20 s bed of a place without music in it. Unknown ids give silence. */
    static short[] ambience(String biome, long seed) {
        Synth s = new Synth(RATE, Rng.mix(seed ^ biome.hashCode()));
        double length = 20.5;
        Tape t = switch (biome) {
            case "biome.surface" -> s.noise(length, wobble(0.6, 0.4, 0.09)).filter(Pass.BAND, wobble(400, 160, 0.13), 2);
            case "biome.rootloam" -> {
                Tape bed = s.noise(length, wobble(0.6, 0.2, 0.07)).low(160).gain(1.2);
                scatter(s, bed, 22, 0.35, () -> {
                    double f = s.rng.range(900, 1900);
                    return s.osc(Wave.SINE, 0.1, sweep(f, f * 1.6, 0.05), hit(0.002, 0.08));
                });
                scatter(s, bed, 4, 0.2, () -> s.osc(Wave.SAW, 0.6, wobble(70, 14, 3), swell(0.2, 0.1, 0.3)).band(420, 4));
                yield bed;
            }
            case "biome.tar_hollows" -> {
                Tape bed = s.noise(length, flat(0.7)).low(130).gain(1.4);
                scatter(s, bed, 26, 0.5, () -> {
                    double f = s.rng.range(60, 140);
                    return s.osc(Wave.SINE, 0.3, sweep(f, f * 1.8, 0.25), hit(0.04, 0.26));
                });
                scatter(s, bed, 4, 0.12, () -> s.sine(1.6, s.rng.range(300, 700), hit(0.01, 1.5)).add(s.sine(1.2, 1130, hit(0.01, 1)), 0.4));
                yield bed;
            }
            case "biome.rimevault" -> {
                Tape bed = s.noise(length, wobble(0.4, 0.3, 0.06)).filter(Pass.BAND, wobble(2600, 700, 0.05), 3).gain(0.5);
                bed.add(s.noise(length, wobble(0.6, 0.3, 0.1)).low(220), 0.8);
                scatter(s, bed, 7, 0.4, () -> s.noise(0.12, hit(0.0005, 0.08)).band(s.rng.range(1200, 3800), 6));
                yield bed;
            }
            case "biome.emberdeep" -> {
                Tape bed = s.noise(length, wobble(0.8, 0.2, 0.11)).low(150).gain(1.8);
                scatter(s, bed, 40, 0.4, () -> s.osc(Wave.SINE, 0.14, sweep(90, 50, 0.1), hit(0.005, 0.12)));
                scatter(s, bed, 1, 2.2, () -> s.noise(1.6, hit(0.05, 1.5)).low(90));
                yield bed;
            }
            default -> s.silence(length);
        };
        return t.reverbAround(0.35).closeLoop(0.5).level(-30, 0.5).toShorts();
    }

    private static void scatter(Synth s, Tape bed, int count, double loud, java.util.function.Supplier<Tape> grain) {
        for (int i = 0; i < count; i++) {
            Tape g = grain.get();
            bed.add(g, loud * s.rng.range(0.4f, 1), s.rng.range(0, (float) (bed.seconds() - g.seconds() - 0.01)));
        }
    }
}
