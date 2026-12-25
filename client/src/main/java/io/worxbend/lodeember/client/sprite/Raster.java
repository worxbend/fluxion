package io.worxbend.lodeember.client.sprite;

import io.worxbend.lodeember.client.gfx.Palette;

/** A small picture drawn by code: rectangles, bricks, roofs, crystals. Light always comes from the upper left. No GL. */
final class Raster {
    final int w;
    final int h;
    /** 0xRRGGBBAA, 0 where empty. */
    final int[] rgba;
    /** Pixels that light up in the dark. */
    final boolean[] glow;

    Raster(int w, int h) {
        this.w = w;
        this.h = h;
        rgba = new int[w * h];
        glow = new boolean[w * h];
    }

    static Raster of(GridSprite s) {
        Raster r = new Raster(s.w, s.h);
        r.stamp(s, 0, 0);
        return r;
    }

    private void set(int x, int y, int rgb, boolean lit) {
        if (x >= 0 && y >= 0 && x < w && y < h) {
            rgba[y * w + x] = Palette.rgba(rgb, 255);
            glow[y * w + x] = lit;
        }
    }

    void px(int x, int y, int rgb) {
        set(x, y, rgb, false);
    }

    void lit(int x, int y, int rgb) {
        set(x, y, rgb, true);
    }

    void clear(int x, int y) {
        if (x >= 0 && y >= 0 && x < w && y < h) {
            rgba[y * w + x] = 0;
            glow[y * w + x] = false;
        }
    }

    boolean filled(int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && rgba[y * w + x] != 0;
    }

    void stamp(GridSprite s, int x, int y) {
        copy(s.rgba, s.glow, s.w, s.h, x, y);
    }

    void stamp(Raster s, int x, int y) {
        copy(s.rgba, s.glow, s.w, s.h, x, y);
    }

    private void copy(int[] from, boolean[] lit, int fw, int fh, int x, int y) {
        for (int j = 0; j < fh; j++) {
            for (int i = 0; i < fw; i++) {
                if (from[j * fw + i] != 0) {
                    set(x + i, y + j, from[j * fw + i] >>> 8, lit[j * fw + i]);
                }
            }
        }
    }

