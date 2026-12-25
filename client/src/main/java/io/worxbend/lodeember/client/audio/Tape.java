package io.worxbend.lodeember.client.audio;

import java.util.Arrays;

/** A stretch of mono sound being made. The methods that shape it work in place and return the tape itself. */
final class Tape {
    enum Pass { LOW, BAND, HIGH }

    final int rate;
    double[] s;

    Tape(int rate, double seconds) {
        this(rate, new double[(int) Math.round(rate * seconds)]);
    }

    Tape(int rate, double[] samples) {
        this.rate = rate;
        s = samples;
    }

    double seconds() {
        return s.length / (double) rate;
    }

    /** Lays another tape over this one, making it longer if needed. */
    Tape add(Tape other, double gain, double atSeconds) {
        int from = (int) Math.round(atSeconds * rate);
        if (from + other.s.length > s.length) {
            s = Arrays.copyOf(s, from + other.s.length);
        }
        return addInside(other, gain, from);
    }

    Tape add(Tape other, double gain) {
        return add(other, gain, 0);
    }

    /** Lays another tape over a loop: what runs past the end comes in again at the start. */
    Tape addAround(Tape other, double gain, double atSeconds) {
        int at = (int) Math.round(atSeconds * rate);
        for (int i = 0; i < other.s.length; i++) {
            s[Math.floorMod(at + i, s.length)] += other.s[i] * gain;
        }
        return this;
    }

    private Tape addInside(Tape other, double gain, int from) {
        for (int i = 0; i < other.s.length; i++) {
            s[from + i] += other.s[i] * gain;
        }
        return this;
    }

    Tape shape(Curve gain) {
        for (int i = 0; i < s.length; i++) {
            s[i] *= gain.at(i / (double) rate);
        }
        return this;
    }

    Tape gain(double factor) {
        for (int i = 0; i < s.length; i++) {
            s[i] *= factor;
        }
        return this;
    }

    /** State-variable filter, run twice per sample so that it stays calm at high edges. */
    Tape filter(Pass pass, Curve edge, double q) {
        double low = 0;
        double band = 0;
        for (int i = 0; i < s.length; i++) {
            double f = 2 * Math.sin(Math.PI * Math.min(0.24, edge.at(i / (double) rate) / (rate * 2.0)));
            double high = 0;
            for (int o = 0; o < 2; o++) {
                low += f * band;
                high = s[i] - low - band / q;
                band += f * high;
            }
            s[i] = switch (pass) {
                case LOW -> low;
                case BAND -> band;
                case HIGH -> high;
            };
        }
        return this;
    }

    Tape low(double hertz) {
        return filter(Pass.LOW, Curve.flat(hertz), 0.8);
    }

    Tape band(double hertz, double q) {
        return filter(Pass.BAND, Curve.flat(hertz), q);
    }

    Tape high(double hertz) {
        return filter(Pass.HIGH, Curve.flat(hertz), 0.8);
    }

    /** Pushes it into saturation: louder, denser, never above 1. */
    Tape drive(double amount) {
        for (int i = 0; i < s.length; i++) {
            s[i] = Math.tanh(s[i] * amount);
        }
        return this;
    }

    Tape reversed() {
        for (int i = 0, j = s.length - 1; i < j; i++, j--) {
            double x = s[i];
            s[i] = s[j];
            s[j] = x;
        }
        return this;
    }

    /** Same sound played at another speed; 2 is an octave up and half as long. */
    Tape speed(double factor) {
        double[] out = new double[(int) (s.length / factor)];
        for (int i = 0; i < out.length; i++) {
            double at = i * factor;
            int k = (int) at;
            double next = k + 1 < s.length ? s[k + 1] : 0;
            out[i] = s[k] + (next - s[k]) * (at - k);
        }
        s = out;
        return this;
    }

    /** Four combs and two all-passes: a big cold room. Adds the tail to the length. */
    Tape reverb(double wet, double tailSeconds) {
        s = Arrays.copyOf(s, s.length + (int) (tailSeconds * rate));
        double[] room = room(s);
        for (int i = 0; i < s.length; i++) {
            s[i] += room[i] * wet;
        }
        return this;
    }

