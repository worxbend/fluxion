package io.worxbend.lodeember.client.sprite;

import io.worxbend.lodeember.client.gfx.Palette;

/** Gates, structures and the objects of contracts, drawn by code. */
final class MachineArt {
    /** Gate picture: the ring's centre is at {@link #GATE_X}, {@link #GATE_Y}, the ground at its lower edge. */
    static final int GATE_W = 74;
    static final int GATE_H = 66;
    static final int GATE_X = 37;
    static final int GATE_Y = 30;
    private static final TileNoise N = new TileNoise(256, 256);

    private MachineArt() {}

    static void addTo(SpriteBook book) {
        // Looks 0 to 4: how many brass keys burn. 5: powered, runes and rim lit.
        for (int lit = 0; lit <= 5; lit++) {
            int keys = lit;
            book.still("prop.gate@" + lit, "", 60, 1, _ -> gate(keys));
        }
        book.still("prop.gate.swirl", "", 4, 10, f -> swirl(37, GATE_W, GATE_H, GATE_X, GATE_Y, 19.5, f / 10.0));
        book.still("str.relay_gate", "", 4, 10, MachineArt::relay);
        book.still("str.platform", "", 60, 1, _ -> platform());
        for (int damage = 0; damage < 3; damage++) {
            int worn = damage;
            book.still("str.bulwark@" + damage, "", 60, 1, _ -> bulwark(8, 24, worn));
            book.still("str.bulwark@" + (damage + 3), "", 60, 1, _ -> bulwark(24, 8, worn));
        }
        book.still("str.smelter", "", 5, 4, f -> smelter(f, true));
        book.still("str.smelter", "idle", 5, 1, f -> smelter(f, false));
        book.still("str.smelter", "broken", 5, 1, f -> smelter(f, false));
        book.still("str.bore_rig", "", 3, 1, f -> boreRig(f, false));
        book.still("str.bore_rig", "work", 3, 3, f -> boreRig(f, true));
        for (int level = 1; level <= 5; level++) {
            int l = level;
            book.still("str.rampart_wall@" + level, "", 60, 1, _ -> rampart(l));
        }
        book.still("prop.vault_pad", "", 12, 4, MachineArt::pad);
        book.still("prop.board", "", 60, 1, _ -> board());
        for (String state : new String[] {"", "idle", "work", "open", "broken"}) {
            boolean fired = state.equals("work") || state.equals("open");
            book.still("prop.boiler", state, 5, fired ? 4 : 1, f -> boiler(f, state));
        }
        book.still("poi.shrine", "", 8, 8, f -> shrine(f, true));
        book.still("poi.shrine", "open", 8, 1, f -> shrine(f, false));
        book.still("prop.ascender", "", 60, 1, _ -> tower());
        book.still("prop.ascender.lift", "", 60, 1, _ -> lift());
        book.still("prop.bell", "", 60, 1, _ -> bell(0));
        book.still("prop.bell", "work", 6, 4, f -> bell(f == 1 ? 1 : f == 3 ? -1 : 0));
    }

    // ---- gates

