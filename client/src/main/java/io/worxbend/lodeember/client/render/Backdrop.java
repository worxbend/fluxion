package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.sprite.TileNoise;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Everything behind the cells: a rock wall fixed to the world, silhouettes and mist seen through ragged holes in it, and
 * the dusk sky above ground. Colours are 0xRRGGBBAA with alpha = own light.
 */
final class Backdrop {
    /** Ordered dither, 0 to 15. */
    static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    /** Period of silhouettes and holes, px. */
    private static final int SPAN = 512;
    private static final int RIDGE = 1024;
    private static final int TIERS = 5;
    /** The usual looks, then one for each {@link Variant}. */
    private static final int WALLS = TIERS + Variant.values().length - 1;
    private static final int MIST = 0;
    private static final int BEAM = 1;
    private static final int FAR = 2;
    private static final int NEAR = 3;
    private static final int HOT = 4;
    private static final int SKY_BAND = 24;
    /** Px below the ridge that are remembered. */
    private static final int SHOULDER = 256;
    /** Half the band in which two layers mix. */
    private static final int BAND = 20;

    private static final TileNoise N = new TileNoise(SPAN, SPAN);
    private static final TileNoise RIDGES = new TileNoise(RIDGE, 64);
    /** Not made in a static initialiser: the threads that help would wait for the class, and it for them. */
    private static Backdrop baked;

    private final int[][] wall;
    /** What is different about each layer of the present world, by tier. */
    private final Variant[] variants = new Variant[TIERS];
    private final byte[][] far;
    private final byte[][] near;
    /** Noise that tears holes into the wall, about -1 to 1 times 100. */
    private final byte[] torn;
    /** Which columns carry a shaft of light; slanted when drawn. */
    private final boolean[] beams;
    private final int[] peaks;
    private final int[] hills;
    private final int[] pines;
    /** x of the burning crack by depth below the peak. */
    private final int[] crack;
    private int peakX;

    // The frame being drawn.
    private int left;
    private int top;
    private int groundY;
    private int nightfall;
    private boolean ablaze;
    private int tier;
    private int row;
    private final int[] rowColor = new int[10];
    /** Colours of the ridges in this row: pines, hills before either sky colour. */
    private int pineColor;
    private final int[] hillColor = new int[2];
    /** The layer the wall of this row belongs to, and how far the next one reaches into it. */
    private int wallTier;
    private boolean frays;
    private int frayAbove;
    private int tornRow;
    private int wallRow;
    /** Right below the ground nothing shows through. */
    private boolean shallow;
    /** Snow and light on the mountain by {@code depth << 10 | column}, worked out when first seen: 4 known, 2 snow, 1 lit. */
    private final byte[] shoulder = new byte[RIDGE * SHOULDER];
    private int skyA;
    private int skyB;
    private int skyMix;
    private float skyBlend;

    /** One for each painter: the pictures are shared, the frame being drawn is not. */
    static synchronized Backdrop get() {
        if (baked == null) {
            baked = new Backdrop();
        }
        return new Backdrop(baked);
    }

    private Backdrop(Backdrop from) {
        wall = from.wall;
        far = from.far;
        near = from.near;
        torn = from.torn;
        beams = from.beams;
        peaks = from.peaks;
        hills = from.hills;
        pines = from.pines;
        crack = from.crack;
        peakX = from.peakX;
        Arrays.fill(variants, Variant.PLAIN);
    }

