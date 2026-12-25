package io.worxbend.lodeember.client.sprite;

import io.worxbend.lodeember.client.gfx.Palette;

/**
 * The buildings of the base, art-audio.md 5.3. Each level adds parts to the one before and never replaces it. Ids are
 * {@code bld.forge@3}; level 0 is an empty site.
 */
final class BaseArt {
    /** Room for roofs and smoke stacks beyond the building's own width, on each side. */
    private static final int PAD = 12;
    private static final int H = 104;
    private static final int FRAMES = 4;

    /** Draws a building of some level with its left wall at {@code PAD} and its floor at {@code H}. */
    private interface Plan {
        void draw(Raster r, int level, int frame);
    }

    private BaseArt() {}

    static void addTo(SpriteBook book) {
        building(book, "bld.hearth", 60, 7, BaseArt::hearth);
        building(book, "bld.vault", 44, 12, BaseArt::vault);
        building(book, "bld.forge", 48, 6, BaseArt::forge);
        building(book, "bld.workshop", 44, 6, BaseArt::workshop);
        building(book, "bld.medbay", 36, 14, BaseArt::medbay);
        building(book, "bld.gatehouse", 80, 8, BaseArt::gatehouse);
        building(book, "bld.drafting", 36, 16, BaseArt::drafting);
        for (int level = 0; level <= 5; level++) {
            int l = level;
            book.still("bld.ramparts@" + level, "", 60, 1, _ -> l == 0 ? site(14) : book.find("str.rampart_wall@" + l, null, false).frames().getFirst());
        }
    }

    private static void building(SpriteBook book, String id, int width, int ticks, Plan plan) {
        book.still(id + "@0", "", 60, 1, _ -> site(width));
        for (int level = 1; level <= 5; level++) {
            int l = level;
            book.still(id + "@" + level, "", ticks, FRAMES, f -> {
                Raster r = new Raster(width + 2 * PAD, H);
                plan.draw(r, l, f);
                r.outline();
                return bottom(r);
            });
        }
    }

    /** Cuts empty rows off the top, but not the sides: the middle has to stay the middle. */
    private static Raster bottom(Raster r) {
        int top = 0;
        while (top < r.h - 1 && empty(r, top)) {
            top++;
        }
        Raster out = new Raster(r.w, r.h - top);
        out.stamp(r, 0, -top);
        return out;
    }

    private static boolean empty(Raster r, int y) {
        for (int x = 0; x < r.w; x++) {
            if (r.filled(x, y)) {
                return false;
            }
        }
        return true;
    }

    /** Stakes, string and a sign. */
    private static Raster site(int width) {
        Raster r = new Raster(width + 2, 20);
        for (int x : new int[] {1, width / 3, width * 2 / 3, width - 2}) {
            r.rect(x, 11, 2, 9, Palette.TIMBER, 3.2f, false);
        }
        for (int x = 2; x < width - 1; x++) {
            int sag = Math.round((float) Math.sin((x % (width / 3f)) / (width / 3f) * Math.PI) * 2);
            r.px(x, 13 + sag, Palette.BONE[2]);
        }
        int s = width / 2;
        r.rect(s, 7, 2, 13, Palette.TIMBER, 3, false);
        r.rect(s - 5, 1, 12, 8, Palette.TIMBER, 3.6f, true);
        r.line(s - 2, 6, s + 2, 3, Palette.BONE[4], false);
        r.line(s + 2, 3, s + 3, 5, Palette.BONE[4], false);
        r.outline();
        return r;
    }

    private static void lantern(Raster r, int x, int y) {
        r.stamp(GridSprite.of("item.lantern", SpriteTables.GRIDS.get("item.lantern")), x, y);
    }

