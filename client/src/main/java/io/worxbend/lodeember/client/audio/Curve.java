package io.worxbend.lodeember.client.audio;

/** A value that changes over the time of a sound, in seconds: pitch, loudness, filter edge. */
@FunctionalInterface
interface Curve {
    double at(double t);

    static Curve flat(double value) {
        return _ -> value;
    }

    /** From a to b in this many seconds, evenly for the ear, then steady. Both must be above 0. */
    static Curve sweep(double a, double b, double seconds) {
        double ratio = Math.log(b / a);
        return t -> a * Math.exp(ratio * Math.min(1, t / seconds));
    }

    /** Rises in {@code attack} seconds, then dies away: 1% is left after {@code decay} more. */
    static Curve hit(double attack, double decay) {
        return t -> t < attack ? t / attack : Math.exp((attack - t) / decay * 4.6);
    }

    /** Fades in, holds, fades out. */
    static Curve swell(double in, double hold, double out) {
        return t -> Math.min(Math.min(1, t / in), Math.clamp((in + hold + out - t) / out, 0, 1));
    }

    /** Swings around a middle value. */
    static Curve wobble(double middle, double depth, double hertz) {
        return t -> middle + depth * Math.sin(2 * Math.PI * hertz * t);
    }

    /** On for the first half of each beat, with soft edges. */
    static Curve gate(Curve hertz) {
        // The phase is the integral of the rate; close enough for rates that change slowly.
        return t -> Math.clamp(0.5 + 4 * Math.sin(2 * Math.PI * t * hertz.at(t * 0.5)), 0, 1);
    }

    default Curve times(Curve other) {
        return t -> at(t) * other.at(t);
    }
}