    private Backdrop() {
        wall = new int[WALLS][];
        far = new byte[TIERS][];
        near = new byte[TIERS][];
        torn = new byte[SPAN * SPAN];
        beams = new boolean[SPAN];
        peaks = new int[RIDGE];
        hills = new int[RIDGE];
        pines = new int[RIDGE];
        crack = new int[90];
        IntStream.range(0, TIERS * 3 + WALLS - TIERS + 1).parallel().forEach(job -> {
            if (job == TIERS * 3) {
                for (int i = 0; i < torn.length; i++) {
                    torn[i] = (byte) Math.round(N.centred(i % SPAN, i / SPAN, 17, 15, 71) * 200);
                }
                return;
            }
            if (job > TIERS * 3) {
                int v = job - TIERS * 3;
                wall[TIERS + v - 1] = bakeWall(BiomeLook.of(0, Variant.values()[v]));
                return;
            }
            int t = job / 3;
            switch (job % 3) {
                case 0 -> wall[t] = bakeWall(BiomeLook.of(t));
                case 1 -> far[t] = bakeSilhouettes(t, true);
                default -> near[t] = bakeSilhouettes(t, false);
            }
        });
        for (int x = 0; x < SPAN; x++) {
            beams[x] = N.fractal(x, 0, 46, 512, 102) > 0.57f;
        }
        bakeRidges();
    }

    // ---- baking