    private static void hearth(Raster r, int level, int frame) {
        int x = PAD;
        r.brick(x + 38, H - 64, 12, 36, Palette.SLATE);
        r.rect(x + 36, H - 66, 16, 4, Palette.BRASS, level >= 3 ? 3.8f : 2.4f, false);
        if (level >= 2) {
            r.brick(x + 9, H - 56, 9, 28, Palette.SLATE);
            r.rect(x + 7, H - 58, 13, 3, Palette.BRASS, 3, false);
        }
        r.brick(x, H - 30, 60, 30, Palette.SLATE);
        r.roof(x + 30, H - 46, 34, 16, Palette.EMBER);
        if (level >= 3) {
            r.rect(x - 3, H - 30, 66, 2, Palette.BRASS, 3.6f, false);
            r.rect(x + 24, H - 49, 13, 4, Palette.BRASS, 3.6f, false);
            r.lit(x + 30, H - 48, Palette.EMBER[6]);
        }
        r.furnace(x + 30, H, 9 + (level >= 4 ? 1 : 0), Palette.BRASS, frame);
        r.window(x + 6, H - 20, 7, 8, Palette.EMBER);
        r.window(x + 47, H - 20, 7, 8, Palette.EMBER);
        if (level >= 4) {
            for (int side = 0; side < 2; side++) {
                int bx = side == 0 ? x + 15 : x + 40;
                r.rect(bx, H - 28, 5, 16, Palette.HEALTH, 3.2f, false);
                r.px(bx + 2, H - 13, Palette.INK[0]);
                r.px(bx + 2, H - 22, Palette.BRASS[5]);
                r.px(bx + 1, H - 21, Palette.BRASS[4]);
                r.px(bx + 3, H - 21, Palette.BRASS[4]);
                r.px(bx + 2, H - 20, Palette.BRASS[5]);
            }
        }
        if (level >= 5) {
            r.shard(x + 30, H - 48, -1.57, 17, 3.4, Palette.EMBER, true);
            r.shard(x + 25, H - 47, -2.0, 11, 2.6, Palette.EMBER, true);
            r.shard(x + 35, H - 47, -1.14, 11, 2.6, Palette.EMBER, true);
        }
        r.rect(x - 3, H - 2, 66, 2, Palette.STEEL, 3, false);
    }

    private static void vault(Raster r, int level, int frame) {
        int x = PAD;
        if (level >= 3) {
            silo(r, x - 9, 30, level);
        }
        if (level >= 4) {
            silo(r, x + 43, 34, level);
        }
        // Squat dome.
        for (int y = 0; y < 34; y++) {
            float up = 1 - y / 33f;
            int half = y > 20 ? 22 : Math.round(22 * (float) Math.sqrt(1 - Math.pow((20 - y) / 21.0, 2)));
            for (int i = -half; i < half; i++) {
                float v = 3.3f - i / 22f * 1.3f + up * 1.2f - (i == half - 1 ? 1 : 0) + (TileNoise.at(i + 30, y, 8) - 0.5f) * 0.7f;
                r.px(x + 22 + i, H - 34 + y, Palette.at(Palette.STEEL, v));
            }
        }
        for (int band = 0; band < 3; band++) {
            int bx = x + 6 + band * 15;
            for (int y = 0; y < 34; y++) {
                for (int i = 0; i < 2; i++) {
                    if (r.filled(bx + i, H - 34 + y)) {
                        r.px(bx + i, H - 34 + y, Palette.at(Palette.BRASS, 4.4f - i - y * 0.05f));
                    }
                }
            }
        }
        r.rect(x, H - 12, 44, 2, Palette.BRASS, 3.4f, false);
        float cx = x + 22;
        float cy = H - 14;
        r.ring(cx, cy, 0, 9.5f, Palette.STEEL, 3.8f);
        r.ring(cx, cy, 8.5f, 11, Palette.BRASS, 3.4f);
        for (int k = 0; k < 3; k++) {
            double a = Math.PI / 3 * k + frame * Math.PI / 12;
            r.line(cx - Math.cos(a) * 5, cy - Math.sin(a) * 5, cx + Math.cos(a) * 5, cy + Math.sin(a) * 5, Palette.BRASS[5], false);
        }
        r.lit((int) cx - 1, (int) cy - 1, Palette.EMBER[6]);
        r.lit((int) cx, (int) cy, Palette.EMBER[5]);
        if (level >= 2) {
            for (int k = 0; k < 2; k++) {
                r.rect(x + 3 + k * 32, H - 24, 6, 3, Palette.BRASS, 3.6f, false);
                r.lit(x + 4 + k * 32, H - 23, Palette.EMBER[5]);
                r.lit(x + 6 + k * 32, H - 23, Palette.EMBER[5]);
                r.lit(x + 7 + k * 32, H - 23, Palette.EMBER[4]);
            }
        }
        if (level >= 5) {
            r.rect(x + 18, H - 38, 9, 4, Palette.BRASS, 4, false);
            r.shard(x + 22, H - 38, -1.57, 10, 3, Palette.EMBER, true);
        }
        r.rect(x - 2, H - 2, 48, 2, Palette.STEEL, 2.8f, false);
    }

