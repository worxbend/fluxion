package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.cell.CellWorld;

/**
 * Up to 2000 pixels for looks only; when full, the oldest goes. Each runs down a colour ramp while it lives. No GL and
 * no effect on the simulation.
 */
final class Particles {
    static final int MOST = 2000;
    static final float GRAVITY = 520;

    /**
     * How a particle looks and moves.
     *
     * @param from ramp level at birth @param to at death
     * @param glow own light, 0 to 1; fades with the ramp
     * @param size 1 or 2 px, or less than 0 for a line of that many px along its way
     * @param fall share of gravity; below 0 it rises
     * @param drag share of speed kept each tick
     * @param bodily stops at rock
     */
    record Kind(int[] ramp, float from, float to, float glow, int size, float fall, float drag, boolean bodily) {}

    /** Receives what to draw: a filled rectangle in world px. */
    interface Painter {
        void fill(int x, int y, int w, int h, int rgb, float glow);
    }

    private final Kind[] kind = new Kind[MOST];
    private final float[] x = new float[MOST];
    private final float[] y = new float[MOST];
    private final float[] vx = new float[MOST];
    private final float[] vy = new float[MOST];
    private final int[] age = new int[MOST];
    private final int[] life = new int[MOST];
    private int next;

    void add(Kind k, float px, float py, float speedX, float speedY, int ticks) {
        kind[next] = k;
        x[next] = px;
        y[next] = py;
        vx[next] = speedX;
        vy[next] = speedY;
        age[next] = 0;
        life[next] = Math.max(1, ticks);
        next = (next + 1) % MOST;
    }

    void tick(CellWorld world) {
        for (int i = 0; i < MOST; i++) {
            Kind k = kind[i];
            if (k == null) {
                continue;
            }
            if (++age[i] >= life[i]) {
                kind[i] = null;
                continue;
            }
            vy[i] += k.fall * GRAVITY / 60;
            vx[i] *= k.drag;
            vy[i] *= k.drag;
            float nx = x[i] + vx[i] / 60;
            float ny = y[i] + vy[i] / 60;
            if (k.bodily && WorldPainter.solid(world.mat((int) Math.floor(nx), (int) Math.floor(ny)))) {
                // Slides and soon fades where it landed.
                vx[i] = 0;
                vy[i] = 0;
                age[i] += 2;
                continue;
            }
            x[i] = nx;
            y[i] = ny;
        }
    }

    int count() {
        int n = 0;
        for (Kind k : kind) {
            n += k != null ? 1 : 0;
        }
        return n;
    }

    void clear() {
        java.util.Arrays.fill(kind, null);
    }

    void draw(Painter out) {
        for (int i = 0; i < MOST; i++) {
            Kind k = kind[i];
            if (k == null) {
                continue;
            }
            float done = (float) age[i] / life[i];
            int rgb = Palette.at(k.ramp, k.from + (k.to - k.from) * done);
            float glow = k.glow * (1 - done * 0.5f);
            int px = (int) Math.floor(x[i]);
            int py = (int) Math.floor(y[i]);
            if (k.size > 0) {
                out.fill(px, py, k.size, k.size, rgb, glow);
            } else {
                double speed = Math.hypot(vx[i], vy[i]);
                int length = Math.max(1, Math.round(-k.size * (1 - done)));
                for (int s = 0; s < length && speed > 0; s++) {
                    out.fill((int) Math.floor(x[i] - vx[i] / speed * s), (int) Math.floor(y[i] - vy[i] / speed * s), 1, 1, rgb, glow);
                }
            }
        }
    }
}
