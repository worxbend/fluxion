package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.sprite.TileNoise;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/**
 * The textures of art-audio.md 3, baked once into tiles of 256 x 256. A tile entry is {@code layer << 8 | level x 16};
 * the colour comes from a table indexed by material, layer and level, so edges and depth can be added per frame.
 */
final class MaterialTiles {
    static final int SIZE = 256;
    /** Layers of a tile. */
    static final int HOST = 0;
    static final int ORE = 1;
    /** One fixed colour, not touched by edges: rust, glints, pebbles, rivets. */
    static final int ACCENT = 2;
    /** Dark socket around an ore shape. */
    static final int SOCKET = 3;

    private static final TileNoise N = new TileNoise(SIZE, SIZE);
    private static final MaterialTiles BAKED = new MaterialTiles();

    /** By material, then {@code (y & 255) << 8 | x & 255}. */
    final short[][] tile = new short[Mat.MAX][];
    /** 0xRRGGBBAA with alpha = glow, by {@code material << 6 | layer << 4 | level}. */
    final int[] color = new int[Mat.MAX << 6];
    /** Glow of a plain pixel of the material, 0 to 1. */
    final float[] glow = new float[Mat.MAX];
    /** Mean colour of the glowing part, for the light grid. */
    final int[] shine = new int[Mat.MAX];

    static MaterialTiles get() {
        return BAKED;
    }

