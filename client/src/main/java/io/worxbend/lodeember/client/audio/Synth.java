package io.worxbend.lodeember.client.audio;

import io.worxbend.lodeember.core.util.Rng;

/** Raw material for sounds: oscillators and noise at one sample rate, with a random stream of its own. */
final class Synth {
    enum Wave {
        SINE, TRIANGLE, SAW, SQUARE,
        /** A pulse with a narrow top, thinner than a square, balanced around 0. */
        PULSE;

        /** @param p phase, 1 per cycle */
        double at(double p) {
            double x = p - Math.floor(p);
            return switch (this) {
                case SINE -> Math.sin(x * 2 * Math.PI);
                case TRIANGLE -> 1 - 4 * Math.abs(x - 0.5);
                case SAW -> 2 * x - 1;
                case SQUARE -> x < 0.5 ? 1 : -1;
                case PULSE -> x < 0.38 ? 1.24 : -0.76;
            };
        }
    }

    final int rate;
    final Rng rng;

    Synth(int rate, long seed) {
        this.rate = rate;
        rng = new Rng(seed);
    }

    Tape silence(double seconds) {
        return new Tape(rate, seconds);
    }

    Tape osc(Wave wave, double seconds, Curve hertz, Curve loud) {
        Tape t = silence(seconds);
        double phase = 0;
        for (int i = 0; i < t.s.length; i++) {
            double at = i / (double) rate;
            phase += hertz.at(at) / rate;
            t.s[i] = wave.at(phase) * loud.at(at);
        }
        return t;
    }

    Tape osc(Wave wave, double seconds, double hertz, Curve loud) {
        return osc(wave, seconds, Curve.flat(hertz), loud);
    }

    Tape sine(double seconds, double hertz, Curve loud) {
        return osc(Wave.SINE, seconds, hertz, loud);
    }

    /** A sine bent by another one: plucks, bells. @param ratio pitch of the second @param index how much it bends */
    Tape fm(double seconds, double hertz, double ratio, double index, Curve loud) {
        Tape t = silence(seconds);
        for (int i = 0; i < t.s.length; i++) {
            double at = i / (double) rate;
            double p = 2 * Math.PI * hertz * at;
            t.s[i] = Math.sin(p + index * Math.sin(p * ratio)) * loud.at(at);
        }
        return t;
    }

    Tape noise(double seconds, Curve loud) {
        Tape t = silence(seconds);
        for (int i = 0; i < t.s.length; i++) {
            t.s[i] = rng.range(-1, 1) * loud.at(i / (double) rate);
        }
        return t;
    }

    static double midi(double note) {
        return 440 * Math.pow(2, (note - 69) / 12);
    }
}
