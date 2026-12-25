package io.worxbend.lodeember.client.audio;

/**
 * Mixes the music stems and the bed of ambience into one stream. Layers come and go on bar lines, so nothing ever starts
 * in the middle of a phrase. No device in here: the audio thread asks for blocks, tests do the same.
 *
 * <p>The setters may be called from another thread than {@link #fill}.
 */
final class Mixer {
    /** Seconds for one piece of music to give way to the next. */
    private static final double CROSSFADE = 2.5;
    private static final double DUCKED = Math.pow(10, -5 / 20.0);
    private static final double DUCK_SECONDS = 0.4;
    private static final double MUFFLE_HERTZ = 500;

    /** One piece of music that is ready to play. @param bar samples in a bar */
    record Track(String id, short[][] stems, int bar) {}

    private static final class Deck {
        final Track track;
        final double[] layer = new double[Composer.STEMS];
        final boolean[] open = new boolean[Composer.STEMS];
        int at;
        double level;

        Deck(Track track) {
            this.track = track;
        }
    }

    private static final class Bed {
        final short[] samples;
        int at;
        double level;

        Bed(short[] samples) {
            this.samples = samples;
        }
    }

    private Deck deck;
    private Deck leaving;
    private Bed bed;
    private Bed leavingBed;
    private int intensity;
    private int calmBars;
    private double duck;
    private double ducked = 1;
    private boolean muffled;
    private double muffle;
    private double low1;
    private double low2;
    private double musicVolume = 1;
    private double ambienceVolume = 1;
    private double music = 1;
    private double ambience = 1;
    private double last;

    /** Changes to this piece, or to silence for null. */
    synchronized void play(Track track) {
        if (deck != null) {
            leaving = deck;
        }
        deck = track == null ? null : new Deck(track);
    }

    synchronized void bed(short[] samples) {
        if (bed != null) {
            leavingBed = bed;
        }
        bed = samples == null || samples.length == 0 ? null : new Bed(samples);
    }

    /** Layers up to this one should sound: 0 to 3. */
    synchronized void intensity(int layers) {
        intensity = layers;
    }

    synchronized void calm() {
        calmBars = 2;
    }

    synchronized void duck() {
        duck = DUCK_SECONDS;
    }

    synchronized void muffle(boolean on) {
        muffled = on;
    }

    synchronized void volume(double newMusic, double newAmbience) {
        musicVolume = newMusic;
        ambienceVolume = newAmbience;
    }

    /** Writes the next stretch at twice the rate of the stems. The length must be even. */
    synchronized void fill(short[] out) {
        double dt = 1.0 / Composer.RATE;
        double fade = dt / CROSSFADE;
        double edge = 1 - Math.exp(-2 * Math.PI * MUFFLE_HERTZ * dt);
        for (int i = 0; i < out.length; i += 2) {
            double tune = 0;
            if (deck != null) {
                deck.level = Math.min(1, deck.level + fade);
                tune += step(deck);
            }
            if (leaving != null) {
                leaving.level -= fade;
                tune += step(leaving);
                leaving = leaving.level <= 0 ? null : leaving;
            }
            duck -= dt;
            ducked += ((duck > 0 ? DUCKED : 1) - ducked) * dt * 12;
            muffle += ((muffled ? 1 : 0) - muffle) * dt * 8;
            low1 += (tune - low1) * edge;
            low2 += (low1 - low2) * edge;
            tune += (low2 - tune) * muffle;
            music += (musicVolume - music) * dt * 20;
            ambience += (ambienceVolume - ambience) * dt * 20;
            double x = soft(tune * ducked * music + bedSample(fade) * ambience * (1 - 0.6 * muffle));
            out[i] = (short) Math.round((last + x) * 0.5 * 32767);
            out[i + 1] = (short) Math.round(x * 32767);
            last = x;
        }
    }

    private double step(Deck d) {
        int bar = d.track.bar();
        if (d.at % bar == 0) {
            boolean calm = d == deck && calmBars > 0;
            for (int s = 0; s < Composer.STEMS; s++) {
                d.open[s] = s == 0 || s <= intensity && !calm;
            }
            if (calm) {
                calmBars--;
            }
        }
        double sum = 0;
        for (int s = 0; s < Composer.STEMS; s++) {
            // In over one bar, out over four.
            d.layer[s] = Math.clamp(d.layer[s] + (d.open[s] ? 1.0 : calmBars > 0 ? -1 : -0.25) / bar, 0, 1);
            if (d.layer[s] > 0) {
                sum += d.track.stems()[s][d.at] / 32768.0 * d.layer[s];
            }
        }
        d.at = d.at + 1 == d.track.stems()[0].length ? 0 : d.at + 1;
        return sum * Math.max(0, d.level);
    }

    private double bedSample(double fade) {
        double sum = 0;
        if (bed != null) {
            bed.level = Math.min(1, bed.level + fade);
            sum += next(bed);
        }
        if (leavingBed != null) {
            leavingBed.level -= fade;
            sum += next(leavingBed);
            leavingBed = leavingBed.level <= 0 ? null : leavingBed;
        }
        return sum;
    }

    private static double next(Bed b) {
        double x = b.samples[b.at] / 32768.0 * Math.max(0, b.level);
        b.at = b.at + 1 == b.samples.length ? 0 : b.at + 1;
        return x;
    }

    /** Leaves quiet sound alone and rounds off what would clip. */
    private static double soft(double x) {
        double a = Math.abs(x);
        return a <= 0.7 ? x : Math.signum(x) * (0.7 + 0.27 * Math.tanh((a - 0.7) / 0.27));
    }
}
