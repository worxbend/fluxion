package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.util.Rng;

/** Smooth value noise, 0 to 1. */
final class Noise {
    private final float[] lattice = new float[256 * 256];

    Noise(long seed) {
        Rng rng = new Rng(seed);
        for (int i = 0; i < lattice.length; i++) {
            lattice[i] = rng.unit();
        }
    }

    float at(float x, float y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float u = x - xi;
        float v = y - yi;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        float top = mix(point(xi, yi), point(xi + 1, yi), u);
        float bottom = mix(point(xi, yi + 1), point(xi + 1, yi + 1), u);
        return mix(top, bottom, v);
    }

    /** Octaves of halving size and strength, still 0 to 1. */
    float fractal(float x, float y, int octaves) {
        float sum = 0;
        float weight = 1;
        float total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += weight * at(x + i * 17, y + i * 31);
            total += weight;
            weight *= 0.5f;
            x *= 2;
            y *= 2;
        }
        return sum / total;
    }

    private float point(int x, int y) {
        return lattice[(y & 255) << 8 | x & 255];
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