    /** The same room for a loop: it is played twice, so the tail of the end is already there at the start. */
    Tape reverbAround(double wet) {
        double[] twice = Arrays.copyOf(s, s.length * 2);
        System.arraycopy(s, 0, twice, s.length, s.length);
        double[] room = room(twice);
        for (int i = 0; i < s.length; i++) {
            s[i] += room[s.length + i] * wet;
        }
        return this;
    }

    private double[] room(double[] in) {
        double scale = rate / 44100.0;
        double[] out = new double[in.length];
        for (int delay : new int[] {3114, 3234, 2982, 2844}) {
            double[] line = new double[(int) (delay * scale)];
            double damp = 0;
            for (int i = 0, p = 0; i < in.length; i++, p = p + 1 == line.length ? 0 : p + 1) {
                double back = line[p];
                damp = damp * 0.45 + back * 0.55;
                line[p] = in[i] + damp * 0.84;
                out[i] += back * 0.25;
            }
        }
        for (int delay : new int[] {556, 441}) {
            double[] line = new double[(int) (delay * scale)];
            for (int i = 0, p = 0; i < out.length; i++, p = p + 1 == line.length ? 0 : p + 1) {
                double back = line[p];
                double v = out[i] - 0.5 * back;
                line[p] = v;
                out[i] = back + 0.5 * v;
            }
        }
        return out;
    }

    /**
     * Folds the last seconds over the first, so that the end runs into the start without a step. Loudness stays level
     * whether the two ends are the same wave, as in a hum, or have nothing to do with each other, as in noise.
     */
    Tape closeLoop(double overlapSeconds) {
        int over = (int) (overlapSeconds * rate);
        double[] loop = Arrays.copyOf(s, s.length - over);
        double both = 0;
        double head = 0;
        double tail = 0;
        for (int i = 0; i < over; i++) {
            double a = s[i];
            double b = s[loop.length + i];
            both += a * b;
            head += a * a;
            tail += b * b;
        }
        double alike = head * tail == 0 ? 0 : Math.clamp(both / Math.sqrt(head * tail), -0.3, 1);
        for (int i = 0; i < over; i++) {
            double in = (i + 0.5) / over;
            double out = 1 - in;
            double power = in * in + out * out + 2 * alike * in * out;
            loop[i] = (s[i] * in + s[loop.length + i] * out) / Math.sqrt(power);
        }
        s = loop;
        return this;
    }

    /** Takes out what the ear cannot hear but the speaker has to follow. */
    Tape dcBlock() {
        double out = 0;
        double last = s.length == 0 ? 0 : s[0];
        for (int i = 0; i < s.length; i++) {
            double x = s[i];
            out = 0.997 * out + x - last;
            last = x;
            s[i] = out;
        }
        return this;
    }

    /** Last step of a one-shot: no offset, no click at the end, loudest sample at {@code peak}. */
    Tape finish(double peak) {
        dcBlock();
        int fade = Math.min(s.length, rate / 200);
        for (int i = 0; i < fade; i++) {
            s[s.length - 1 - i] *= i / (double) fade;
        }
        return normalize(peak);
    }

    Tape normalize(double peak) {
        double top = peak();
        return top == 0 ? this : gain(peak / top);
    }

    double peak() {
        double top = 0;
        for (double x : s) {
            top = Math.max(top, Math.abs(x));
        }
        return top;
    }

    double rms() {
        double sum = 0;
        for (double x : s) {
            sum += x * x;
        }
        return s.length == 0 ? 0 : Math.sqrt(sum / s.length);
    }

    /** Brings the average loudness to a level in dB below full scale, giving way if peaks would pass {@code top}. */
    Tape level(double decibels, double top) {
        double rms = rms();
        return rms == 0 ? this : gain(Math.min(Math.pow(10, decibels / 20) / rms, top / peak()));
    }

    short[] toShorts() {
        short[] out = new short[s.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) Math.clamp(Math.round(s[i] * 32767), -32768, 32767);
        }
        return out;
    }
}
