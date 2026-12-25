package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Step 3: the large shapes, on a grid of 4 px. A value is roughly the distance to the nearest wall in px: positive in
 * rock, negative in the open. Each layer has its own way of making caves, tuned to the open share of the design.
 */
final class Caves {
    static final int STEP = 4;
    static final int W = CellWorld.DEFAULT_W / STEP;
    static final int H = CellWorld.DEFAULT_H / STEP;
    /** No cave above this row: only the shaft opens to the sky. */
    private static final int CAVE_TOP = 486;

    private final float[] depth = new float[W * H];
    private final Noise broad;
    private final Noise fine;
    private final Noise warp;
    private final Plan plan;

    Caves(Plan plan, long seed) {
        this.plan = plan;
        broad = new Noise(Rng.mix(seed ^ 0xCA7E1));
        fine = new Noise(Rng.mix(seed ^ 0xCA7E2));
        warp = new Noise(Rng.mix(seed ^ 0xCA7E3));
        IntStream.range(0, H).parallel().forEach(this::row);
        Arrays.stream(new int[] {1, 2, 3, 4}).parallel().forEach(this::tune);
        edges();
        for (Room r : plan.rooms) {
            shape(r);
        }
        tube();
        clean(true, 45);
        clean(false, 60);
    }

    /** Distance to the nearest wall at a cell, between the grid points. */
    float at(float x, float y) {
        float gx = Math.clamp(x / STEP - 0.5f, 0, W - 1.001f);
        float gy = Math.clamp(y / STEP - 0.5f, 0, H - 1.001f);
        int i = (int) gx;
        int j = (int) gy;
        int at = j * W + i;
        float fx = gx - i;
        return Noise.lerp(Noise.lerp(depth[at], depth[at + 1], fx), Noise.lerp(depth[at + W], depth[at + W + 1], fx), gy - j);
    }

    private void row(int j) {
        float y = j * STEP + 2;
        for (int i = 0; i < W; i++) {
            float x = i * STEP + 2;
            BiomeDef b = Biomes.at((int) y);
            float d = raw(b.tier(), x, y);
            // Melt the two styles into each other near a boundary.
            int up = b.tier() > 1 ? (int) y - b.y0() : 999;
            int down = b.tier() < 4 ? b.y1() - (int) y : 999;
            if (up < 60) {
                d = Noise.lerp(raw(b.tier() - 1, x, y), d, 0.5f + up / 120f);
            } else if (down < 60) {
                d = Noise.lerp(raw(b.tier() + 1, x, y), d, 0.5f + down / 120f);
            }
            depth[j * W + i] = d;
        }
    }

    /** The cave style of a layer, before tuning. Scaled so that it changes by about 1 per px. */
    private float raw(int tier, float x, float y) {
        float wx = x + 26 * warp.at(x / 110, y / 110);
        float wy = y + 26 * warp.at(x / 110 + 40, y / 110 + 9);
        return switch (tier) {
            // Burrows: long winding galleries that swell into round chambers.
            case 0, 1 -> {
                float gallery = Math.abs(broad.fractal(wx / 230, wy / 105, 2)) * 96 - 9 - 9 * fine.at(x / 130, y / 90);
                float chamber = 34 - 78 * broad.fractal(wx / 150 + 70, wy / 78 + 30, 2);
                yield smoothMin(gallery, chamber, 14);
            }
            // Bedded sandstone: wide low caves one above the other, broken by a few steep chimneys.
            case 2 -> {
                float bed = 26 - 74 * broad.fractal(wx / 250 + 20, wy / 66 + 60, 3);
                float chimney = Math.abs(fine.fractal(wx / 120 + 80, wy / 420, 2)) * 90 - 5;
                yield smoothMin(bed, Math.max(chimney, 12 - 60 * fine.at(x / 300, y / 170)), 12);
            }
            // Great halls, taller than wide, with pillars left standing in them.
            case 3 -> {
                float hall = 20 - 118 * broad.fractal(wx / 210 + 50, wy / 250 + 10, 2);
                float pillar = 15 - 130 * Math.abs(fine.fractal(x / 105 + 12, y / 700, 2));
                float crack = Math.abs(broad.at(wx / 190 + 90, wy / 110)) * 80 - 8;
                yield smoothMin(Math.max(hall, pillar), crack, 10);
            }
            // Slanting cracks between flat, wide magma chambers.
            default -> {
                float slant = wx + wy * 0.7f;
                float crack = Math.abs(broad.fractal(slant / 190 + 33, wy / 260, 2)) * 92 - 8;
                float chamber = 30 - 84 * broad.fractal(wx / 210 + 11, wy / 84 + 77, 2);
                yield smoothMin(crack, chamber, 12);
            }
        };
    }

