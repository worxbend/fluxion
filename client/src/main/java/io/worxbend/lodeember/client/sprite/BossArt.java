package io.worxbend.lodeember.client.sprite;

import io.worxbend.lodeember.client.gfx.Palette;

/** The Mother Furnace, facing left: a slag-plated brood engine with a furnace for a mouth. Body 64 x 48, 86 x 60 in all. */
final class BossArt {
    private static final String ID = "boss.mother_furnace";
    private static final int W = 88;
    private static final int H = 62;
    private static final TileNoise N = new TileNoise(256, 256);

    /** Her three looks: hot plates, plates cracked by cold, plates opened to vent. */
    private enum Heat { HOT, QUENCHED, VENTING }

    /**
     * @param step 0 to 3 of the walk, or -1 for planted legs
     * @param mouth how far the mouth is open, 1 being normal
     * @param sink px the body hangs lower
     * @param stone share that has turned to basalt, from the legs up
     */
    private record Pose(int step, float mouth, int sink, float stone, int lift) {}

    private BossArt() {}

    static void addTo(SpriteBook book) {
        for (Heat heat : Heat.values()) {
            String id = heat == Heat.HOT ? ID : ID + "@" + heat.ordinal();
            left(book, id, "", 60, true, 1, _ -> draw(new Pose(-1, 1, 0, 0, 0), heat));
            left(book, id, "walk", 12, true, 4, f -> draw(new Pose(f, 1, f % 2, 0, 0), heat));
            left(book, id, "lob", 6, false, 5, f -> draw(new Pose(-1, f < 3 ? 0.7f : 1.35f, f < 3 ? 2 : -1, 0, 0), heat));
            left(book, id, "stomp", 5, false, 6, f -> draw(new Pose(-1, 1, f < 3 ? -3 : 3, 0, f < 3 ? 5 : 0), heat));
            left(book, id, "inhale", 10, true, 4, f -> draw(new Pose(-1, 1.15f + 0.1f * (f % 2), -f % 2, 0, 0), heat));
            left(book, id, "cone", 10, true, 4, f -> draw(new Pose(-1, 1.45f + 0.08f * (f % 2), 1, 0, 0), heat));
            left(book, id, "charge", 6, true, 4, f -> draw(new Pose(f, 1.2f, 2, 0, 0), heat));
        }
        left(book, ID, "die", 15, false, 6, f -> draw(new Pose(-1, 1 - f * 0.14f, f, (f + 1) / 6f, 0), Heat.HOT));
    }

    /** Drawn facing left, so the right-facing picture is the flipped one. */
    private static void left(SpriteBook book, String id, String anim, int ticks, boolean loop, int frames,
            java.util.function.IntFunction<Raster> frame) {
        book.drawn(id, anim, ticks, loop, frames, f -> frame.apply(f).flipped());
    }

    private static Raster draw(Pose p, Heat heat) {
        Raster r = new Raster(W, H);
        int cx = 43;
        int cy = 27 + p.sink;
        legs(r, cx, cy, p);
        stacks(r, cx, cy, heat);
        body(r, cx, cy, heat);
        head(r, cx, cy, p, heat);
        if (p.stone > 0) {
            petrify(r, p.stone);
        }
        return r;
    }

    private static void legs(Raster r, int cx, int cy, Pose p) {
        for (int leg = 0; leg < 4; leg++) {
            int phase = p.step < 0 ? -1 : (p.step + leg * 2 + leg / 2) % 4;
            int swing = phase == 0 ? -2 : phase == 2 ? 2 : 0;
            int up = phase == 3 ? 2 : p.lift > 0 && leg < 2 ? p.lift : 0;
            int hip = cx - 20 + leg * 13;
            int floor = H - 4 - up;
            int length = floor - cy - 8;
            for (int k = 0; k <= length; k++) {
                float t = k / (float) length;
                int x = hip + Math.round(t < 0.45f ? -t * 8 : -3.6f + (t - 0.45f) * 7) + Math.round(swing * t);
                int half = t < 0.45f ? 4 : 3;
                for (int i = -half; i <= half; i++) {
                    r.px(x + i, cy + 8 + k, Math.abs(i) == half ? Palette.INK[0]
                            : Palette.at(Palette.CHITIN, 3.2f - i * 0.4f - (Math.abs(t - 0.5f) < 0.05f ? 2 : 0)));
                }
            }
            for (int i = -3; i < 4; i += 2) {
                for (int j = 0; j < 3; j++) {
                    r.px(hip + swing + i, floor + j, Palette.BONE[4 - j]);
                }
            }
        }
    }

