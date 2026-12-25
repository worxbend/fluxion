package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import java.util.Arrays;

/**
 * Light that flows around corners, art-audio.md 6.1. One light cell covers 4 x 4 px and is fixed to the world, so light
 * does not crawl while the camera moves. Plain Java, no GL.
 */
final class LightGrid {
    static final int CELL = 4;
    /** Px around the view that still count. */
    static final int MARGIN = 64;
    static final int W = (480 + 2 * MARGIN) / CELL + 1;
    static final int H = (270 + 2 * MARGIN) / CELL + 2;
    /** How far openness looks around, in light cells. */
    private static final int WIDE = 11;
    private static final float AIR = 0.945f;
    private static final float ROCK = 0.70f;
    private static final float[] STRAIGHT = new float[17];
    private static final float[] DIAGONAL = new float[17];

    static {
        for (int solid = 0; solid <= 16; solid++) {
            STRAIGHT[solid] = AIR + (ROCK - AIR) * solid / 16;
            DIAGONAL[solid] = (float) Math.pow(STRAIGHT[solid], 1.414);
        }
    }

    /** World px of the grid's corner, multiples of 4. */
    int x0;
    int y0;
    final float[] light = new float[W * H * 3];
    /** Solid px in each cell, 0 to 16. */
    private final byte[] solid = new byte[W * H];
    /** Share of open space in the wide surroundings. */
    private final float[] open = new float[W * H];
    private final int[] sums = new int[(W + 1) * (H + 1)];
    private final float[] smooth = new float[W * H * 3];

    /** Reads the world: what blocks light and what gives it. Clears all light first. */
    void read(CellWorld world, int left, int top) {
        x0 = left - MARGIN & -CELL;
        y0 = top - MARGIN & -CELL;
        Arrays.fill(light, 0);
        MaterialTiles tiles = MaterialTiles.get();
        for (int gy = 0; gy < H; gy++) {
            for (int gx = 0; gx < W; gx++) {
                int wx = x0 + gx * CELL;
                int wy = y0 + gy * CELL;
                int i = gy * W + gx;
                if (wx < 0 || wy < 0 || wx + CELL > world.w || wy + CELL > world.h) {
                    solid[i] = (byte) (wy < 0 ? 0 : 16);
                    continue;
                }
                int n = 0;
                float best = 0;
                int color = 0;
                int at = world.idx(wx, wy);
                for (int y = 0; y < CELL; y++, at += world.stride - CELL) {
                    for (int x = 0; x < CELL; x++, at++) {
                        int c = world.cells[at];
                        if (c == 0) {
                            continue;
                        }
                        int m = c & Cell.MAT_MASK;
                        if (WorldPainter.solid(m)) {
                            n++;
                        }
                        float glow = tiles.glow[m];
                        int shine = tiles.shine[m];
                        if ((c & Cell.BURNING) != 0) {
                            glow = 0.8f;
                            shine = 0xf97a1c;
                        } else if (m == Mat.BLASTSPAR && Cell.timer(c) >= 128) {
                            glow = 1;
                        }
                        if (glow > best) {
                            best = glow;
                            color = shine;
                        }
                    }
                }
                solid[i] = (byte) n;
                if (best > 0) {
                    raise(i, color, best * 0.95f);
                }
            }
        }
        spaciousness();
    }

    private void spaciousness() {
        for (int y = 0; y < H; y++) {
            int run = 0;
            for (int x = 0; x < W; x++) {
                run += solid[y * W + x];
                sums[(y + 1) * (W + 1) + x + 1] = sums[y * (W + 1) + x + 1] + run;
            }
        }
        for (int y = 0; y < H; y++) {
            int a = Math.max(0, y - WIDE);
            int b = Math.min(H, y + WIDE + 1);
            for (int x = 0; x < W; x++) {
                int l = Math.max(0, x - WIDE);
                int r = Math.min(W, x + WIDE + 1);
                int rock = sums[b * (W + 1) + r] - sums[a * (W + 1) + r] - sums[b * (W + 1) + l] + sums[a * (W + 1) + l];
                open[y * W + x] = 1 - rock / (16f * (b - a) * (r - l));
            }
        }
    }

    /** Adds a lamp at a world position. Lights do not add up; the stronger one wins. */
    void source(float wx, float wy, int rgb, float strength) {
        int gx = Math.floorDiv((int) wx - x0, CELL);
        int gy = Math.floorDiv((int) wy - y0, CELL);
        if (gx >= 0 && gy >= 0 && gx < W && gy < H) {
            raise(gy * W + gx, rgb, strength);
        }
    }

    private void raise(int i, int rgb, float strength) {
        for (int k = 0; k < 3; k++) {
            light[i * 3 + k] = Math.max(light[i * 3 + k], (rgb >> 16 - 8 * k & 255) / 255f * strength);
        }
    }

    /** Lets the light spread. Each round goes there and back once. */
    void flow(int rounds) {
        for (int round = 0; round < rounds; round++) {
            sweep(1);
            sweep(-1);
        }
        soften();
    }

    private void sweep(int dir) {
        float[] l = light;
        for (int n = 0; n < H - 2; n++) {
            int y = dir > 0 ? 1 + n : H - 2 - n;
            for (int m = 0; m < W - 2; m++) {
                int x = dir > 0 ? 1 + m : W - 2 - m;
                int i = y * W + x;
                float t = STRAIGHT[solid[i]];
                float d = DIAGONAL[solid[i]];
                int o = i * 3;
                int before = (i - dir) * 3;
                int above = (i - dir * W) * 3;
                int corner = (i - dir * W - dir) * 3;
                int other = (i - dir * W + dir) * 3;
                for (int k = 0; k < 3; k++) {
                    float v = Math.max(l[before + k], l[above + k]) * t;
                    float w = Math.max(l[corner + k], l[other + k]) * d;
                    l[o + k] = Math.max(l[o + k], Math.max(v, w));
                }
            }
        }
    }

    /** Rounds off the octagons a maximum rule leaves behind. */
    private void soften() {
        System.arraycopy(light, 0, smooth, 0, light.length);
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                int o = (y * W + x) * 3;
                for (int k = o; k < o + 3; k++) {
                    float cross = light[k - 3] + light[k + 3] + light[k - 3 * W] + light[k + 3 * W];
                    float corners = light[k - 3 * W - 3] + light[k - 3 * W + 3] + light[k + 3 * W - 3] + light[k + 3 * W + 3];
                    smooth[k] = (light[k] * 4 + cross * 2 + corners) / 16;
                }
            }
        }
        System.arraycopy(smooth, 0, light, 0, light.length);
    }

    /** Strongest channel at a world position. */
    float at(float wx, float wy) {
        int gx = Math.clamp(Math.floorDiv((int) wx - x0, CELL), 0, W - 1);
        int gy = Math.clamp(Math.floorDiv((int) wy - y0, CELL), 0, H - 1);
        int o = (gy * W + gx) * 3;
        return Math.max(light[o], Math.max(light[o + 1], light[o + 2]));
    }

    /** Openness along a row of px, interpolated. */
    void openness(int left, int wy, float[] row) {
        float fy = (wy - y0) / (float) CELL - 0.5f;
        int gy = (int) fy;
        float v = fy - gy;
        for (int x = 0; x < row.length; x++) {
            float fx = (left + x - x0) / (float) CELL - 0.5f;
            int gx = (int) fx;
            float u = fx - gx;
            int i = gy * W + gx;
            float a = open[i] + (open[i + 1] - open[i]) * u;
            float b = open[i + W] + (open[i + W + 1] - open[i + W]) * u;
            row[x] = a + (b - a) * v;
        }
    }
}