    private MaterialTiles() {
        for (int m = 1; m < Materials.count(); m++) {
            tile[m] = new short[SIZE * SIZE];
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    tile[m][y << 8 | x] = texel(m, x, y);
                }
            }
        }
        colours();
    }

    private static short entry(int layer, float level) {
        return (short) (layer << 8 | Math.clamp(Math.round(level * 16), 0, 255));
    }

    private static float wave(float cycles, int at, float shift) {
        return (float) Math.sin(at * cycles * 2 * Math.PI / SIZE + shift);
    }

    private static short texel(int m, int x, int y) {
        return switch (m) {
            case Mat.LOAM -> loam(x, y);
            case Mat.CLAY -> entry(HOST, 2.7f + wave(37, y, N.centred(x, y, 14, 9, 5) * 11) * 0.8f + N.grain(x, y, 1, 2) * 0.4f);
            case Mat.SAND -> entry(HOST, 2.7f);
            case Mat.GRAVEL -> entry(HOST, 2.7f);
            case Mat.SNOW -> entry(HOST, 5.2f + N.centred(x, y, 8, 5, 3) * 2);
            case Mat.ASH -> entry(HOST, 2.6f);
            case Mat.STONE -> entry(HOST, stone(x, y));
            case Mat.SANDSTONE -> entry(HOST, sandstone(x, y));
            case Mat.BASALT -> entry(HOST, basalt(x, y));
            case Mat.QUARTZ -> entry(HOST, quartz(x, y));
            case Mat.OBSIDIAN -> entry(HOST, obsidian(x, y));
            case Mat.ROOT -> entry(HOST, 2.9f + wave(37, x, wave(9, y, 0) * 3) * 1.1f + (TileNoise.at(x, y / 3, 4) - 0.5f));
            case Mat.MOSS -> entry(HOST, 2.4f + N.grain(x, y, 1, 7) * 2 + N.centred(x, y, 4, 4, 3) * 1.5f);
            case Mat.ICE -> entry(HOST, ice(x, y));
            case Mat.WATER -> entry(HOST, 3.6f + N.centred(x, y, 12, 2.2f, 67) * 2.4f);
            case Mat.OIL -> entry(HOST, 1.1f + N.centred(x, y, 14, 2.5f, 5) * 2);
            case Mat.ACID -> entry(HOST, 3.3f + N.centred(x, y, 7, 3, 6) * 2.6f + (N.grain(x, y, 1, 9) > 0.475f ? 1.6f : 0));
            case Mat.LAVA -> entry(HOST, Math.max(2, 4.7f + N.centred(x, y, 11, 3.2f, 66) * 5.5f));
            case Mat.CRYO -> entry(HOST, 4.2f + N.centred(x, y, 8, 3, 6) * 3);
            case Mat.MOLTEN_GOLD -> entry(HOST, Math.max(3, 4.7f + N.centred(x, y, 9, 3, 6) * 4));
            case Mat.ICHOR -> entry(HOST, 2.2f + N.centred(x, y, 8, 3, 6) * 2);
            // Gas and fire tiles hold a density, 0 to 1, times 8.
            case Mat.STEAM, Mat.SMOKE, Mat.METHANE -> entry(HOST, Math.clamp((N.fractal(x, y, 7, 6, m) - 0.3f) * 3, 0, 1) * 8);
            case Mat.FIRE -> entry(HOST, N.fractal(x, y, 3, 6, 9) * 8);
            case Mat.BUILT_METAL -> metal(x, y);
            case Mat.PLATFORM -> x % 8 == 3 ? entry(ACCENT, 0) : entry(HOST, 4);
            case Mat.BEDROCK -> entry(HOST, 2.2f + (N.boulder(x, y, 22, 16, 21) - 2.6f) * 0.8f);
            case Mat.IRON, Mat.COAL, Mat.GOLD, Mat.BLASTSPAR, Mat.RIMEGLASS, Mat.EMBER, Mat.EMBER_QUENCHED -> Ore.of(m).texel(x, y);
            default -> entry(HOST, 3);
        };
    }

    private static short loam(int x, int y) {
        if (N.grain(x, y, 2, 3) > 0.465f) {
            return entry(ACCENT, 3 + (x + y & 1));
        }
        if (Math.abs(N.centred(x, y, 11, 5, 4)) < 0.012f) {
            return entry(HOST, 1);
        }
        return entry(HOST, 2.6f + N.centred(x, y, 6, 4, 1) * 3 + N.grain(x, y, 1, 2) * 1.1f);
    }

    static float stone(int x, int y) {
        return N.boulder(x, y, 15, 10, 1);
    }

    private static float sandstone(int x, int y) {
        // Quiet bands: they lie behind everything that crawls in the Tar Hollows.
        float v = 2.6f + wave(25, y, N.centred(x, y, 22, 12, 7) * 9) * 0.45f + N.grain(x, y, 1, 8) * 0.6f;
        boolean bed = y * 23 / SIZE != (y - 1) * 23 / SIZE;
        return bed && TileNoise.at(x / 8, y, 3) > 0.3f ? v - 0.8f : v;
    }

    private static float basalt(int x, int y) {
        int bent = Math.floorMod(x + Math.round(N.centred(x, y, 9, 40, 3) * 4), SIZE);
        int column = bent / 8;
        int inside = bent % 8;
        float along = Math.floorMod(y + column * 7, SIZE) * 13f / SIZE;
        float v = 2.5f + (TileNoise.at(column, (int) along, 4) - 0.5f) * 1.3f;
        v += inside == 0 ? -1.8f : inside == 1 ? 1.1f : 0;
        if (along - (int) along < 13f / SIZE) {
            v -= 1.6f;
        }
        return v + N.grain(x, y, 1, 5) * 0.7f;
    }

    private static float quartz(int x, int y) {
        int u = Math.floorMod(x + y, SIZE);
        int q = Math.floorMod(x * 2 - y, SIZE);
        int edge = Math.min(u % 16, q % 16);
        float v = 2.8f + (TileNoise.at(u / 16, q / 16, 2) - 0.5f) * 2.2f;
        return v + (edge == 0 ? 1.4f : u % 16 == 1 ? -1 : 0);
    }

    private static float obsidian(int x, int y) {
        float a = N.centred(x, y, 9, 9, 3);
        return 1 + (Math.abs(a) < 0.018f ? 3.4f : Math.abs(a - 0.05f) < 0.012f ? 1.6f : 0);
    }

    static float ice(int x, int y) {
        float phase = Math.floorMod(x * 2 + y, SIZE) * 11f / SIZE;
        float across = (phase - (int) phase) * SIZE / 11;
        return 2.9f + (across < 2 ? 1.6f : across < 3 ? 0.8f : 0) + N.centred(x, y, 10, 10, 4) * 1.8f;
    }

    private static short metal(int x, int y) {
        if (x % 16 == 3 && y % 8 == 3) {
            return entry(ACCENT, 0);
        }
        return entry(HOST, 3.3f + (y % 8 == 0 ? 1.4f : y % 8 == 7 ? -1.6f : 0) + (x % 16 == 0 ? -1.5f : 0) + N.grain(x, y, 1, 3) * 0.4f);
    }

    /**
     * Ore: host rock with jittered shapes. Every ore has its own silhouette, so they differ without colour.
     *
     * @param skip share of places without a shape @param radius mean size in px
     */
    private record Ore(int kind, int host, float cellW, float cellH, float skip, float radius) {
        static Ore of(int mat) {
            return switch (mat) {
                case Mat.IRON -> new Ore(1, Mat.STONE, 7, 5, 0.22f, 3.2f);
                case Mat.COAL -> new Ore(2, Mat.STONE, 8, 6, 0.12f, 4.4f);
                case Mat.GOLD -> new Ore(3, Mat.QUARTZ, 7, 5, 0.3f, 3);
                case Mat.BLASTSPAR -> new Ore(4, Mat.SANDSTONE, 7, 7, 0.25f, 3.2f);
                case Mat.RIMEGLASS -> new Ore(5, Mat.ICE, 8, 8, 0.22f, 4.4f);
                case Mat.EMBER -> new Ore(6, Mat.BASALT, 8, 7, 0.2f, 3.7f);
                default -> new Ore(7, Mat.BASALT, 8, 7, 0.2f, 3.7f);
            };
        }

        short texel(int x, int y) {
            // Quenched ember keeps the shapes of ember.
            int look = kind == 7 ? 6 : kind;
            int nx = N.columns(cellW);
            int ny = N.rows(cellH);
            float cw = (float) SIZE / nx;
            float ch = (float) SIZE / ny;
            float best = Float.MAX_VALUE;
            float bx = 0;
            float by = 0;
            float tone = 0;
            for (int j = -1; j <= 1; j++) {
                for (int i = -1; i <= 1; i++) {
                    int col = (int) (x / cw) + i;
                    int row = (int) (y / ch) + j;
                    int c = Math.floorMod(col, nx);
                    int r = Math.floorMod(row, ny);
                    if (TileNoise.at(c, r, 24 + look) < skip) {
                        continue;
                    }
                    float dx = x + 0.5f - (col + 0.25f + 0.5f * TileNoise.at(c, r, 21)) * cw;
                    float dy = y + 0.5f - (row + 0.25f + 0.5f * TileNoise.at(c, r, 22)) * ch;
                    float size = radius * (0.65f + 0.5f * TileNoise.at(c, r, 23));
                    float d = shape(look, dx, dy, size);
                    if (d < best) {
                        best = d;
                        bx = dx / size;
                        by = dy / size;
                        tone = TileNoise.at(c, r, 25) - 0.5f;
                    }
                }
            }
            if (best < 0) {
                return shape(x, y, bx, by, tone);
            }
            int under = MaterialTiles.texel(host, x, y);
            return best < 0.9f ? entry(SOCKET, (under & 255) / 16f) : entry(HOST, (under & 255) / 16f - 0.25f);
        }

        /** Signed distance, below 0 inside. */
        private static float shape(int look, float dx, float dy, float size) {
            float ax = Math.abs(dx);
            float ay = Math.abs(dy);
            return switch (look) {
                case 1 -> Math.max(Math.abs(dx + dy * 0.3f) * 0.62f, ay * 1.15f) - size * 0.62f;
                case 2 -> Math.max(ax, ay) - size * 0.72f;
                case 3 -> (float) Math.hypot(dx / 1.2f, dy) - size * 0.8f;
                case 4 -> Math.min(ax + ay * 2.6f, Math.min(ay + ax * 2.6f, Math.abs(dx - dy) * 1.9f + Math.abs(dx + dy) * 0.75f))
                        - size * 1.25f;
                case 5 -> Math.abs(dx + dy * 0.45f) * 2.3f + ay * 0.62f - size;
                default -> ax * 1.25f + ay * 0.8f - size * 1.05f;
            };
        }

        private short shape(int x, int y, float bx, float by, float tone) {
            float spread = Math.abs(bx) + Math.abs(by);
            return switch (kind) {
                case 1 -> N.grain(x, y, 1, 31) > 0.3f ? entry(ACCENT, 0) : entry(ORE, 3.7f - (bx * 0.9f + by * 1.4f) + tone);
                case 2 -> bx + by < -0.9f ? entry(ACCENT, 0) : entry(ORE, Math.max(1, 1.1f - (bx + by) * 0.6f));
                case 6 -> entry(ORE, Math.clamp(5.6f - spread * 2.6f, 1, 7));
                case 7 -> entry(ORE, spread < 0.42f ? 3 : bx + by < -0.5f ? 5 : 2);
                case 4 -> entry(ORE, Math.max(1, 3.1f - (bx * 0.9f + by * 1.4f) + tone));
                default -> entry(ORE, Math.max(1, 3.7f - (bx * 0.9f + by * 1.4f) + tone));
            };
        }
    }

    private void colours() {
        MaterialColors plain = new MaterialColors();
        for (int m = 1; m < Materials.count(); m++) {
            for (int level = 0; level < 16; level++) {
                put(m, HOST, level, tinted(m, Palette.at(plain.ramp(m), level)), 0);
            }
        }
        glowing(Mat.WATER, 0.10f);
        glowing(Mat.ACID, 0.55f);
        glowing(Mat.LAVA, 1);
        glowing(Mat.CRYO, 0.45f);
        glowing(Mat.MOLTEN_GOLD, 0.9f);
        glowing(Mat.FIRE, 1);
        // Water shines a little by itself but does not light rooms.
        glow[Mat.WATER] = 0;
        accent(Mat.LOAM, Palette.SLATE[3], Palette.SLATE[4]);
        accent(Mat.BUILT_METAL, Palette.STEEL[5], Palette.STEEL[5]);
        accent(Mat.PLATFORM, Palette.BRASS[4], Palette.BRASS[4]);
        ore(Mat.IRON, Mat.STONE, Palette.STEEL, 0xb0522c, 0);
        ore(Mat.COAL, Mat.STONE, Palette.INK, 0x4a5470, 0);
        ore(Mat.GOLD, Mat.QUARTZ, Palette.BRASS, Palette.BRASS[6], 0);
        ore(Mat.BLASTSPAR, Mat.SANDSTONE, Palette.BLAST, Palette.BLAST[5], 0.25f);
        ore(Mat.RIMEGLASS, Mat.ICE, Palette.RIME, Palette.RIME[5], 0.35f);
        ore(Mat.EMBER, Mat.BASALT, Palette.EMBER, Palette.EMBER[7], 0.85f);
        ore(Mat.EMBER_QUENCHED, Mat.BASALT, Palette.QUENCH, Palette.QUENCH[5], 0);
        shine[Mat.LAVA] = Palette.EMBER[4];
        shine[Mat.FIRE] = Palette.EMBER[5];
        shine[Mat.ACID] = Palette.ACID[3];
        shine[Mat.CRYO] = Palette.ICE[4];
        shine[Mat.MOLTEN_GOLD] = Palette.BRASS[4];
        shine[Mat.BLASTSPAR] = Palette.BLAST[3];
        shine[Mat.RIMEGLASS] = Palette.RIME[3];
        shine[Mat.EMBER] = Palette.EMBER[4];
    }

    private static int tinted(int m, int rgb) {
        return switch (m) {
            case Mat.CLAY -> Palette.mix(rgb, 0xa85a44, 0.38f);
            case Mat.QUARTZ -> Palette.mix(rgb, 0x8a6a90, 0.26f);
            case Mat.ASH -> Palette.mix(rgb, 0x5a4a4a, 0.4f);
            case Mat.OIL -> Palette.mix(rgb, 0x1a120c, 0.55f);
            default -> rgb;
        };
    }

    private void put(int m, int layer, int level, int rgb, float shine) {
        color[m << 6 | layer << 4 | level] = Palette.rgba(rgb, Math.round(shine * 255));
    }

    private void glowing(int m, float share) {
        glow[m] = share;
        for (int level = 0; level < 16; level++) {
            int i = m << 6 | level;
            color[i] = color[i] & ~255 | Math.round(share * 255);
        }
    }

    private void accent(int m, int dark, int bright) {
        for (int level = 0; level < 16; level++) {
            put(m, ACCENT, level, level < 4 ? dark : bright, 0);
        }
    }

    private void ore(int m, int host, int[] ramp, int accent, float shine) {
        glow[m] = shine;
        for (int level = 0; level < 16; level++) {
            int rock = color[host << 6 | level] >>> 8;
            put(m, HOST, level, rock, 0);
            put(m, SOCKET, level, Palette.mix(rock, Palette.INK[0], 0.55f), 0);
            put(m, ORE, level, Palette.at(ramp, level), shine);
            put(m, ACCENT, level, accent, m == Mat.IRON || m == Mat.COAL ? 0 : shine);
        }
    }
}
