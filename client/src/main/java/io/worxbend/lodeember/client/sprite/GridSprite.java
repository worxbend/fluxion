package io.worxbend.lodeember.client.sprite;

import io.worxbend.lodeember.client.gfx.Palette;
import java.util.HashMap;
import java.util.Map;

/**
 * A sprite written as a character grid, shaded and outlined by the rules of art-audio.md 5.1. No GL. The result is one
 * pixel larger than the grid on every side, for the outline.
 */
public final class GridSprite {
    private static final Map<Character, int[]> RAMPS = new HashMap<>();
    private static final Map<Character, Integer> FIXED = new HashMap<>();
    private static final String GLOWING = "EYFWGVCPA";

    static {
        RAMPS.put('o', Palette.EMBER);
        RAMPS.put('b', Palette.BRASS);
        RAMPS.put('s', Palette.STEEL);
        RAMPS.put('l', Palette.LEATHER);
        RAMPS.put('c', Palette.CLOTH);
        RAMPS.put('h', Palette.CHITIN);
        RAMPS.put('r', Palette.FLESH);
        RAMPS.put('g', Palette.FUNGUS);
        RAMPS.put('n', Palette.BONE);
        RAMPS.put('t', Palette.TIMBER);
        RAMPS.put('q', Palette.SLATE);
        RAMPS.put('a', Palette.BASALT);
        RAMPS.put('w', Palette.WATER);
        RAMPS.put('m', Palette.MOSS);
        RAMPS.put('i', Palette.ICE);
        RAMPS.put('p', Palette.BLAST);
        RAMPS.put('u', Palette.ACID);
        RAMPS.put('e', Palette.LOAM);
        RAMPS.put('d', Palette.SAND);
        FIXED.put('K', Palette.INK[0]);
        FIXED.put('E', Palette.EMBER[4]);
        FIXED.put('Y', Palette.EMBER[5]);
        FIXED.put('F', Palette.EMBER[6]);
        FIXED.put('W', Palette.EMBER[7]);
        FIXED.put('G', Palette.FUNGUS[5]);
        FIXED.put('V', Palette.HOSTILE);
        FIXED.put('C', Palette.WATER[5]);
        FIXED.put('S', Palette.STEEL[5]);
        FIXED.put('B', Palette.BRASS[5]);
        FIXED.put('N', Palette.BONE[5]);
        FIXED.put('R', Palette.FLESH[3]);
        FIXED.put('P', Palette.BLAST[4]);
        FIXED.put('A', Palette.ACID[4]);
        FIXED.put('H', Palette.HEALTH[4]);
    }

    public final int w;
    public final int h;
    /** 0xRRGGBBAA, 0 where empty. */
    public final int[] rgba;
    /** Pixels that light up in the dark. */
    public final boolean[] glow;

    private GridSprite(int w, int h) {
        this.w = w;
        this.h = h;
        rgba = new int[w * h];
        glow = new boolean[w * h];
    }

    /** The letters a grid may use, besides the dot. */
    static boolean known(char letter) {
        return RAMPS.containsKey(letter) || FIXED.containsKey(letter);
    }

    static GridSprite of(String name, Grid grid, boolean mirrored) {
        return mirrored ? mirrored(name, grid.text()) : of(name, grid.text());
    }

    /** Throws, naming the row, if rows differ in width or a letter is unknown. */
    public static GridSprite of(String name, String grid) {
        return shade(name, grid.strip().lines().map(String::strip).toArray(String[]::new));
    }

    /** The same sprite facing left: mirrored first, then shaded, so the light still comes from the upper left. */
    public static GridSprite mirrored(String name, String grid) {
        return shade(name, grid.strip().lines().map(r -> new StringBuilder(r.strip()).reverse().toString()).toArray(String[]::new));
    }

    private static GridSprite shade(String name, String[] rows) {
        GridSprite s = new GridSprite(rows[0].length() + 2, rows.length + 2);
        for (int y = 0; y < rows.length; y++) {
            if (rows[y].length() != rows[0].length()) {
                throw new IllegalArgumentException(name + ", row " + y + ": width " + rows[y].length() + ", not " + rows[0].length());
            }
            for (int x = 0; x < rows[y].length(); x++) {
                char c = rows[y].charAt(x);
                if (c == '.') {
                    continue;
                }
                int i = (y + 1) * s.w + x + 1;
                Integer fixed = FIXED.get(c);
                int[] ramp = RAMPS.get(c);
                if (fixed == null && ramp == null) {
                    throw new IllegalArgumentException(name + ", row " + y + ": unknown letter " + c);
                }
                int rgb = fixed != null ? fixed : ramp[Math.clamp(Math.round(level(rows, x, y, c)), 1, ramp.length - 1)];
                s.rgba[i] = Palette.rgba(rgb, 255);
                s.glow[i] = GLOWING.indexOf(c) >= 0;
            }
        }
        s.outline();
        return s;
    }

    private static float level(String[] rows, int x, int y, char c) {
        float v = 3;
        char up = at(rows, x, y - 1);
        if (up == '.') {
            v += 1.3f;
        } else if (up != c && up != 'K') {
            v -= 1;
        }
        if (at(rows, x, y + 1) == '.') {
            v -= 1.2f;
        }
        if (at(rows, x - 1, y) == '.') {
            v += 0.5f;
        }
        if (at(rows, x + 1, y) == '.') {
            v -= 0.8f;
        }
        int above = 0;
        while (at(rows, x, y - 1 - above) == c) {
            above++;
        }
        int below = 0;
        while (at(rows, x, y + 1 + below) == c) {
            below++;
        }
        int run = above + below + 1;
        if (run > 4) {
            v += (0.5f - (above + 0.5f) / run) * 1.8f;
        }
        return (7 * x + 13 * y) % 11 == 0 ? v - 0.35f : v;
    }

    private static char at(String[] rows, int x, int y) {
        return y < 0 || y >= rows.length || x < 0 || x >= rows[y].length() ? '.' : rows[y].charAt(x);
    }

    private void outline() {
        int[] before = rgba.clone();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (before[i] != 0) {
                    continue;
                }
                int[] near = {x > 0 ? i - 1 : i, x < w - 1 ? i + 1 : i, y > 0 ? i - w : i, y < h - 1 ? i + w : i};
                for (int n : near) {
                    if (before[n] != 0 && !glow[n]) {
                        rgba[i] = Palette.rgba(Palette.mix(before[n] >>> 8, Palette.INK[0], 0.82f), 255);
                    }
                }
            }
        }
    }
}