    /** Shifts a layer so that caves, rooms and route together open the share the design asks for. */
    private void tune(int tier) {
        BiomeDef b = Biomes.BY_TIER.get(tier);
        int j0 = Math.max(b.y0(), CAVE_TOP) / STEP;
        int j1 = b.y1() / STEP;
        int rooms = 0;
        for (Room r : plan.rooms) {
            if (r.tier() == tier) {
                rooms += r.w() * r.h() * 3 / 4;
            }
        }
        float route = 32f * plan.route.length() * (b.y1() - b.y0()) / (Plan.ROUTE_END - Plan.GROUND);
        // Rooms and route overlap with caves that would be there anyway.
        float extra = (rooms + route) * (1 - b.openShare()) / (STEP * STEP);
        int[] histogram = new int[512];
        for (int j = j0; j < j1; j++) {
            for (int i = 0; i < W; i++) {
                histogram[Math.clamp((int) (depth[j * W + i] * 2) + 256, 0, 511)]++;
            }
        }
        float want = b.openShare() * W * (b.y1() - b.y0()) / STEP - extra;
        int bin = 0;
        for (float sum = 0; bin < 511 && sum < want; bin++) {
            sum += histogram[bin];
        }
        float shift = (bin - 256) / 2f;
        for (int k = j0 * W; k < j1 * W; k++) {
            depth[k] -= shift;
        }
    }

    private void shape(Room r) {
        int m = r.shell() + 12;
        for (int j = Math.max(0, r.top() - m) / STEP; j <= Math.min(H - 1, (r.y() + m) / STEP); j++) {
            for (int i = Math.max(0, r.left() - m) / STEP; i <= Math.min(W - 1, (r.right() + m) / STEP); i++) {
                float x = i * STEP + 2;
                float y = j * STEP + 2;
                float d = distance(r, x, y);
                int at = j * W + i;
                if (r.kind().sealed()) {
                    depth[at] = Math.max(depth[at], r.shell() - d);
                    continue;
                }
                boolean basin = r.kind() == Room.Kind.LAKE && y > r.y() - r.h() * 0.55f
                        || r.kind() == Room.Kind.DOME && y < r.y() - r.h() * 0.45f;
                boolean floor = y >= r.y() && x > r.left() - 8 && x < r.right() + 8;
                if (basin || floor && r.kind() != Room.Kind.LAKE) {
                    // Solid rock below a lake, a gas dome's roof and every floor.
                    depth[at] = Math.max(depth[at], Math.min(r.shell() - d, 12));
                }
                float rough = switch (r.kind()) {
                    case GATE, CACHE -> 0;
                    case LAKE, DOME -> 16 * fine.at(x / 58, y / 44) + 6 * fine.at(x / 21, y / 21);
                    default -> 7 * fine.at(x / 34, y / 34);
                };
                depth[at] = smoothMin(depth[at], floor ? Math.max(d, y - r.y()) : d + rough, 6);
            }
        }
    }

    /** Distance to the outline of a room: negative inside. */
    private static float distance(Room r, float x, float y) {
        float dx = x - r.x();
        float dy = y - (r.y() - r.h() / 2f);
        return switch (r.kind()) {
            case LAKE -> ellipse(dx, dy, r.w() / 2f, r.h() / 2f);
            case DOME, CRUCIBLE, SHRINE, BOILER, CACHE ->
                Math.max(ellipse(dx, y - r.y(), r.w() / 2f, r.h()), y - r.y());
            default -> {
                float ox = Math.abs(dx) - r.w() / 2f;
                float oy = Math.abs(dy) - r.h() / 2f;
                yield ox > 0 && oy > 0 ? Tube.dist(ox, oy) : Math.max(ox, oy);
            }
        };
    }

    /** Flat-shouldered ellipse, so that rooms use most of their box. */
    private static float ellipse(float dx, float dy, float a, float b) {
        float u = dx * dx / (a * a);
        float v = dy * dy / (b * b);
        // Between an ellipse and a box.
        float r = (float) Math.sqrt(0.5f * (u + v) + 0.5f * (float) Math.sqrt(u * u + v * v));
        return (r - 1) * Math.min(a, b);
    }