    private static void silo(Raster r, int x, int height, int level) {
        r.rect(x, H - height, 11, height, Palette.STEEL, 3, true);
        r.rect(x - 1, H - height - 2, 13, 3, Palette.BRASS, 3.4f, false);
        // A gauge glass that shows gold.
        for (int y = 0; y < height - 10; y++) {
            boolean full = y > (5 - level) * 6;
            if (full) {
                r.lit(x + 5, H - height + 5 + y, Palette.BRASS[y % 3 == 0 ? 5 : 4]);
            } else {
                r.px(x + 5, H - height + 5 + y, Palette.INK[1]);
            }
        }
    }

    private static void shingles(Raster r, int x, int y, int width, int height, int[] ramp) {
        for (int j = 0; j < height; j++) {
            for (int i = -j; i < width + j; i++) {
                r.px(x + i, y + j, Palette.at(ramp, 3 + (j % 3 == 0 ? 1 : 0) - (i & 3) * 0.35f));
            }
        }
    }

    private static void forge(Raster r, int level, int frame) {
        int x = PAD;
        if (level >= 4) {
            r.rect(x + 11, H - 50, 3, 14, Palette.TIMBER, 2.6f, true);
            r.rect(x + 32, H - 50, 3, 14, Palette.TIMBER, 2.4f, true);
            shingles(r, x + 10, H - 56, 27, 6, Palette.STEEL);
        }
        // The dark back of the shed.
        for (int j = 0; j < 26; j++) {
            for (int i = 0; i < 40; i++) {
                r.px(x + 4 + i, H - 27 + j, Palette.at(Palette.TIMBER, i % 6 == 5 ? 0.3f : 1 - j * 0.02f));
            }
        }
        r.rect(x + 2, H - 26, 4, 26, Palette.TIMBER, 3.2f, true);
        r.rect(x + 41, H - 26, 4, 26, Palette.TIMBER, 3, true);
        r.rect(x - 2, H - 31, 52, 5, Palette.TIMBER, 3.4f, true);
        shingles(r, x + 1, H - 38, 45, 7, Palette.STEEL);
        r.rect(x + 17, H - 10, 14, 3, Palette.STEEL, 4, false);
        r.rect(x + 20, H - 7, 8, 3, Palette.STEEL, 2.4f, false);
        r.rect(x + 18, H - 4, 12, 3, Palette.STEEL, 3, false);
        for (int i = 0; i < 10; i++) {
            r.lit(x + 19 + i, H - 11, Palette.EMBER[i < 5 + frame % 2 ? 6 : 4]);
        }
        lantern(r, x + 33, H - 27);
        if (level >= 2) {
            int squeeze = frame < 2 ? frame : 4 - frame;
            r.rect(x + 7, H - 9 + squeeze, 9, 8 - squeeze, Palette.LEATHER, 3.4f, true);
            r.rect(x + 6, H - 10 + squeeze, 11, 2, Palette.TIMBER, 3.6f, false);
        } else {
            r.rect(x + 7, H - 8, 7, 8, Palette.LEATHER, 3, true);
        }
        if (level >= 3) {
            // The trip hammer falls on the last frame.
            int fall = frame == 3 ? 0 : -3 - frame;
            r.line(x + 24, H - 17 + fall, x + 40, H - 19, Palette.TIMBER[4], false);
            r.line(x + 24, H - 16 + fall, x + 40, H - 18, Palette.TIMBER[2], false);
            r.rect(x + 21, H - 18 + fall, 6, 6, Palette.STEEL, 3.8f, false);
        }
        if (level >= 5) {
            r.rect(x + 33, H - 9, 10, 9, Palette.BASALT, 3.4f, true);
            r.rect(x + 32, H - 10, 12, 2, Palette.BRASS, 3.6f, false);
            for (int i = 0; i < 8; i++) {
                r.lit(x + 34 + i, H - 11, Palette.EMBER[5 + (i + frame) % 2]);
                r.lit(x + 34 + i, H - 12, Palette.EMBER[(i + frame) % 4 == 0 ? 6 : 4]);
            }
            r.px(x + 33, H - 11, Palette.BRASS[5]);
        }
        r.rect(x - 2, H - 1, 52, 1, Palette.STEEL, 2.6f, false);
    }