    private static int[] bakeWall(BiomeLook look) {
        MaterialTiles tiles = MaterialTiles.get();
        int size = MaterialTiles.SIZE;
        int[] out = new int[size * size];
        TileNoise n = new TileNoise(size, size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                // Large soft stones give every wall relief; the host texture on top names the rock.
                float host = (tiles.tile[look.wall()][y << 8 | x] & 255) / 16f;
                float v = n.boulder(x, y, 17, 12, 17) * 0.52f + host * 0.26f;
                int rgb = tiles.color[look.wall() << 6 | Math.clamp(Math.round(v), 0, 15)] >>> 8;
                out[y * size + x] = Palette.mix(rgb, look.deep(), 0.36f);
            }
        }
        return out;
    }

    private static byte[] bakeSilhouettes(int tier, boolean distant) {
        byte[] out = new byte[SPAN * SPAN];
        for (int y = 0; y < SPAN; y++) {
            for (int x = 0; x < SPAN; x++) {
                out[y * SPAN + x] = (byte) silhouette(tier, distant, x, y);
            }
        }
        return out;
    }

    private static int silhouette(int tier, boolean distant, int x, int y) {
        int full = distant ? FAR : NEAR;
        int seed = tier * 10 + (distant ? 91 : 95);
        float sx = distant ? 21 : 32;
        boolean solid = switch (tier) {
            case 2 -> machines(x, y, distant, seed);
            case 3 -> {
                // Pillars that narrow and widen, with icicles between them.
                float column = N.fractal(x, y, sx, 170, seed);
                int step = distant ? 16 : 32;
                // A ledge here and there, and icicles only below one.
                float ledge = (N.smooth(x, y / 256 * 64, 64, 64, seed + 4) - 0.55f) * 70;
                float under = (N.smooth(x / step * step, y / 256 * 64, 64, 64, seed + 4) - 0.55f) * 70;
                float hang = under > 4 ? TileNoise.at(x / step, y / 256, seed + 3) * 120 - Math.abs(x % step - step / 2f) * (distant ? 9 : 7) : 0;
                yield column > 0.555f || ledge > 4 && y % 256 < Math.max(ledge, hang + ledge);
            }
            case 4 -> {
                // Organ pipes of basalt from above and below, each cut off at its own height.
                int step = distant ? 8 : 16;
                int col = x / step * step;
                int block = y / 256;
                float from = N.smooth(col, block * 256 + 20, distant ? 60 : 110, 256, seed) * (distant ? 170 : 130) - 45 + TileNoise.at(col, block, seed) * 34;
                float to = N.smooth(col, block * 256 + 20, distant ? 50 : 90, 256, seed + 1) * (distant ? 150 : 120) - 45 + TileNoise.at(col, block, seed + 1) * 34;
                int slant = x % step * 5 / step;
                yield y % 256 < from + slant || 255 - y % 256 < to + slant || N.smooth(col, 0, distant ? 40 : 60, 512, seed + 2) > 0.8f;
            }
            default -> {
                float bent = x + (N.smooth(x, y, 60, 60, seed + 5) - 0.5f) * 26;
                float root = Math.abs(N.centred(bent, y, distant ? 17 : 30, 170, seed + 7));
                yield N.fractal(bent, y, sx, 128, seed) > (distant ? 0.53f : 0.56f) || root < 0.012f;
            }
        };
        if (solid) {
            // Joints between the pipes.
            return tier == 4 && x % (distant ? 8 : 16) == 0 ? distant ? NEAR : FAR : full;
        }
        if (!distant) {
            return MIST;
        }
        if (tier == 4) {
            // Far lava falls: thin threads of light.
            int fall = x % 170;
            float width = 1.2f + N.smooth(x, y, 32, 32, 7) * 2;
            if (Math.abs(fall - 84 - (N.smooth(0, y, 32, 64, 9) - 0.5f) * 8) < width) {
                return HOT;
            }
        }
        return MIST;
    }

    /** Derricks, pipes and dead wheels. */
    private static boolean machines(int x, int y, boolean distant, int seed) {
        int cell = 128;
        int cx = x / cell;
        int cy = y / cell;
        int lx = x % cell;
        int ly = y % cell;
        float kind = TileNoise.at(cx, cy, seed);
        boolean rock = N.fractal(x, y, distant ? 25 : 34, 128, seed + 1) > (distant ? 0.57f : 0.6f);
        if (rock) {
            return true;
        }
        if (kind < 0.4f) {
            // A lattice tower, widening downward.
            float half = 7 + ly * 0.13f;
            float d = Math.abs(lx - 60);
            boolean leg = Math.abs(d - half) < 1.6f;
            boolean rung = d < half && (ly % 18 < 2 || Math.abs((lx - 60 + half) / (2 * half) * 18 - ly % 18) < 1.1f);
            return leg || rung;
        }
        if (kind < 0.75f) {
            int pipe = 30 + (int) (TileNoise.at(cx, cy, seed + 2) * 50);
            boolean flange = ly % 40 < 4 && Math.abs(lx - pipe) < 8;
            boolean across = ly > 84 && ly < 92 && lx < pipe;
            return Math.abs(lx - pipe) < 5 || flange || across;
        }
        double r = Math.hypot(lx - 64, ly - 60);
        double a = Math.atan2(ly - 60, lx - 64) / Math.PI * 4;
        return Math.abs(r - 30) < 3.5 || r < 6 || r < 30 && Math.abs(a - Math.rint(a)) * r < 2.6;
    }

    private void bakeRidges() {
        int highest = 0;
        for (int x = 0; x < RIDGE; x++) {
            float broad = RIDGES.fractal(x, 0, 200, 64, 11);
            float rough = RIDGES.fractal(x, 20, 26, 64, 13) - 0.5f;
            peaks[x] = Math.round(40 + Math.max(0, broad - 0.3f) * 210 + rough * 24);
            hills[x] = Math.round(26 + RIDGES.fractal(x, 40, 110, 64, 17) * 46);
            // A row of firs: overlapping triangles with ragged sides.
            int tallest = 0;
            for (int i = -2; i <= 2; i++) {
                int tree = Math.floorMod(x / 9 + i, RIDGE / 9);
                float centre = (x / 9 + i) * 9 + 4 + (TileNoise.at(tree, 1, 5) - 0.5f) * 7;
                float height = 14 + TileNoise.at(tree, 2, 5) * 24;
                float side = Math.abs(x + 0.5f - centre);
                float at = height - side * 3.6f;
                tallest = Math.max(tallest, Math.round(at + (Math.floorMod((int) at, 5) - 2) * 0.9f));
            }
            pines[x] = 16 + Math.round(RIDGES.fractal(x, 10, 90, 64, 23) * 24) + Math.max(0, tallest);
            if (peaks[x] > peaks[highest]) {
                highest = x;
            }
        }
        peakX = highest;
        float at = 0;
        for (int d = 0; d < crack.length; d++) {
            at += (TileNoise.at(d / 3, 3, 31) - 0.47f) * 2.2f;
            crack[d] = Math.round(at);
        }
    }

    // ---- drawing

    void variants(Variant[] now) {
        System.arraycopy(now, 0, variants, 0, TIERS);
    }

    private int[] wall(int t) {
        return wall[variants[t] == Variant.PLAIN ? t : TIERS + variants[t].ordinal() - 1];
    }

    /**
     * @param nightfall 0 to 3, how far the evening has come
     * @param ablaze the mountain crack burns with full light
     */
    void frame(int newLeft, int newTop, int newGroundY, int newNightfall, boolean isAblaze) {
        left = newLeft;
        top = newTop;
        groundY = newGroundY;
        nightfall = newNightfall;
        ablaze = isAblaze;
        pineColor = Palette.rgba(Palette.mix(0x141726, 0x0c0d1c, nightfall * 0.25f), 150);
    }

    void row(int y) {
        row = y;
        int wy = top + y;
        tier = BiomeLook.tierAt(groundY, wy);
        // Two steps of the gradient per row; the dither pattern picks one, so it bands like pixel art.
        float steps = 18;
        float down = y / (float) Canvas.H * steps;
        for (int k = 0; k < 2; k++) {
            float at = ((int) down + k) / steps;
            BiomeLook look = BiomeLook.of(tier, variants[tier]);
            int mist = look.mist(at);
            rowColor[MIST << 1 | k] = Palette.rgba(mist, 150);
            rowColor[BEAM << 1 | k] = Palette.rgba(Palette.mix(mist, tier == 4 ? 0xc8603c : 0xa8c4cc, 0.16f * (1 - at)), 165);
            rowColor[FAR << 1 | k] = Palette.rgba(Palette.mix(mist, look.deep(), 0.5f), 140);
            rowColor[NEAR << 1 | k] = Palette.rgba(Palette.mix(mist, look.deep(), 0.8f), 110);
            rowColor[HOT << 1 | k] = Palette.rgba(Palette.mix(0xd9480f, mist, 0.35f), 200);
        }
        skyMix = Math.round((down - (int) down) * 16);
        float band = Math.clamp((wy - (groundY - 270)) / 230f, 0, 1) * 230 / SKY_BAND;
        skyA = sky((int) band * SKY_BAND / 230f);
        skyB = sky(((int) band + 1) * SKY_BAND / 230f);
        skyBlend = band - (int) band;
        hillColor[0] = hill(skyA);
        hillColor[1] = hill(skyB);
        wallTier = Math.max(1, tier);
        int border = Biomes.BY_TIER.get(wallTier).y1();
        frays = wallTier < 4 && wy > border - BAND;
        frayAbove = (border + BAND / 2 - wy) * 2;
        tornRow = (wy & 511) << 9;
        wallRow = (wy & 255) << 8;
        shallow = wy < groundY + 14;
    }

    private int hill(int sky) {
        return Palette.rgba(Palette.mix(Palette.mix(0x33304c, sky, 0.12f), 0x0c0d1c, nightfall * 0.2f), 170);
    }

    /** Snow on the shoulders that face the light. */
    private int shoulder(int p, int depth) {
        int at = depth < SHOULDER ? depth * RIDGE + p : -1;
        if (at >= 0 && shoulder[at] != 0) {
            return shoulder[at];
        }
        float fold = RIDGES.smooth(p + depth * 0.6f, depth, 17, 32, 3);
        boolean snow = depth < 6 + fold * 26 && peaks[p] > 82 + fold * 12;
        int slope = peaks[Math.floorMod(p + 9, RIDGE)] - peaks[Math.floorMod(p - 9, RIDGE)];
        boolean lit = slope * 0.03f + (RIDGES.smooth(p + depth * 0.9f, depth, 23, 32, 9) - 0.5f) * 1.6f > 0;
        int look = 4 | (snow ? 2 : 0) | (lit ? 1 : 0);
        if (at >= 0) {
            shoulder[at] = (byte) look;
        }
        return look;
    }

    private int sky(float down) {
        int dusk = down < 0.55f ? Palette.mix(0x2c2850, 0x6a4468, down / 0.55f)
                : Palette.mix(0x6a4468, 0xc4614a, Math.min(1, (down - 0.55f) / 0.45f));
        return Palette.mix(dusk, 0x0c0d1c, nightfall * 0.2f);
    }

    /** Colour of the sky at a view column of the current row. */
    int skyAt(int x) {
        int dither = BAYER[(row & 3) << 2 | x & 3];
        // The second half of each band is dithered into the next.
        boolean next = (skyBlend - 0.5f) / 0.5f > (dither + 0.5f) / 16;
        int color = next ? skyB : skyA;
        int glow = 205;
        int wy = top + row;
        int drift = top - (groundY - 190);
        int above = groundY - wy;
        int p = Math.floorMod(x + left / 8 + 400, RIDGE);
        int peakBase = above + Math.round(drift * 0.8f);
        int hillBase = above + Math.round(drift * 0.55f);
        int pineBase = above + Math.round(drift * 0.3f);
        int q = Math.floorMod(x + left / 4, RIDGE);
        int r = Math.floorMod(x + left / 2, RIDGE);
        if (pineBase < pines[r] - 4) {
            return pineColor;
        }
        if (hillBase < hills[q]) {
            return hillColor[next ? 1 : 0];
        }
        int depth = peaks[p] - peakBase;
        if (depth > 0) {
            int into = peaks[peakX] - peakBase;
            if (into >= 6 && into < crack.length) {
                int off = Math.abs(p - peakX - crack[into]);
                int width = into > 60 ? 0 : 1;
                if (off <= width) {
                    int heat = ablaze ? 6 - off : 4 - off - (into > 40 ? 1 : 0);
                    return Palette.rgba(Palette.EMBER[heat], 255);
                }
                if (off < (ablaze ? 7 : 3)) {
                    return Palette.rgba(Palette.mix(0x4a3a58, Palette.EMBER[3], (ablaze ? 0.5f : 0.3f) - off * 0.06f), 190);
                }
            }
            int look = shoulder(p, depth);
            boolean lit = (look & 1) != 0;
            int rock = (look & 2) != 0 ? lit ? 0x9a8aa8 : 0x6c6488 : lit ? 0x54476a : 0x443c5c;
            return Palette.rgba(Palette.mix(Palette.mix(rock, color, 0.25f), 0x0c0d1c, nightfall * 0.2f), 185);
        }
        if (above > 130 && (TileNoise.hash(x + left / 16, wy, 77) & 1023) < 1 + nightfall) {
            return Palette.rgba(0xd8d0e8, 220);
        }
        return Palette.rgba(color, glow);
    }

    /**
     * Colour of the cave background at a view column of the current row.
     *
     * @param open share of open space around, 0 to 1; wide halls show the distance, tunnels only their wall
     */
    int caveAt(int x, float open) {
        int wx = left + x;
        int tear = torn[tornRow | wx & 511];
        // Two layers fray into each other instead of meeting at a line.
        int t = frays && tear > frayAbove ? wallTier + 1 : wallTier;
        float hole = (open - 0.58f) * 2.4f + tear / 100f * 0.75f;
        return hole < 0.08f || shallow ? Palette.rgba(wall(t)[wallRow | wx & 255], 0) : through(x, wx, t, hole);
    }

    /** What shows through a hole in the wall, and the thin edge of the hole. */
    private int through(int x, int wx, int t, float hole) {
        if (hole < 0.14f) {
            return Palette.rgba(Palette.mix(wall(t)[wallRow | wx & 255], BiomeLook.of(t, variants[t]).mistTop(), 0.3f), 20);
        }
        int kind = near[t][(row + top / 2 & 511) << 9 | x + left / 2 & 511];
        if (kind == MIST) {
            int high = row + top / 4;
            kind = far[t][(high & 511) << 9 | x + left / 4 & 511];
            if (kind == MIST && beams[x + left / 4 + high * 11 / 50 & 511]) {
                kind = BEAM;
            }
        }
        return rowColor[kind << 1 | (skyMix > BAYER[(row & 3) << 2 | x & 3] ? 1 : 0)];
    }
}