    /** The main route: a wandering tube a little wider than its guaranteed 26 px. */
    private void tube() {
        Tube route = plan.route;
        for (int k = 0; k < route.size(); k += 2) {
            float x = route.x()[k];
            float y = route.y()[k];
            if (y < CAVE_TOP + 20) {
                stamp(x, y, 14);
                continue;
            }
            // Off centre and of uneven width, so that it does not look drilled.
            float aside = 11 * fine.at(k / 17f, 9.1f);
            float r = 19 + 9 * fine.at(k / 13f, 3.3f);
            stamp(x + aside, y + 8 * fine.at(k / 15f, 21.7f), Math.max(r, 12));
        }
        // It widens into a low hall at some of its bends.
        for (int k = 60; k < route.size(); k += 62) {
            float want = fine.at(k * 0.37f, 55.5f);
            float x = route.x()[k];
            float y = route.y()[k];
            if (want > -0.15f && y > CAVE_TOP + 90 && plan.rooms.stream().allMatch(r -> !r.near((int) x - 90, (int) y - 40,
                    (int) x + 90, (int) y + 40, r.shell()))) {
                hollow(x, y, 48 + 50 * want, 26 + 18 * want);
            }
        }
    }

    private void hollow(float cx, float cy, float a, float b) {
        for (int j = Math.max(0, (int) (cy - b - 20) / STEP); j <= Math.min(H - 1, (int) (cy + b + 20) / STEP); j++) {
            for (int i = Math.max(0, (int) (cx - a - 20) / STEP); i <= Math.min(W - 1, (int) (cx + a + 20) / STEP); i++) {
                float x = i * STEP + 2;
                float y = j * STEP + 2;
                float d = ellipse(x - cx, y - cy, a, b) + 12 * fine.at(x / 40, y / 32);
                depth[j * W + i] = smoothMin(depth[j * W + i], d, 8);
            }
        }
    }

    private void stamp(float cx, float cy, float r) {
        int m = (int) r + 10;
        for (int j = Math.max(0, (int) (cy - m) / STEP); j <= Math.min(H - 1, (int) (cy + m) / STEP); j++) {
            for (int i = Math.max(0, (int) (cx - m) / STEP); i <= Math.min(W - 1, (int) (cx + m) / STEP); i++) {
                float d = Tube.dist(i * STEP + 2 - cx, j * STEP + 2 - cy) - r;
                depth[j * W + i] = Math.min(depth[j * W + i], d);
            }
        }
    }

    private void edges() {
        for (int j = 0; j < H; j++) {
            float y = j * STEP + 2;
            for (int i = 0; i < W; i++) {
                float x = i * STEP + 2;
                float side = 38 + 22 * fine.fractal(y / 90, x < 999 ? 0.5f : 90.5f, 3) - Math.min(x, CellWorld.DEFAULT_W - x);
                float keep = Math.max(side, y - (Plan.ROUTE_END + 12 + 12 * fine.at(x / 70, 11.5f)));
                keep = Math.max(keep, (CAVE_TOP + 20 - y) * 0.6f);
                depth[j * W + i] = Math.max(depth[j * W + i], keep);
            }
        }
    }

    /** Fills caves, or removes floating rocks, that are smaller than {@code least} grid points. */
    private void clean(boolean open, int least) {
        boolean[] seen = new boolean[W * H];
        int[] stack = new int[W * H];
        for (int start = 0; start < W * H; start++) {
            if (seen[start] || depth[start] < 0 != open) {
                continue;
            }
            int n = 0;
            int done = 0;
            stack[n++] = start;
            seen[start] = true;
            while (done < n) {
                int k = stack[done++];
                int i = k % W;
                n = visit(k - 1, i > 0, open, seen, stack, n);
                n = visit(k + 1, i < W - 1, open, seen, stack, n);
                n = visit(k - W, k >= W, open, seen, stack, n);
                n = visit(k + W, k < W * (H - 1), open, seen, stack, n);
            }
            if (n < least) {
                for (int k = 0; k < n; k++) {
                    depth[stack[k]] = open ? 5 : -5;
                }
            }
        }
    }

    private int visit(int k, boolean inside, boolean open, boolean[] seen, int[] stack, int n) {
        if (inside && !seen[k] && depth[k] < 0 == open) {
            seen[k] = true;
            stack[n++] = k;
        }
        return n;
    }

    private static float smoothMin(float a, float b, float k) {
        float h = Math.max(k - Math.abs(a - b), 0) / k;
        return Math.min(a, b) - h * h * k * 0.25f;
    }
}
