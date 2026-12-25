package io.worxbend.lodeember.core.gen;

/** A line through the rock as points about 4 px apart: the main route, or a tunnel joining a room to it. */
record Tube(float[] x, float[] y) {
    int size() {
        return x.length;
    }

    float length() {
        float sum = 0;
        for (int i = 1; i < x.length; i++) {
            sum += dist(x[i] - x[i - 1], y[i] - y[i - 1]);
        }
        return sum;
    }

    /** Rounds the corners of a polyline and spaces its points evenly. Keeps the ends, and y stays monotonic. */
    static Tube through(float[] px, float[] py, int rounds) {
        for (int r = 0; r < rounds && px.length > 2; r++) {
            int n = px.length;
            float[] nx = new float[2 * n - 2];
            float[] ny = new float[2 * n - 2];
            nx[0] = px[0];
            ny[0] = py[0];
            int k = 1;
            for (int i = 1; i < n - 1; i++) {
                nx[k] = Noise.lerp(px[i], px[i - 1], 0.25f);
                ny[k++] = Noise.lerp(py[i], py[i - 1], 0.25f);
                nx[k] = Noise.lerp(px[i], px[i + 1], 0.25f);
                ny[k++] = Noise.lerp(py[i], py[i + 1], 0.25f);
            }
            nx[k] = px[n - 1];
            ny[k] = py[n - 1];
            px = nx;
            py = ny;
        }
        int total = 1;
        for (int i = 1; i < px.length; i++) {
            total += steps(px, py, i);
        }
        float[] x = new float[total];
        float[] y = new float[total];
        int at = 0;
        for (int i = 1; i < px.length; i++) {
            int steps = steps(px, py, i);
            for (int s = 0; s < steps; s++) {
                x[at] = Noise.lerp(px[i - 1], px[i], s / (float) steps);
                y[at++] = Noise.lerp(py[i - 1], py[i], s / (float) steps);
            }
        }
        x[at] = px[px.length - 1];
        y[at] = py[py.length - 1];
        return new Tube(x, y);
    }

    private static int steps(float[] px, float[] py, int i) {
        return Math.max(1, Math.round(dist(px[i] - px[i - 1], py[i] - py[i - 1]) / 4));
    }

    static float dist(float dx, float dy) {
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
