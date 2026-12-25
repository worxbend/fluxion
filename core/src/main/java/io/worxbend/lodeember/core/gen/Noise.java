package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.util.Rng;

/** Gradient noise, roughly -1 to 1 and 0 on average. Repeats every 256 units. */
final class Noise {
    private final float[] gx = new float[256 * 256];
    private final float[] gy = new float[256 * 256];

    Noise(long seed) {
        Rng rng = new Rng(seed);
        for (int i = 0; i < gx.length; i++) {
            double angle = rng.unit() * 2 * Math.PI;
            gx[i] = (float) StrictMath.cos(angle);
            gy[i] = (float) StrictMath.sin(angle);
        }
    }

    float at(float x, float y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float fx = x - xi;
        float fy = y - yi;
        float u = fx * fx * fx * (fx * (fx * 6 - 15) + 10);
        float v = fy * fy * fy * (fy * (fy * 6 - 15) + 10);
        float top = lerp(dot(xi, yi, fx, fy), dot(xi + 1, yi, fx - 1, fy), u);
        float bottom = lerp(dot(xi, yi + 1, fx, fy - 1), dot(xi + 1, yi + 1, fx - 1, fy - 1), u);
        return 1.5f * lerp(top, bottom, v);
    }

    /** Octaves of halving size and strength. */
    float fractal(float x, float y, int octaves) {
        float sum = 0;
        float weight = 1;
        float total = 0;
        for (int i = 0; i < octaves; i++) {
            sum += weight * at(x + i * 17.3f, y + i * 31.7f);
            total += weight;
            weight *= 0.5f;
            x *= 2;
            y *= 2;
        }
        return sum / total;
    }

    private float dot(int x, int y, float dx, float dy) {
        int i = (y & 255) << 8 | x & 255;
        return gx[i] * dx + gy[i] * dy;
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