    private static void gear(Raster r, double cx, double cy, double radius, int teeth, double turn, int[] ramp, float level) {
        for (int y = (int) (cy - radius - 2); y <= cy + radius + 2; y++) {
            for (int x = (int) (cx - radius - 2); x <= cx + radius + 2; x++) {
                double d = Math.hypot(x + 0.5 - cx, y + 0.5 - cy);
                double a = Math.atan2(y + 0.5 - cy, x + 0.5 - cx) + turn;
                double rim = radius + (Math.cos(a * teeth) > 0 ? 1.6 : 0);
                boolean spoke = Math.abs(Math.sin(a * 2)) * d < 1.2;
                if (d < rim && (d > radius - 3 || d < 2.4 || spoke)) {
                    r.px(x, y, Palette.at(ramp, (float) (level - (x - cx + y - cy) / radius * 0.8)));
                }
            }
        }
    }

    private static void workshop(Raster r, int level, int frame) {
        int x = PAD;
        double turn = frame / 4.0 * 2 * Math.PI / 8;
        r.brick(x, H - 28, 44, 28, Palette.OCHRE);
        // Gable with the big gear.
        for (int j = 0; j < 20; j++) {
            int half = 24 * (j + 2) / 21;
            for (int i = -half; i <= half; i++) {
                boolean edge = Math.abs(i) > half - 3;
                r.px(x + 22 + i, H - 48 + j, edge ? Palette.at(Palette.STEEL, 3.8f - i / 24f - (j % 3) * 0.4f)
                        : Palette.at(Palette.TIMBER, (i + 40) % 5 == 4 ? 0.8f : 2.2f));
            }
        }
        r.rect(x - 2, H - 29, 48, 2, Palette.STEEL, 3.2f, false);
        gear(r, x + 22, H - 34, 8, 8, turn, level >= 5 ? Palette.BRASS : Palette.STEEL, level >= 5 ? 4 : 3.6f);
        r.rect(x + 16, H - 17, 13, 17, Palette.TIMBER, 2.6f, true);
        r.line(x + 22, H - 16, x + 22, H - 2, Palette.TIMBER[1], false);
        r.window(x + 4, H - 20, 7, 7, Palette.EMBER);
        r.window(x + 33, H - 20, 7, 7, Palette.EMBER);
        if (level >= 2) {
            r.rect(x + 40, H - 58, 3, 32, Palette.TIMBER, 3, true);
            r.line(x + 41, H - 57, x + 54, H - 50, Palette.TIMBER[4], false);
            r.line(x + 41, H - 56, x + 54, H - 49, Palette.TIMBER[2], false);
            r.line(x + 54, H - 49, x + 54, H - 40 + frame % 2, Palette.STEEL[4], false);
            r.rect(x + 52, H - 40 + frame % 2, 5, 3, Palette.STEEL, 3.6f, false);
        }
        if (level >= 3) {
            r.rect(x - 8, H - 14, 8, 14, Palette.TIMBER, 2.8f, true);
            for (int k = 0; k < 3; k++) {
                r.line(x - 7 + k * 2, H - 18, x - 7 + k * 2, H - 6, Palette.STEEL[5 - k], false);
                r.px(x - 7 + k * 2, H - 19, Palette.STEEL[6]);
            }
        }
        if (level >= 4) {
            r.rect(x + 1, H - 58, 4, 26, Palette.BRASS, 3, false);
            r.rect(x + 1, H - 58, 12, 4, Palette.BRASS, 3, false);
            r.rect(x + 10, H - 58, 3, 14, Palette.BRASS, 2.8f, false);
            r.lit(x + 11, H - 60, Palette.EMBER[5]);
        }
        if (level >= 5) {
            gear(r, x + 34, H - 31, 4, 6, -turn * 1.33, Palette.BRASS, 3.6f);
            gear(r, x + 10, H - 31, 4, 6, -turn * 1.33, Palette.BRASS, 3.6f);
        }
        r.rect(x - 2, H - 2, 48, 2, Palette.STEEL, 3, false);
    }