    private static void stacks(Raster r, int cx, int cy, Heat heat) {
        for (int k = 0; k < 5; k++) {
            int vx = cx - 16 + k * 9;
            int vy = cy - (int) (22 * Math.sqrt(1 - Math.pow((vx - cx) / 31.0, 2))) - 6;
            for (int j = 0; j < 9; j++) {
                int half = 2 + j / 5;
                for (int i = -half; i <= half; i++) {
                    r.px(vx + i, vy + j, Math.abs(i) == half ? Palette.INK[0] : Palette.at(Palette.BASALT, 3.6f - i * 0.7f));
                }
            }
            if (heat != Heat.QUENCHED) {
                r.lit(vx - 1, vy, Palette.EMBER[5]);
                r.lit(vx, vy, Palette.EMBER[6]);
                r.lit(vx + 1, vy, Palette.EMBER[4]);
            }
        }
    }

    private static void body(Raster r, int cx, int cy, Heat heat) {
        for (int y = -25; y <= 16; y++) {
            for (int x = -31; x <= 31; x++) {
                double d = Math.hypot(x / 30.5, y > 0 ? y / 14.0 : y / 24.0);
                int px = cx + x;
                int py = cy + y;
                if (d > 1) {
                    continue;
                }
                if (d > 0.958) {
                    r.px(px, py, Palette.INK[0]);
                    continue;
                }
                double band = (x + y * y * 0.012 + 44) / 12 % 1;
                float v = (float) (4.3 - (x * 0.018 + y * 0.07) + (band < 0.1 ? -3 : band < 0.2 ? 1.2 : 0))
                        + N.centred(x + 100, y + 100, 5, 5, 8) * 1.8f;
                if (y > 7) {
                    r.px(px, py, Palette.at(Palette.CHITIN, v + 0.6f));
                    continue;
                }
                int[] plate = heat == Heat.QUENCHED ? Palette.SLATE : Palette.BASALT;
                r.px(px, py, Palette.at(plate, v));
                float crack = Math.abs(N.centred(x + 100, y + 100, 10, 10, 14));
                double seam = heat == Heat.VENTING ? 0.17 : 0.055;
                float width = heat == Heat.VENTING ? 0.024f : 0.013f;
                if (band < seam || crack < width) {
                    if (heat == Heat.QUENCHED) {
                        r.px(px, py, crack < width ? Palette.ICE[6] : Palette.ICE[3]);
                    } else {
                        r.lit(px, py, Palette.EMBER[heat == Heat.VENTING ? band < 0.1 ? 6 : 5 : crack < 0.006f || band < 0.03 ? 5 : 4]);
                    }
                }
            }
        }
    }

    private static void head(Raster r, int cx, int cy, Pose p, Heat heat) {
        for (int y = -13; y <= 15; y++) {
            for (int x = -17; x <= 13; x++) {
                double d = Math.hypot(x / 16.0, y / 14.0);
                if (d > 1) {
                    continue;
                }
                int px = cx - 27 + x;
                int py = cy + 5 + y;
                double mouth = Math.hypot((x + 4) / (9.0 * Math.min(1.2, p.mouth)), (y - 4) / (6.5 * p.mouth));
                if (mouth < 1) {
                    boolean upper = y < 4 && (x + 40) % 4 < 2 && mouth > 0.62;
                    boolean lower = y > 4 && (x + 41) % 4 < 2 && mouth > 0.6;
                    if (upper || lower) {
                        r.px(px, py, Palette.BONE[4]);
                    } else if (heat == Heat.QUENCHED) {
                        r.px(px, py, Palette.at(Palette.QUENCH, (float) (3 - mouth * 2)));
                    } else {
                        r.lit(px, py, Palette.at(Palette.EMBER, (float) (6.8 - mouth * 3.6)));
                    }
                } else {
                    float v = (float) (4 - (x + y * 1.6) * 0.09 + (TileNoise.at(x + 60, y + 60, 3) - 0.5) * 0.8 - (mouth < 1.2 ? 1.8 : 0));
                    r.px(px, py, d > 0.93 ? Palette.INK[0] : Palette.at(Palette.CHITIN, v));
                }
            }
        }
        int[][] eyes = {{-35, -3}, {-28, -6}, {-21, -4}};
        for (int[] e : eyes) {
            for (int j = 0; j < 3; j++) {
                for (int i = 0; i < 3; i++) {
                    r.lit(cx + e[0] + i, cy + e[1] + j, i == 1 && j == 1 ? 0xffd0e4 : Palette.HOSTILE);
                }
            }
        }
        // The tusk.
        for (int k = 0; k < 12; k++) {
            for (int i = 0; i < 3; i++) {
                r.px(cx - 37 - k / 2 + i + Math.max(0, k - 6), cy + 17 + k, Palette.at(Palette.BONE, 4 - i - k * 0.12f));
            }
        }
    }

    /** Colour and light drain from the feet up. */
    private static void petrify(Raster r, float share) {
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                boolean stone = y > H * (1 - share) + N.centred(x, y, 7, 7, 21) * 10;
                if (stone && r.filled(x, y)) {
                    int rgb = r.rgba[y * W + x] >>> 8;
                    float grey = ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 765f;
                    r.px(x, y, Palette.at(Palette.BASALT, 0.6f + grey * 5));
                }
            }
        }
    }
}
