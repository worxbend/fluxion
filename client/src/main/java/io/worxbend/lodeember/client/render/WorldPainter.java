package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.sprite.TileNoise;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Variants;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Turns the cells in view, and what is behind them, into unlit pixels. The whole view is painted every time; there is
 * nothing to go stale. Plain Java, no GL.
 */
final class WorldPainter {
    static final int W = Canvas.W;
    static final int H = Canvas.H;
    /** How far the light rim of rock reaches inwards. */
    private static final int RIM = 9;
    private static final int NW = W + 2 * RIM;
    private static final int NH = H + 2 * RIM;
    private static final int DEEPEST = 40;

    private static final boolean[] SOLID = new boolean[256];
    private static final boolean[] LIQUID = new boolean[256];
    private static final boolean[] POWDER = new boolean[256];
    private static final boolean[] VEIN = new boolean[256];
    /** Rock that is only rock, and needs none of the questions asked about the others. */
    private static final boolean[] PLAIN = new boolean[256];
    /** Edge shading by distance to the open, in 1/16 levels. */
    private static final int[] RIM_LEVEL = new int[RIM + 1];
    /** Glowing cracks in basalt. */
    private static final boolean[] CRACK = new boolean[1 << 16];
    private static final int ORE_PULSE = 40;
    /** Distance to the open before it is measured, by material. */
    private static final byte[] START = new byte[256];
    private static final VarHandle EIGHT = MethodHandles.byteArrayViewVarHandle(long[].class, ByteOrder.nativeOrder());
    private static final long ALL_DEEP = 0x0101010101010101L * RIM;