    private static void medbay(Raster r, int level, int frame) {
        int x = PAD;
        if (level >= 2) {
            r.planks(x, H - 18, 36, 18, Palette.TIMBER, 3);
        }
        // Tent cloth, hanging in folds.
        int hem = level >= 2 ? 18 : 2;
        int rise = level >= 5 ? 36 : 28;
        for (int j = 0; j < rise; j++) {
            int half = Math.round(3 + 17 * (float) Math.pow((j + 1f) / rise, 0.8));
            for (int i = -half; i <= half; i++) {
                float fold = (float) Math.sin((i + 30) * 0.9 + j * 0.05) * 0.7f;
                float v = 3.1f - i / 20f * 1.1f + fold + (j < 2 ? 0.8f : 0) - (j > rise - 3 ? 0.8f : 0);
                r.px(x + 18 + i, H - hem - rise + j, Palette.at(Palette.BONE, v));
            }
        }
        if (level < 2) {
            for (int j = 0; j < 14; j++) {
                for (int i = -4 + j / 5; i <= 4 - j / 5; i++) {
                    r.px(x + 18 + i, H - 1 - j, Palette.INK[1]);
                }
            }
        } else {
            r.rect(x + 13, H - 14, 10, 14, Palette.LEATHER, 2.6f, true);
            r.window(x + 27, H - 13, 5, 6, Palette.FUNGUS);
        }
        int cy = H - hem - rise / 2 - 1;
        for (int i = -3; i <= 3; i++) {
            for (int j = -1; j <= 1; j++) {
                r.lit(x + 18 + i, cy + j, Palette.FUNGUS[frame == 0 ? 3 : 4]);
                r.lit(x + 18 + j, cy + i, Palette.FUNGUS[frame == 0 ? 3 : 4]);
            }
        }
        r.line(x + 18, H - hem - rise - 5, x + 18, H - hem - rise, Palette.TIMBER[3], false);
        r.lit(x + 18, H - hem - rise - 6, Palette.FUNGUS[frame == 0 ? 4 : 6]);
        r.lit(x + 17, H - hem - rise - 6, Palette.FUNGUS[frame == 0 ? 3 : 5]);
        if (level >= 3) {
            r.rect(x - 9, H - 5, 11, 5, Palette.TIMBER, 3.2f, true);
            r.stamp(GridSprite.of("cap", SpriteTables.GRIDS.get("prop.glowcap.small")), x - 10, H - 12);
            r.stamp(GridSprite.of("cap", SpriteTables.GRIDS.get("prop.glowcap.small")), x - 5, H - 10);
        }
        if (level >= 4) {
            r.rect(x + 35, H - 24, 8, 24, Palette.BRASS, 3.2f, false);
            r.ball(x + 39, H - 24, 4, 4, Palette.BRASS, 3.6f);
            for (int j = 0; j < 12; j++) {
                r.lit(x + 39, H - 18 + j, Palette.FUNGUS[(j + frame) % 4 == 0 ? 6 : 4]);
            }
        }
        r.rect(x - 1, H - 1, 38, 1, Palette.STEEL, 3, false);
    }

    /** Stands behind the base gate, which has a picture of its own. */
    private static void gatehouse(Raster r, int level, int frame) {
        int x = PAD;
        for (int side = 0; side < 2; side++) {
            int px = side == 0 ? x : x + 72;
            r.brick(px, H - 66, 8, 66, Palette.SLATE);
            r.rect(px - 2, H - 69, 12, 4, Palette.BRASS, 3, false);
            r.rect(px - 2, H - 4, 12, 4, Palette.SLATE, 3.2f, false);
            r.lit(px + 3, H - 40, Palette.FUNGUS[5]);
            r.lit(px + 4, H - 40, Palette.FUNGUS[4]);
            r.lit(px + 3, H - 41, Palette.FUNGUS[6]);
        }
        r.rect(x + 4, H - 74, 72, 6, Palette.TIMBER, 3.2f, true);
        r.rect(x + 34, H - 78, 12, 6, Palette.BRASS, 3.2f, false);
        r.lit(x + 39, H - 76, Palette.FUNGUS[5]);
        r.lit(x + 40, H - 76, Palette.FUNGUS[5]);
        if (level >= 2) {
            for (int side = 0; side < 2; side++) {
                int px = side == 0 ? x : x + 72;
                for (int k = 0; k < 4; k++) {
                    boolean hot = k == frame;
                    for (int i = -1; i < 9; i++) {
                        if (hot) {
                            r.lit(px + i, H - 60 + k * 4, Palette.EMBER[5]);
                        } else {
                            r.px(px + i, H - 60 + k * 4, Palette.EMBER[2]);
                        }
                    }
                }
            }
        }
        if (level >= 3) {
            for (int side = 0; side < 2; side++) {
                int px = side == 0 ? x + 3 : x + 76;
                r.line(px, H - 92, px, H - 70, Palette.STEEL[4], false);
                r.line(px - 3, H - 88, px + 3, H - 88, Palette.STEEL[3], false);
                r.lit(px, H - 93, Palette.FUNGUS[frame % 2 == 0 ? 6 : 4]);
            }
            for (int i = 0; i <= 73; i++) {
                int sag = (int) Math.round(Math.sin(i / 73.0 * Math.PI) * 7);
                r.px(x + 3 + i, H - 88 + sag, Palette.INK[3]);
            }
        }
        if (level >= 4) {
            r.ring(x + 40, H - 36, 31, 34, Palette.BRASS, 3.2f);
        }
        if (level >= 5) {
            for (int k = 0; k < 12; k++) {
                double a = k * Math.PI / 6 + frame * Math.PI / 24;
                r.lit((int) Math.round(x + 40 + Math.cos(a) * 32), (int) Math.round(H - 36 + Math.sin(a) * 32), Palette.EMBER[6]);
            }
        }
    }

