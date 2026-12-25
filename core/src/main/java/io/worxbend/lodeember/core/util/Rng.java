package io.worxbend.lodeember.core.util;

/** Small xorshift32 stream, seeded through a 64-bit mixer. The only source of randomness allowed in core. */
public final class Rng {
    private int state;

    public Rng(long seed) {
        reseed(seed);
    }

    /** An independent stream per purpose, for example {@code Rng.of(runSeed, "director")}. */
    public static Rng of(long seed, String stream) {
        return new Rng(mix(seed) ^ (stream.hashCode() * 0x9E3779B97F4A7C15L));
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    public void reseed(long seed) {
        state = (int) mix(seed) | 1;
    }

    public int next() {
        state ^= state << 13;
        state ^= state >>> 17;
        state ^= state << 5;
        return state;
    }

    /** Uniform in 0 (inclusive) to n (exclusive). */
    public int below(int n) {
        return (int) (((next() & 0xFFFFFFFFL) * n) >>> 32);
    }

    /** Uniform in lo to hi, both inclusive. */
    public int between(int lo, int hi) {
        return lo + below(hi - lo + 1);
    }

    /** Uniform in 0 (inclusive) to 1 (exclusive). */
    public float unit() {
        return (next() >>> 8) * 0x1p-24f;
    }

    public float range(float lo, float hi) {
        return lo + (hi - lo) * unit();
    }

    public boolean chance(float probability) {
        return unit() < probability;
    }
}