    Raster flipped() {
        Raster out = new Raster(w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.rgba[y * w + w - 1 - x] = rgba[y * w + x];
                out.glow[y * w + w - 1 - x] = glow[y * w + x];
            }
        }
        return out;
    }

    /** Turned clockwise about its middle, nearest pixel. */
    Raster turned(double degrees) {
        int size = (int) Math.ceil(Math.hypot(w, h));
        Raster out = new Raster(size, size);
        double c = Math.cos(Math.toRadians(degrees));
        double s = Math.sin(Math.toRadians(degrees));
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = x + 0.5 - size / 2.0;
                double dy = y + 0.5 - size / 2.0;
                int u = (int) Math.floor(dx * c + dy * s + w / 2.0);
                int v = (int) Math.floor(-dx * s + dy * c + h / 2.0);
                if (filled(u, v)) {
                    out.set(x, y, rgba[v * w + u] >>> 8, glow[v * w + u]);
                }
            }
        }
        return out;
    }

    /** The smallest raster that holds every filled pixel. */
    Raster trimmed() {
        int x0 = w;
        int y0 = h;
        int x1 = -1;
        int y1 = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (filled(x, y)) {
                    x0 = Math.min(x0, x);
                    x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y);
                    y1 = Math.max(y1, y);
                }
            }
        }
        if (x1 < 0) {
            return new Raster(1, 1);
        }
        Raster out = new Raster(x1 - x0 + 1, y1 - y0 + 1);
        out.stamp(this, -x0, -y0);
        return out;
    }

    /** Dark line around everything that does not glow. */
    void outline() {
        boolean[] before = new boolean[w * h];
        for (int i = 0; i < before.length; i++) {
            before[i] = rgba[i] != 0;
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (before[i]) {
                    continue;
                }
                int from = -1;
                if (x > 0 && before[i - 1]) {
                    from = i - 1;
                } else if (x < w - 1 && before[i + 1]) {
                    from = i + 1;
                } else if (y > 0 && before[i - w]) {
                    from = i - w;
                } else if (y < h - 1 && before[i + w]) {
                    from = i + w;
                }
                if (from >= 0 && !glow[from]) {
                    set(x, y, Palette.mix(rgba[from] >>> 8, Palette.INK[0], 0.82f), false);
                }
            }
        }
    }

    // ---- parts

    /** A bevelled block. */
    void rect(int x, int y, int width, int height, int[] ramp, float level, boolean grain) {
        TileNoise n = new TileNoise(256, 256);
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                float v = level + (j == 0 ? 1.4f : j == height - 1 ? -1.3f : 0) + (i == 0 ? 0.6f : i == width - 1 ? -0.9f : 0)
                        + (0.5f - (float) j / height) * 0.8f;
                if (grain) {
                    v += (n.smooth(x + i, (y + j) * 1.3f, 6, 1.2f, 7) - 0.5f) * 2;
                }
                px(x + i, y + j, Palette.at(ramp, v));
            }
        }
    }

    void brick(int x, int y, int width, int height, int[] ramp) {
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                int row = j / 5;
                int shifted = i + (row & 1) * 4;
                boolean mortar = j % 5 == 4 || shifted % 8 == 7;
                float v = mortar ? 0.8f : 3 + (TileNoise.at(shifted / 8, row, 3) - 0.5f) * 1.4f + (j % 5 == 0 ? 0.9f : 0)
                        + (i < 1 ? 0.6f : i > width - 3 ? -1 : 0) + (TileNoise.at(x + i, y + j, 2) - 0.5f) * 0.6f;
                px(x + i, y + j, Palette.at(ramp, v));
            }
        }
    }

    /** Upright planks. */
    void planks(int x, int y, int width, int height, int[] ramp, float level) {
        TileNoise n = new TileNoise(256, 256);
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                float v = i % 5 == 4 ? level - 1.8f : level + (TileNoise.at((x + i) / 5, 0, 9) - 0.5f)
                        + (n.smooth(x + i, (y + j) * 0.4f, 1, 3, 5) - 0.5f) * 1.4f + (i % 5 == 0 ? 0.5f : 0);
                px(x + i, y + j, Palette.at(ramp, j == 0 ? v + 0.8f : v));
            }
        }
    }

    /** A hipped roof, its ridge at {@code y}. */
    void roof(int centre, int y, int half, int height, int[] ramp) {
        for (int j = 0; j < height; j++) {
            int k = half * (j + 2) / (height + 1);
            for (int i = -k; i <= k; i++) {
                float v = 3.4f - i / (float) half * 1.2f + (j % 4 == 0 ? 1 : j % 4 == 3 ? -1.3f : 0)
                        + (TileNoise.at((i + half) / 3, j / 4, 5) - 0.5f) * 1.2f;
                px(centre + i, y + j, Palette.at(ramp, Math.abs(i) == k ? Math.min(5, ramp.length - 1) : v));
            }
        }
        for (int i = -half - 1; i <= half + 1; i++) {
            px(centre + i, y + height, Palette.INK[0]);
        }
    }

    void window(int x, int y, int width, int height, int[] ramp) {
        for (int j = -1; j <= height; j++) {
            for (int i = -1; i <= width; i++) {
                px(x + i, y + j, Palette.INK[0]);
            }
        }
        for (int j = 0; j < height; j++) {
            for (int i = 0; i < width; i++) {
                if (i != width / 2) {
                    lit(x + i, y + j, ramp[j < height / 3 ? ramp.length - 2 : j < height * 2 / 3 ? ramp.length - 3 : ramp.length - 4]);
                }
            }
        }
    }

    /** A shaded ball. */
    void ball(float cx, float cy, float rx, float ry, int[] ramp, float level) {
        for (int y = (int) (cy - ry); y <= cy + ry; y++) {
            for (int x = (int) (cx - rx); x <= cx + rx; x++) {
                float dx = (x + 0.5f - cx) / rx;
                float dy = (y + 0.5f - cy) / ry;
                if (dx * dx + dy * dy < 1) {
                    px(x, y, Palette.at(ramp, level - (dx * 0.9f + dy * 1.6f)));
                }
            }
        }
    }

    void ring(float cx, float cy, float inner, float outer, int[] ramp, float level) {
        for (int y = (int) (cy - outer); y <= cy + outer; y++) {
            for (int x = (int) (cx - outer); x <= cx + outer; x++) {
                double d = Math.hypot(x + 0.5 - cx, y + 0.5 - cy);
                if (d >= inner && d < outer) {
                    px(x, y, Palette.at(ramp, (float) (level - (x - cx + y - cy) / outer * 1.2 + (d > outer - 1 ? 0.6 : d < inner + 1 ? -0.8 : 0))));
                }
            }
        }
    }

    void line(double x0, double y0, double x1, double y1, int rgb, boolean lit) {
        int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            set((int) Math.round(x0 + (x1 - x0) * t), (int) Math.round(y0 + (y1 - y0) * t), rgb, lit);
        }
    }

    /** A crystal: three flat facets and one bright edge. */
    void shard(int baseX, int baseY, double angle, int length, double width, int[] ramp, boolean lit) {
        double c = Math.cos(angle);
        double s = Math.sin(angle);
        for (int y = baseY - length - 4; y <= baseY + length + 4; y++) {
            for (int x = baseX - length - 4; x <= baseX + length + 4; x++) {
                double u = (x - baseX) * c + (y - baseY) * s;
                double v = -(x - baseX) * s + (y - baseY) * c;
                double half = u > length - width * 1.4 ? (length - u) / 1.4 : width * (0.72 + 0.28 * u / length);
                if (u < -2 || u > length || Math.abs(v) > half) {
                    continue;
                }
                int level = Math.abs(v + half * 0.25) < 0.5 ? ramp.length - 1 : v < -half * 0.25 ? ramp.length - 2
                        : v < half * 0.35 ? ramp.length - 3 : ramp.length - 5;
                set(x, y, ramp[Math.max(1, u < 3 ? level - 1 : level)], lit);
            }
        }
    }

    /** Fire in a round mouth: hot at the bottom, licking upwards. */
    void furnace(int cx, int floor, float radius, int[] rim, int frame) {
        TileNoise n = new TileNoise(256, 256);
        int r = Math.round(radius) + 3;
        for (int j = -r - 3; j < 0; j++) {
            for (int i = -r; i <= r; i++) {
                double d = Math.hypot(i, Math.min(0, j + 4) * 1.1);
                if (d < radius) {
                    float v = 6.4f - (float) d * 0.25f + j * 0.22f + (n.fractal(cx + i, floor + j + frame * 7, 4, 5, 3) - 0.5f) * 5;
                    lit(cx + i, floor + j, Palette.at(Palette.EMBER, Math.max(2, v)));
                } else if (d < radius + 2.5f) {
                    px(cx + i, floor + j, Palette.at(rim, 3.4f - (i + j) * 0.09f));
                }
            }
        }
    }
}