    private static void drafting(Raster r, int level, int frame) {
        int x = PAD;
        int top = level >= 4 ? 44 : 34;
        r.planks(x, H - top, 36, top, Palette.TIMBER, 3);
        for (int j = 0; j < 11; j++) {
            int half = 21 * (j + 2) / 12;
            for (int i = -half; i <= half; i++) {
                r.px(x + 18 + i, H - top - 11 + j, Palette.at(Palette.CLOTH, 3.2f - i / 24f + (j % 4 == 0 ? 1 : 0)));
            }
        }
        // A big lit window with a drawing board in it.
        int wy = H - top + 4;
        r.window(x + 4, wy, 28, 15, Palette.EMBER);
        for (int i = 0; i < 28; i += 7) {
            r.line(x + 4 + i, wy, x + 4 + i, wy + 14, Palette.INK[1], false);
        }
        r.line(x + 12, wy + 12, x + 23, wy + 4, Palette.LEATHER[1], false);
        r.line(x + 12, wy + 13, x + 23, wy + 5, Palette.LEATHER[2], false);
        r.line(x + 18, wy + 9, x + 15, wy + 14, Palette.LEATHER[1], false);
        r.line(x + 18, wy + 9, x + 21, wy + 14, Palette.LEATHER[1], false);
        r.rect(x + 13, H - 14, 10, 14, Palette.LEATHER, 2.6f, true);
        if (frame % 4 != 3) {
            r.lit(x + 26, wy + 3, Palette.EMBER[7]);
        }
        if (level >= 2) {
            // A model crane on a bracket.
            r.rect(x - 7, H - 20, 8, 2, Palette.TIMBER, 3.4f, false);
            r.line(x - 5, H - 21, x - 5, H - 33, Palette.BRASS[4], false);
            r.line(x - 8, H - 32, x + 1, H - 34, Palette.BRASS[5], false);
            r.line(x - 8, H - 32, x - 8, H - 26 + frame % 2, Palette.STEEL[4], false);
        }
        if (level >= 3) {
            r.rect(x + 28, H - 12, 12, 12, Palette.TIMBER, 3.2f, true);
            r.rect(x + 29, H - 16, 4, 5, Palette.BONE, 3.6f, false);
            r.rect(x + 34, H - 15, 4, 4, Palette.BONE, 3, false);
        }
        if (level >= 4) {
            r.window(x + 5, H - 21, 5, 6, Palette.EMBER);
            r.window(x + 26, H - 21, 5, 6, Palette.EMBER);
        }
        if (level >= 5) {
            // The telescope.
            r.line(x + 24, H - top - 9, x + 24, H - top - 16, Palette.STEEL[3], false);
            for (int k = 0; k < 3; k++) {
                r.line(x + 18, H - top - 13 + k, x + 34, H - top - 25 + k, Palette.BRASS[5 - k], false);
            }
            r.lit(x + 34, H - top - 25, Palette.ICE[6]);
            r.lit(x + 35, H - top - 24, Palette.ICE[5]);
        }
        r.rect(x - 1, H - 2, 38, 2, Palette.STEEL, 3, false);
    }
}