    private static Raster gate(int keys) {
        boolean powered = keys == 5;
        Raster r = new Raster(GATE_W, GATE_H);
        for (int y = -30; y <= 30; y++) {
            for (int x = -30; x <= 30; x++) {
                double d = Math.hypot(x, y);
                int px = GATE_X + x;
                int py = GATE_Y + y;
                if (d < 19.5) {
                    // The empty eye of the ring: old dark glass.
                    r.px(px, py, Palette.at(Palette.INK, (float) (0.9 + (x + y) * -0.03 + (TileNoise.at(px, py, 4) - 0.5) * 0.9)));
                    continue;
                }
                if (d >= 29.6) {
                    continue;
                }
                if (d >= 28.5) {
                    r.px(px, py, Palette.INK[0]);
                    continue;
                }
                double seg = Math.atan2(y, x) / Math.PI * 6;
                seg -= Math.floor(seg);
                boolean joint = seg < 0.06 || seg > 0.94;
                float v = (float) (3.6 - (x + y) / 26.0 * 1.5 + (d > 27 ? 1 : 0) - (d < 21 ? 1.2 : 0) + (TileNoise.at(px, py, 9) - 0.5) * 0.9);
                r.px(px, py, Palette.at(Palette.SLATE, joint ? 1 : v));
                if (d < 21 && d >= 20 && powered) {
                    r.lit(px, py, Palette.FUNGUS[5]);
                }
                boolean rune = !joint && Math.abs(d - 24.7) < 2.4 && Math.abs(seg - 0.5) < 0.13
                        && (Math.abs(d - 24.7) < 0.9 || Math.abs(seg - 0.5) < 0.04);
                if (rune && powered) {
                    r.lit(px, py, Palette.EMBER[5]);
                } else if (rune) {
                    r.px(px, py, Palette.SLATE[1]);
                }
            }
        }
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 2 * k - Math.PI * 3 / 4;
            boolean on = powered || k < keys;
            key(r, GATE_X + (int) Math.round(Math.cos(a) * 27), GATE_Y + (int) Math.round(Math.sin(a) * 27), 5, on);
        }
        r.rect(GATE_X - 32, GATE_H - 11, 64, 4, Palette.BRASS, powered ? 2.8f : 2, false);
        for (int i = 0; i < 8; i++) {
            r.px(GATE_X - 30 + i * 8, GATE_H - 9, Palette.BRASS[1]);
        }
        r.rect(GATE_X - 36, GATE_H - 7, 72, 7, Palette.SLATE, 3, true);
        return r;
    }

    private static void key(Raster r, int cx, int cy, int size, boolean lit) {
        for (int y = -size + 1; y < size; y++) {
            for (int x = -size + 1; x < size; x++) {
                int d = Math.abs(x) + Math.abs(y);
                if (d > size) {
                    continue;
                }
                if (d == size) {
                    r.px(cx + x, cy + y, Palette.INK[0]);
                } else if (lit && d < 2) {
                    r.lit(cx + x, cy + y, Palette.EMBER[6 - d]);
                } else {
                    r.px(cx + x, cy + y, Palette.at(Palette.BRASS, (lit ? 3.6f : 2.2f) - (x + y) * 0.4f));
                }
            }
        }
    }

    /** One frame of the whirl; {@code turn} 0 to 1 is a third of a full turn, after which it looks the same again. */
    private static Raster swirl(int seed, int w, int h, int cx, int cy, double radius, double turn) {
        Raster r = new Raster(w, h);
        for (int y = (int) -radius; y <= radius; y++) {
            for (int x = (int) -radius; x <= radius; x++) {
                double d = Math.hypot(x, y) / radius;
                if (d >= 1) {
                    continue;
                }
                double a = Math.atan2(y, x) - turn * 2 * Math.PI / 3;
                double arms = Math.sin(a * 3 + d * 10.7) + Math.sin(a * 6 + d * 6) * 0.3 + (TileNoise.at(x + 40, y + 40, seed) - 0.5) * 0.5;
                float v = (float) (3.3 + arms * 1.5 - Math.pow(1 - d, 1.3) * 3.4 + (d > 0.87 ? 1.2 : 0));
                r.lit(cx + x, cy + y, Palette.at(Palette.FUNGUS, Math.max(1.2f, v)));
            }
        }
        return r;
    }

    private static Raster relay(int frame) {
        Raster r = new Raster(24, 24);
        r.ring(12, 11, 7.5f, 11, Palette.STEEL, 3.2f);
        for (int k = 0; k < 4; k++) {
            double a = Math.PI / 2 * k + Math.PI / 4;
            key(r, 11 + (int) Math.round(Math.cos(a) * 9), 10 + (int) Math.round(Math.sin(a) * 9), 2, true);
        }
        r.stamp(swirl(5, 24, 24, 11, 10, 7.6, frame / 10.0), 0, 0);
        r.rect(1, 21, 22, 3, Palette.BRASS, 3, false);
        return r;
    }

    // ---- structures

    private static Raster platform() {
        Raster r = new Raster(24, 4);
        for (int x = 0; x < 24; x++) {
            r.px(x, 0, x % 8 == 3 ? Palette.BRASS[5] : Palette.STEEL[x % 8 == 7 ? 3 : 5]);
            r.px(x, 1, Palette.STEEL[x % 8 == 7 ? 1 : 3]);
        }
        for (int x : new int[] {3, 20}) {
            r.px(x, 2, Palette.STEEL[2]);
            r.px(x, 3, Palette.STEEL[1]);
        }
        return r;
    }

    private static Raster bulwark(int w, int h, int worn) {
        Raster r = new Raster(w, h);
        r.rect(0, 0, w, h, Palette.STEEL, 3.1f, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int along = w > h ? x : y;
                int across = w > h ? y : x;
                if (along % 8 == 7) {
                    r.px(x, y, Palette.STEEL[1]);
                } else if (along % 8 == 2 && (across == 1 || across == Math.min(w, h) - 2)) {
                    r.px(x, y, Palette.BRASS[5]);
                } else if (along % 8 == 0 && across > 0 && across < Math.min(w, h) - 1) {
                    r.px(x, y, Palette.STEEL[5]);
                }
                if (worn > 0 && Math.abs(N.centred(x, y, 6, 6, 40)) < 0.022f * worn) {
                    r.px(x, y, Palette.INK[1]);
                } else if (worn > 0 && TileNoise.at(x, y, 6) > 1 - 0.09f * worn) {
                    r.px(x, y, 0xb0522c);
                }
            }
        }
        return r;
    }

    private static Raster smelter(int frame, boolean burning) {
        Raster r = new Raster(18, 18);
        r.rect(11, 0, 4, 8, Palette.STEEL, 2.4f, false);
        r.rect(10, 0, 6, 2, Palette.BRASS, 3, false);
        r.brick(1, 6, 16, 10, Palette.BASALT);
        r.rect(0, 5, 18, 2, Palette.STEEL, 3.4f, false);
        r.rect(0, 16, 18, 2, Palette.STEEL, 2.6f, false);
        for (int y = 9; y < 15; y++) {
            for (int x = 3; x < 12; x++) {
                if (burning) {
                    float v = 6.2f - (15 - y) * 0.5f + (N.fractal(x, y + frame * 11, 3, 4, 3) - 0.5f) * 5;
                    r.lit(x, y, Palette.at(Palette.EMBER, Math.max(2, v)));
                } else {
                    r.px(x, y, Palette.INK[y > 12 ? 2 : 0]);
                }
            }
        }
        for (int x = 4; x < 12; x += 3) {
            for (int y = 9; y < 15; y++) {
                r.px(x, y, Palette.INK[1]);
            }
        }
        return r;
    }

    private static Raster boreRig(int frame, boolean working) {
        Raster r = new Raster(18, 20);
        r.line(2, 14, 5, 2, Palette.STEEL[4], false);
        r.line(15, 14, 12, 2, Palette.STEEL[2], false);
        r.line(3, 10, 14, 10, Palette.STEEL[3], false);
        r.rect(4, 0, 10, 4, Palette.BRASS, 3.2f, false);
        r.rect(6, 4, 6, 7, Palette.STEEL, 3, false);
        if (working) {
            r.lit(7, 6, Palette.EMBER[5]);
            r.lit(8, 6, Palette.EMBER[4]);
        } else {
            r.px(7, 6, Palette.EMBER[2]);
        }
        for (int y = 11; y < 20; y++) {
            int half = Math.max(0, 3 - (y - 11) / 3);
            for (int x = -half; x <= half; x++) {
                r.px(8 + x, y, Palette.STEEL[Math.floorMod(x + y + (working ? frame : 0), 3) == 0 ? 6 : Math.clamp(4 - x, 2, 5)]);
            }
        }
        r.rect(0, 14, 5, 3, Palette.STEEL, 2.6f, false);
        r.rect(13, 14, 5, 3, Palette.STEEL, 2.2f, false);
        return r;
    }

    private static Raster rampart(int level) {
        Raster r = new Raster(18, 46);
        if (level < 2) {
            for (int k = 0; k < 4; k++) {
                r.rect(2 + k * 4, 6 + k % 2 * 2, 3, 40, Palette.TIMBER, 3.2f, true);
                r.px(3 + k * 4, 5 + k % 2 * 2, Palette.TIMBER[5]);
            }
            r.rect(1, 16, 16, 3, Palette.LEATHER, 3, false);
            r.rect(1, 32, 16, 3, Palette.LEATHER, 3, false);
        } else {
            r.brick(2, 8, 14, 38, level < 3 ? Palette.SLATE : Palette.STEEL);
            r.rect(0, 6, 18, 4, Palette.SLATE, 3.6f, false);
            for (int k = 0; k < 3; k++) {
                r.rect(k * 7, 1, 4, 6, Palette.SLATE, 3.6f, false);
            }
            if (level >= 3) {
                r.rect(1, 18, 16, 3, Palette.STEEL, 4, false);
                r.rect(1, 34, 16, 3, Palette.STEEL, 4, false);
            }
            if (level >= 4) {
                r.rect(7, 10, 4, 36, Palette.BRASS, 3, false);
            }
            if (level >= 5) {
                r.lit(8, 4, Palette.EMBER[5]);
                r.lit(9, 4, Palette.EMBER[4]);
                r.lit(8, 3, Palette.EMBER[6]);
            }
        }
        r.outline();
        return r;
    }

    // ---- objects

    private static Raster pad(int frame) {
        Raster r = new Raster(28, 5);
        r.rect(0, 1, 28, 4, Palette.STEEL, 2.8f, false);
        r.rect(2, 0, 24, 2, Palette.BRASS, 3.4f, false);
        for (int k = 0; k < 4; k++) {
            for (int i = 0; i < 3; i++) {
                r.lit(4 + k * 6 + i, 2, Palette.EMBER[k == frame ? 5 : 3]);
            }
        }
        return r;
    }

    private static Raster board() {
        Raster r = new Raster(20, 24);
        r.rect(2, 4, 2, 20, Palette.TIMBER, 3, false);
        r.rect(16, 4, 2, 20, Palette.TIMBER, 3, false);
        r.rect(1, 4, 18, 13, Palette.TIMBER, 2.6f, true);
        r.rect(0, 2, 20, 3, Palette.LEATHER, 3.4f, false);
        r.rect(3, 6, 6, 8, Palette.BONE, 3.4f, false);
        r.rect(11, 7, 6, 8, Palette.BONE, 3, false);
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 2; k++) {
                r.px(4 + i, 9 + k * 2, Palette.LEATHER[2]);
                r.px(12 + i, 10 + k * 2, Palette.LEATHER[2]);
            }
        }
        r.lit(5, 6, Palette.EMBER[4]);
        r.lit(13, 7, Palette.EMBER[4]);
        r.outline();
        return r;
    }

    /** The shift bell on its post. @param swing px to the side at its lip */
    private static Raster bell(int swing) {
        Raster r = new Raster(14, 18);
        r.rect(1, 1, 2, 17, Palette.TIMBER, 3, false);
        r.rect(1, 1, 11, 2, Palette.TIMBER, 3.6f, false);
        r.rect(3, 3, 2, 1, Palette.TIMBER, 2.4f, false);
        for (int y = 0; y < 8; y++) {
            int half = y < 2 ? 1 : y < 6 ? 2 : 3;
            int cx = 9 + Math.round(swing * y / 7f);
            for (int x = -half; x <= half; x++) {
                r.px(cx + x, 3 + y, Palette.at(Palette.BRASS, 5.2f - (x + half) * 0.55f - (y == 6 ? 0.9f : 0)));
            }
        }
        r.px(9 + 2 * swing, 11, Palette.STEEL[5]);
        r.rect(0, 16, 5, 2, Palette.STEEL, 2.6f, false);
        r.outline();
        return r;
    }

    private static Raster boiler(int frame, String state) {
        boolean working = state.equals("work") || state.equals("open");
        Raster r = new Raster(40, 42);
        r.rect(27, 0, 6, 14, Palette.STEEL, 2.6f, false);
        r.rect(25, 0, 10, 3, Palette.BRASS, 2.8f, false);
        r.rect(3, 38, 34, 4, Palette.STEEL, 2.4f, false);
        // A lying tank with brass bands.
        for (int y = 0; y < 26; y++) {
            float curve = (float) Math.sqrt(Math.max(0, 1 - Math.pow((y - 12.5) / 13.5, 2)));
            int half = Math.round(13 + 4 * curve);
            for (int x = -half; x <= half; x++) {
                float v = 4.6f - y * 0.14f - (Math.abs(x) > half - 2 ? 1.4f : 0) + (TileNoise.at(x + 30, y, 8) - 0.5f) * 0.8f;
                boolean rust = N.fractal(x + 40, y, 9, 7, 12) > (working ? 0.66f : 0.56f);
                r.px(20 + x, 11 + y, rust ? Palette.at(Palette.LOAM, v) : Palette.at(Palette.STEEL, v));
            }
        }
        r.rect(9, 11, 3, 27, Palette.BRASS, 2.9f, false);
        r.rect(28, 12, 3, 26, Palette.BRASS, 2.5f, false);
        for (int y = 28; y < 36; y++) {
            for (int x = 14; x < 26; x++) {
                if (working) {
                    float v = 6.2f - (36 - y) * 0.42f + (N.fractal(x, y + frame * 13, 3, 4, 3) - 0.5f) * 5;
                    r.lit(x, y, Palette.at(Palette.EMBER, Math.max(2, v)));
                } else {
                    r.px(x, y, Palette.INK[(x + y) % 5 == 0 ? 2 : 0]);
                }
            }
        }
        for (int x = 14; x < 27; x += 4) {
            r.line(x, 28, x, 35, Palette.INK[1], false);
        }
        r.ring(20, 19, 0, 5, Palette.BONE, 3.4f);
        r.ring(20, 19, 4, 5.6f, Palette.BRASS, 3.6f);
        double needle = working ? 0.5 + frame % 2 * 0.15 : state.equals("broken") ? 2.6 : -2.6;
        r.line(19, 18, 19 + Math.sin(needle) * 3, 18 - Math.cos(needle) * 3, Palette.FLESH[3], false);
        if (state.equals("broken")) {
            r.line(24, 12, 27, 18, Palette.INK[0], false);
            r.line(27, 18, 24, 24, Palette.INK[0], false);
            r.line(24, 24, 28, 28, Palette.INK[0], false);
        }
        r.outline();
        return r;
    }

    private static Raster shrine(int frame, boolean charged) {
        Raster r = new Raster(34, 44);
        r.rect(3, 38, 28, 6, Palette.SLATE, 3, true);
        r.rect(6, 33, 22, 6, Palette.SLATE, 3.4f, true);
        r.rect(5, 12, 5, 22, Palette.SLATE, 3.2f, true);
        r.rect(24, 12, 5, 22, Palette.SLATE, 2.6f, true);
        r.rect(3, 9, 9, 4, Palette.SLATE, 3.8f, false);
        r.rect(22, 9, 9, 4, Palette.SLATE, 3.2f, false);
        for (int k = 0; k < 3; k++) {
            if (charged) {
                r.lit(7, 17 + k * 5, Palette.EMBER[4]);
                r.lit(26, 17 + k * 5, Palette.EMBER[4]);
            } else {
                r.px(7, 17 + k * 5, Palette.SLATE[1]);
                r.px(26, 17 + k * 5, Palette.SLATE[1]);
            }
        }
        r.outline();
        if (charged) {
            int hover = (int) Math.round(Math.sin(frame / 8.0 * 2 * Math.PI) * 1.5);
            for (int y = -7; y <= 7; y++) {
                for (int x = -5; x <= 5; x++) {
                    float d = Math.abs(x) / 5f + Math.abs(y) / 7f;
                    if (d <= 1) {
                        r.lit(17 + x, 20 + y + hover, Palette.at(Palette.EMBER, 7 - d * 3 - (x > 0 ? 0.8f : 0)));
                    }
                }
            }
        }
        return r;
    }

    private static Raster tower() {
        Raster r = new Raster(60, 118);
        // Two rails with crossed braces, a wheel on top and a landing at the foot.
        for (int y = 14; y < 114; y++) {
            for (int side = 0; side < 2; side++) {
                int x = side == 0 ? 10 : 46;
                for (int i = 0; i < 4; i++) {
                    r.px(x + i, y, Palette.at(Palette.STEEL, 4.4f - i * 0.9f - side * 0.5f - (y % 12 == 0 ? 1.4f : 0)));
                }
            }
        }
        for (int k = 0; k < 4; k++) {
            int y = 18 + k * 24;
            r.line(14, y, 45, y + 23, Palette.STEEL[2], false);
            r.line(45, y, 14, y + 23, Palette.STEEL[1], false);
            r.rect(12, y - 2, 36, 3, Palette.TIMBER, 3, true);
        }
        r.rect(6, 10, 48, 5, Palette.TIMBER, 3.4f, true);
        r.ring(30, 9, 5, 9, Palette.BRASS, 3.4f);
        r.rect(28, 7, 4, 4, Palette.STEEL, 3.4f, false);
        r.rect(2, 113, 56, 5, Palette.STEEL, 3, false);
        for (int k = 0; k < 7; k++) {
            r.lit(5 + k * 8, 115, Palette.EMBER[4]);
        }
        r.stamp(GridSprite.of("item.lantern", SpriteTables.GRIDS.get("item.lantern")), 1, 15);
        r.stamp(GridSprite.of("item.lantern", SpriteTables.GRIDS.get("item.lantern")), 51, 15);
        r.outline();
        return r;
    }

    private static Raster lift() {
        Raster r = new Raster(32, 30);
        r.line(8, 0, 4, 9, Palette.STEEL[4], false);
        r.line(23, 0, 27, 9, Palette.STEEL[3], false);
        r.rect(2, 9, 28, 3, Palette.BRASS, 3.6f, false);
        r.rect(3, 12, 2, 10, Palette.STEEL, 3.4f, false);
        r.rect(27, 12, 2, 10, Palette.STEEL, 2.8f, false);
        r.rect(1, 21, 30, 7, Palette.TIMBER, 3.2f, true);
        r.rect(0, 20, 32, 2, Palette.STEEL, 3.8f, false);
        r.rect(3, 27, 26, 3, Palette.STEEL, 2.6f, false);
        r.lit(15, 13, Palette.EMBER[6]);
        r.lit(16, 13, Palette.EMBER[5]);
        r.lit(15, 14, Palette.EMBER[5]);
        r.lit(16, 14, Palette.EMBER[4]);
        r.outline();
        return r;
    }
}
