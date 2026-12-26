package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Canvas;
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
    /** Px across what openness looks at, and the open share of it by the number of solid px in it. */
    private static final int SIDE = 2 * WIDE + 1;
    private static final float[] SHARE = new float[16 * SIDE * SIDE + 1];
    /** Materials that may give light. Everything can while it burns. */
    private static final boolean[] GLOWS = new boolean[256];

    static {
        for (int solid = 0; solid <= 16; solid++) {
            STRAIGHT[solid] = AIR + (ROCK - AIR) * solid / 16;
            DIAGONAL[solid] = (float) Math.pow(STRAIGHT[solid], 1.414);
        }
        float[] glow = MaterialTiles.get().glow;
        for (int rock = 0; rock < SHARE.length; rock++) {
            SHARE[rock] = 1 - rock / (16f * SIDE * SIDE);
        }
        for (int m = 0; m < glow.length; m++) {
            GLOWS[m] = glow[m] > 0 || m == Mat.BLASTSPAR;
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
    /** What each channel of each cell lets through, straight on and across. */
    private final float[] straight = new float[W * H * 3];
    private final float[] diagonal = new float[W * H * 3];
    private final float[] arriving = new float[W * 3];
    /** The last sweep that changed a row. */
    private final int[] movedIn = new int[H];
    /** Where the columns of the view lie between those of the grid. */
    private final int[] columnAt = new int[Canvas.W];
    private final float[] columnPart = new float[Canvas.W];
    private int rowAt;
    private float rowPart;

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
                        if (!GLOWS[m] && (c & Cell.BURNING) == 0) {
                            continue;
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
        for (int i = 0; i < solid.length; i++) {
            for (int k = i * 3; k < i * 3 + 3; k++) {
                straight[k] = STRAIGHT[solid[i]];
                diagonal[k] = DIAGONAL[solid[i]];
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
                boolean whole = b - a == SIDE && r - l == SIDE;
                open[y * W + x] = whole ? SHARE[rock] : 1 - rock / (16f * (b - a) * (r - l));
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

    /** Lets the light spread. Each round goes there and back once, unless all light has arrived before. */
    void flow(int rounds) {
        Arrays.fill(movedIn, 0);
        for (int sweep = 1; sweep <= 2 * rounds; sweep++) {
            int dir = (sweep & 1) != 0 ? 1 : -1;
            for (int n = 0; n < H - 2; n++) {
                int y = dir > 0 ? 1 + n : H - 2 - n;
                // Going the same way twice changes nothing, unless something else moved in between.
                if ((sweep <= 2 || movedIn[y] >= sweep - 1 || movedIn[y - dir] >= sweep - 1) && spread(y, dir)) {
                    movedIn[y] = sweep;
                }
            }
        }
        soften();
    }

    /** Light comes into a row from the one before it and along the row. True if any did. */
    private boolean spread(int y, int dir) {
        float[] l = light;
        float[] in = arriving;
        int row = y * W * 3;
        int from = (y - dir) * W * 3;
        // From the other row first: nothing in it depends on its neighbours, so the machine does several at once.
        for (int k = 3; k < W * 3 - 3; k++) {
            in[k] = Math.max(l[from + k] * straight[row + k], Math.max(l[from + k - 3], l[from + k + 3]) * diagonal[row + k]);
        }
        boolean moved = false;
        int o = dir > 0 ? 3 : W * 3 - 6;
        float r = l[row + o - 3 * dir];
        float g = l[row + o - 3 * dir + 1];
        float b = l[row + o - 3 * dir + 2];
        for (int m = 0; m < W - 2; m++, o += 3 * dir) {
            float t = straight[row + o];
            r = Math.max(in[o], r * t);
            g = Math.max(in[o + 1], g * t);
            b = Math.max(in[o + 2], b * t);
            float r0 = l[row + o];
            float g0 = l[row + o + 1];
            float b0 = l[row + o + 2];
            if (r > r0 || g > g0 || b > b0) {
                moved = true;
                l[row + o] = r = Math.max(r, r0);
                l[row + o + 1] = g = Math.max(g, g0);
                l[row + o + 2] = b = Math.max(b, b0);
            } else {
                r = r0;
                g = g0;
                b = b0;
            }
        }
        return moved;
    }

    /** Rounds off the octagons a maximum rule leaves behind. */
    private void soften() {
        for (int y = 1; y < H - 1; y++) {
            int end = (y * W + W - 1) * 3;
            for (int k = (y * W + 1) * 3; k < end; k++) {
                float cross = light[k - 3] + light[k + 3] + light[k - 3 * W] + light[k + 3 * W];
                float corners = light[k - 3 * W - 3] + light[k - 3 * W + 3] + light[k + 3 * W - 3] + light[k + 3 * W + 3];
                smooth[k] = (light[k] * 4 + cross * 2 + corners) / 16;
            }
        }
        for (int y = 1; y < H - 1; y++) {
            int from = (y * W + 1) * 3;
            System.arraycopy(smooth, from, light, from, (W - 2) * 3);
        }
    }

    /** Strongest channel at a world position. */
    float at(float wx, float wy) {
        int gx = Math.clamp(Math.floorDiv((int) wx - x0, CELL), 0, W - 1);
        int gy = Math.clamp(Math.floorDiv((int) wy - y0, CELL), 0, H - 1);
        int o = (gy * W + gx) * 3;
        return Math.max(light[o], Math.max(light[o + 1], light[o + 2]));
    }

    /** Says where the view begins, for {@link #openAt}. */
    void columns(int left) {
        for (int x = 0; x < columnAt.length; x++) {
            float fx = (left + x - x0) / (float) CELL - 0.5f;
            columnAt[x] = (int) fx;
            columnPart[x] = fx - (int) fx;
        }
    }

    /** Says which row {@link #openAt} is about. */
    void row(int wy) {
        float fy = (wy - y0) / (float) CELL - 0.5f;
        rowAt = (int) fy * W;
        rowPart = fy - (int) fy;
    }

    /** Openness at a column of the view in the current row, interpolated. */
    float openAt(int x) {
        int i = rowAt + columnAt[x];
        float u = columnPart[x];
        float a = open[i] + (open[i + 1] - open[i]) * u;
        float b = open[i + W] + (open[i + W + 1] - open[i + W]) * u;
        return a + (b - a) * rowPart;
    }
}