    static {
        for (int m = 0; m < Materials.count(); m++) {
            SOLID[m] = Materials.KIND[m] == Kind.SOLID || Materials.KIND[m] == Kind.POWDER;
            POWDER[m] = Materials.KIND[m] == Kind.POWDER;
            LIQUID[m] = Materials.KIND[m] == Kind.LIQUID;
            START[m] = (byte) (SOLID[m] ? RIM : 0);
        }
        for (int m : new int[] {Mat.IRON, Mat.COAL, Mat.GOLD, Mat.BLASTSPAR, Mat.RIMEGLASS, Mat.EMBER, Mat.EMBER_QUENCHED}) {
            VEIN[m] = true;
        }
        for (int m = 0; m < Materials.count(); m++) {
            PLAIN[m] = SOLID[m] && !VEIN[m] && m != Mat.BASALT;
        }
        for (int d = 0; d <= RIM; d++) {
            RIM_LEVEL[d] = Math.round((1.25f - 0.22f * d) * 16);
        }
        TileNoise n = new TileNoise(256, 256);
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                CRACK[y << 8 | x] = Math.abs(n.centred(x, y, 15, 15, 44)) < 0.010f && n.smooth(x, y, 20, 20, 46) > 0.52f;
            }
        }
    }

    /** 0xRRGGBBAA, alpha = own light. */
    final int[] pixels = new int[W * H];
    /** 0xRRGGBBAA: red = how much a liquid hides what is in it, green = hot air, blue = background. */
    final int[] mask = new int[W * H];

    private final MaterialTiles tiles = MaterialTiles.get();
    private final Backdrop backdrop = Backdrop.get();
    private final Decor decor = new Decor();
    private final int[] color = tiles.color.clone();
    private final byte[] near = new byte[NW * NH];
    private final int[] depth = new int[W];
    private final int[] heat = new int[W];
    private int[] surface;

    static boolean solid(int mat) {
        return SOLID[mat];
    }

    static boolean liquid(int mat) {
        return LIQUID[mat];
    }

    static boolean ore(int mat) {
        return VEIN[mat];
    }

    /** What a frame looks like besides the cells. {@code eyeX, eyeY} is where Prospector's Eye looks from; see {@code eye}. */
    record Scene(int left, int top, int groundY, long tick, int nightfall, boolean ablaze, boolean eye, float eyeX, float eyeY) {}

    /** What is different about each layer, by tier from 0. Without it all look as usual. */
    void variants(Variants.Variant[] variants) {
        backdrop.variants(variants);
    }

    void paint(CellWorld world, LightGrid grid, Scene s, Settings settings) {
        if (surface == null) {
            surface = SurfaceLine.of(world, s.groundY);
        }
        distances(world, s.left, s.top);
        backdrop.frame(s.left, s.top, s.groundY, s.nightfall, s.ablaze);
        breathe(s.tick);
        startLiquids(world, s.left, s.top);
        grid.columns(s.left);
        short[][] texel = tiles.tile;
        int[] cells = world.cells;
        int[] px = pixels;
        int[] marks = mask;
        int[] deep = depth;
        boolean lava = false;
        int flow = (int) (s.tick / 6);
        for (int y = 0; y < H; y++) {
            int wy = s.top + y;
            grid.row(wy);
            backdrop.row(y);
            int row = wy >= 0 && wy < world.h ? world.idx(0, wy) : -1;
            for (int x = 0; x < W; x++) {
                int wx = s.left + x;
                int i = y * W + x;
                int c = row < 0 || wx < 0 || wx >= world.w ? Mat.BEDROCK : cells[row + wx];
                int m = c & Cell.MAT_MASK;
                if (SOLID[m]) {
                    deep[x] = 2;
                    marks[i] = 255;
                    int around = near((y + RIM) * NW + x + RIM);
                    int t = texel[m][(wy & 255) << 8 | wx & 255];
                    int look = look(c, m, t, around);
                    px[i] = PLAIN[m] && !Cell.burning(c) ? look : rock(c, m, t, look, wx, wy, around, s, settings);
                } else if (LIQUID[m]) {
                    px[i] = liquid(c, m, wx, wy, deep[x], flow, s.tick);
                    deep[x] = Math.min(DEEPEST, deep[x] + 1);
                    marks[i] = (m == Mat.WATER ? 120 : 190) << 24 | 255;
                    lava |= m == Mat.LAVA;
                } else {
                    deep[x] = 0;
                    marks[i] = 255 << 8 | 255;
                    int behind = wx >= 0 && wx < world.w && wy < surface[wx] ? backdrop.skyAt(x) : backdrop.caveAt(x, grid.openAt(x));
                    px[i] = m == Mat.AIR ? behind : air(c, m, wx, wy, behind, s.tick);
                }
            }
        }
        decor.paint(world, s, pixels, surface, settings.reduceMotion);
        if (lava && !settings.reduceMotion) {
            hotAir(world, s.left, s.top);
        }
    }

    private int near(int i) {
        // Bits: distance, then which neighbours are open. Only the outermost px has any.
        int d = near[i];
        return d > 1 ? d : d | (near[i - NW] == 0 ? 16 : 0) | (near[i - 1] == 0 ? 32 : 0) | (near[i + NW] == 0 ? 64 : 0)
                | (near[i + 1] == 0 ? 128 : 0);
    }

    /** City-block distance of every solid px to the nearest open one, capped. */
    private void distances(CellWorld world, int left, int top) {
        // Usually the view lies within the border of the world and can be read straight from the array.
        boolean bordered = left - RIM >= -CellWorld.PAD && left + W + RIM <= world.w + CellWorld.PAD
                && top - RIM >= -CellWorld.PAD && top + H + RIM <= world.h + CellWorld.PAD;
        for (int y = 0; y < NH; y++) {
            int wy = top - RIM + y;
            int at = world.idx(left - RIM, wy);
            for (int x = 0; x < NW; x++) {
                near[y * NW + x] = START[bordered ? world.cells[at + x] & Cell.MAT_MASK : world.mat(left - RIM + x, wy)];
            }
        }
        // Eight px at a time where nothing is to be done: most of the view is air or deep in the rock.
        byte[] all = near;
        for (int i = NW; i < all.length; ) {
            if (i + 8 <= all.length) {
                long eight = (long) EIGHT.get(all, i);
                if (eight == 0 || eight == ALL_DEEP && all[i - 1] == RIM && (long) EIGHT.get(all, i - NW) == ALL_DEEP) {
                    i += 8;
                    continue;
                }
            }
            for (int end = Math.min(all.length, i + 8); i < end; i++) {
                if (all[i] != 0) {
                    all[i] = (byte) Math.min(all[i], Math.min(all[i - 1], all[i - NW]) + 1);
                }
            }
        }
        for (int i = all.length - NW - 1; i >= 0; ) {
            if (i >= 7) {
                long eight = (long) EIGHT.get(all, i - 7);
                if (eight == 0 || eight == ALL_DEEP && all[i + 1] == RIM && (long) EIGHT.get(all, i - 7 + NW) == ALL_DEEP) {
                    i -= 8;
                    continue;
                }
            }
            for (int end = Math.max(-1, i - 8); i > end; i--) {
                if (all[i] > 1) {
                    all[i] = (byte) Math.min(all[i], Math.min(all[i + 1], all[i + NW]) + 1);
                }
            }
        }
    }

    /** Glow that changes over time but is the same everywhere. */
    private void breathe(long tick) {
        float slow = (float) Math.sin(tick * 2 * Math.PI * 0.4 / 60);
        int glow = Math.round((0.85f + 0.12f * slow) * 255);
        for (int level = 0; level < 16; level++) {
            int i = Mat.EMBER << 6 | MaterialTiles.ORE << 4 | level;
            color[i] = color[i] & ~255 | glow;
        }
    }

    /** Any solid px by its texture, its place in the rock and the damage it has taken. */
    private int look(int c, int m, int t, int around) {
        int layer = t >> 8;
        int level = t & 255;
        int edge = RIM_LEVEL[around & 15];
        edge += (around & 16) != 0 ? 30 : 0;
        edge += (around & 32) != 0 ? 11 : 0;
        edge -= (around & 64) != 0 ? 14 : 0;
        edge -= (around & 128) != 0 ? 8 : 0;
        int shade = Cell.shade(c);
        if (POWDER[m]) {
            // The grain travels with the cell, so falling powder does not flicker.
            level += (shade - 7) * (m == Mat.GRAVEL ? 4 : 2);
        } else {
            // A few missing edge pixels keep outlines from looking drawn with a ruler.
            if ((shade & 7) == 0) {
                edge /= 3;
            }
            int cost = Materials.DIG_E16[m];
            int dug = Cell.aux(c);
            if (dug > 0 && cost > 0) {
                level -= Math.min(28, dug * 28 / cost);
            }
        }
        if (layer == MaterialTiles.ORE) {
            edge >>= 1;
        }
        return color[m << 6 | layer << 4 | Math.clamp(level + edge + 8 >> 4, 0, 15)];
    }

    /** What burns, glows or cracks: changes the plain {@link #look}. */
    private int rock(int c, int m, int t, int look, int wx, int wy, int around, Scene s, Settings settings) {
        int layer = t >> 8;
        int glow = 0;
        int out = look;
        if (m == Mat.BASALT && CRACK[(wy & 255) << 8 | wx & 255] && (around & 15) > 1) {
            out = Palette.rgba(Palette.EMBER[(wx * 7 + wy * 3 & 3) == 0 ? 5 : 3], 190);
        }
        if (Cell.burning(c)) {
            int flicker = TileNoise.hash(wx, wy, (int) (s.tick >> 2)) & 7;
            return Palette.rgba(Palette.mix(out >>> 8, Palette.EMBER[flicker < 2 ? 5 : flicker < 5 ? 4 : 3], flicker < 6 ? 0.8f : 0.3f), 230);
        }
        if (m == Mat.BLASTSPAR) {
            int timer = Cell.timer(c);
            if (timer >= 128 && layer != MaterialTiles.HOST) {
                boolean bright = settings.reduceFlashes || s.tick * 8 / 60 % 2 == 0;
                return Palette.rgba(bright ? Palette.BLAST[5] : Palette.BLAST[4], 255);
            }
            if (timer > 0 && timer < 128) {
                return Palette.rgba(Palette.mix(out >>> 8, Palette.WATER[2], 0.45f), 20);
            }
        }
        if (VEIN[m]) {
            if (s.eye && layer == MaterialTiles.ORE) {
                float dx = wx - s.eyeX;
                float dy = wy - s.eyeY;
                float d = dx * dx + dy * dy;
                if (d < 220 * 220) {
                    float wave = (float) Math.sin((Math.sqrt(d) - s.tick * 1.2) / ORE_PULSE * Math.PI);
                    glow = Math.round((0.42f + 0.16f * wave) * 255 * Math.min(1, (220 - (float) Math.sqrt(d)) / 40));
                }
            }
            if (settings.outlineOre && layer != MaterialTiles.ORE && (around & 15) < 2) {
                return Palette.rgba(Palette.BONE[4], 150);
            }
        }
        return glow > (out & 255) ? out & ~255 | glow : out;
    }

    /** Rows of the same liquid above the view count as depth too. */
    private void startLiquids(CellWorld world, int left, int top) {
        for (int x = 0; x < W; x++) {
            int d = 0;
            int m = world.mat(left + x, top - 1);
            while (d < DEEPEST && LIQUID[m] && world.mat(left + x, top - 1 - d) == m) {
                d++;
            }
            depth[x] = SOLID[m] ? 2 : d;
        }
    }

    private int liquid(int c, int m, int wx, int wy, int deep, int flow, long tick) {
        short[] tile = tiles.tile[m];
        int t;
        if ((Cell.aux(c) & 15) > 2) {
            // Falling: streaks run down.
            t = tile[(wx * 3 & 255) << 8 | (int) (wy - tick * 3) & 255];
        } else {
            int drift = m == Mat.LAVA || m == Mat.MOLTEN_GOLD ? flow / 4 : flow * 9 / 10;
            t = tile[(wy & 255) << 8 | wx + drift & 255];
        }
        float v = (t & 255) / 16f;
        switch (m) {
            case Mat.WATER -> v = deep == 0 ? 5.5f : deep == 1 ? 4.4f : v - deep * 0.1f;
            case Mat.OIL -> {
                if (deep == 1 && TileNoise.at(wx / 4, 0, 3) > 0.4f) {
                    return Palette.rgba(0x8a6a3a, 0);
                }
                v = deep == 0 ? 3 : v;
            }
            case Mat.ACID -> v = deep == 0 ? 5 : v - deep * 0.08f;
            case Mat.LAVA -> v = deep == 0 ? 6 : deep < 3 ? Math.max(v, 5) : Math.max(2, v - deep * 0.075f);
            case Mat.ICHOR -> v = deep == 0 ? 6 : deep < 3 ? 5 : v;
            case Mat.CRYO -> v = deep == 0 ? 6 : v - deep * 0.08f;
            case Mat.MOLTEN_GOLD -> v = deep == 0 ? 6 : Math.max(3, v - deep * 0.04f);
            default -> v = deep == 0 ? 4 : v;
        }
        if (Cell.burning(c)) {
            return color[Mat.FIRE << 6 | 4 + (TileNoise.hash(wx, wy, (int) (tick >> 2)) & 1)];
        }
        return color[m << 6 | Math.clamp(Math.round(v), 0, 15)];
    }

    /** Gas and fire over what is behind them. */
    private int air(int c, int m, int wx, int wy, int behind, long tick) {
        int life = Cell.aux(c);
        int rise = (int) (tick / 5);
        int t = tiles.tile[m][(wy + rise & 255) << 8 | wx & 255] & 255;
        int dither = Backdrop.BAYER[(wy & 3) << 2 | wx & 3];
        if (m == Mat.FIRE) {
            t = tiles.tile[m][((int) (wy + tick * 2) & 255) << 8 | wx & 255] & 255;
            float v = 2.4f + Math.min(30, life) / 30f * 3.4f + (t / 128f - 0.5f) * 5;
            return color[Mat.FIRE << 6 | Math.clamp(Math.round(v), 2, 7)];
        }
        float strongest = m == Mat.SMOKE ? 0.9f : m == Mat.STEAM ? 0.55f : 0.45f;
        // Four steps of density, dithered into each other.
        float density = Math.min(1, life / 110f) * (0.45f + 0.55f * t / 128f) * 3 + (dither - 7.5f) / 16f;
        float cover = Math.clamp(Math.round(density), 0, 3) / 3f * strongest;
        int tint = m == Mat.SMOKE ? 0x3b3a44 : m == Mat.STEAM ? Palette.STEEL[5] : Palette.MOSS[4];
        return Palette.rgba(Palette.mix(behind >>> 8, tint, cover), Math.round((behind & 255) * (1 - cover)));
    }

    /** Marks the air above lava, where the picture shimmers. */
    private void hotAir(CellWorld world, int left, int top) {
        Arrays.fill(heat, 0);
        for (int y = H - 1; y >= 0; y--) {
            for (int x = 0; x < W; x++) {
                int m = world.mat(left + x, top + y);
                int h = m == Mat.LAVA ? 255 : SOLID[m] ? 0 : Math.max(0, heat[x] - 5);
                heat[x] = h;
                if (m != Mat.LAVA) {
                    mask[y * W + x] |= h << 16;
                }
            }
        }
    }
}
