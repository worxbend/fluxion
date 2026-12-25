package io.worxbend.lodeember.client.sprite;

/**
 * Value noise that repeats after {@code w} x {@code h} px, so baked tiles have no seam. Feature sizes are given in px and
 * rounded to the nearest size that divides the period. Slow: for baking only.
 */
public final class TileNoise {
    private final int w;
    private final int h;

    public TileNoise(int w, int h) {
        this.w = w;
        this.h = h;
    }

    public static int hash(int x, int y, int seed) {
        int n = x * 374761393 + y * 668265263 + seed * 1274126177;
        n = (n ^ n >>> 13) * 1274126177;
        return (n ^ n >>> 16) & 0x7fffffff;
    }

    /** 0 to 1, no repetition. */
    public static float at(int x, int y, int seed) {
        return hash(x, y, seed) % 10007 / 10007f;
    }

    /** Per-pixel grain in clumps of {@code size} px, centred on 0. */
    public float grain(int x, int y, int size, int seed) {
        return at(Math.floorMod(x, w) / size, Math.floorMod(y, h) / size, seed) - 0.5f;
    }

    /** Steps along x of about {@code size} px that fit the period. */
    public int columns(float size) {
        return Math.max(1, Math.round(w / size));
    }

    public int rows(float size) {
        return Math.max(1, Math.round(h / size));
    }

    /** Smooth noise, 0 to 1, with {@code nx} by {@code ny} features per period. */
    private float value(float x, float y, int nx, int ny, int seed) {
        float fx = x / w * nx;
        float fy = y / h * ny;
        int cx = (int) Math.floor(fx);
        int cy = (int) Math.floor(fy);
        float u = fx - cx;
        float v = fy - cy;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        int x0 = Math.floorMod(cx, nx);
        int x1 = Math.floorMod(cx + 1, nx);
        int y0 = Math.floorMod(cy, ny);
        int y1 = Math.floorMod(cy + 1, ny);
        float a = at(x0, y0, seed);
        float b = at(x1, y0, seed);
        float c = at(x0, y1, seed);
        float d = at(x1, y1, seed);
        return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
    }

    /** One octave, 0 to 1. */
    public float smooth(float x, float y, float sizeX, float sizeY, int seed) {
        return value(x, y, columns(sizeX), rows(sizeY), seed);
    }

    /** Three octaves, 0 to 1 and mostly near 0.5. */
    public float fractal(float x, float y, float sizeX, float sizeY, int seed) {
        int nx = columns(sizeX);
        int ny = rows(sizeY);
        return (value(x, y, nx, ny, seed) * 4 + value(x, y, nx * 2, ny * 2, seed + 1) * 2
                + value(x, y, nx * 4, ny * 4, seed + 2)) / 7;
    }

    /** {@link #fractal} centred on 0. */
    public float centred(float x, float y, float sizeX, float sizeY, int seed) {
        return fractal(x, y, sizeX, sizeY, seed) - 0.5f;
    }

    /** Rounded stones with dark seams, lit from the upper left. Returns a ramp level around 2.6. */
    public float boulder(int x, int y, float sizeX, float sizeY, int seed) {
        int nx = columns(sizeX);
        int ny = rows(sizeY) + (rows(sizeY) & 1);
        float cw = (float) w / nx;
        float ch = (float) h / ny;
        float fx = x + centred(x, y, 7, 7, seed + 9) * 7;
        float fy = y + centred(x, y, 7, 7, seed + 19) * 7;
        int cx = (int) Math.floor(fx / cw);
        int cy = (int) Math.floor(fy / ch);
        float nearest = Float.MAX_VALUE;
        float second = Float.MAX_VALUE;
        float bx = 0;
        float by = 0;
        float tone = 0;
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                int col = cx + i;
                int row = cy + j;
                int c = Math.floorMod(col, nx);
                int r = Math.floorMod(row, ny);
                float px = (col + 0.15f + 0.7f * at(c, r, seed)) * cw + (row & 1) * cw / 2;
                float py = (row + 0.15f + 0.7f * at(c, r, seed + 5)) * ch;
                float dx = (fx - px) / cw;
                float dy = (fy - py) / ch;
                float d = dx * dx + dy * dy;
                if (d < nearest) {
                    second = nearest;
                    nearest = d;
                    bx = dx;
                    by = dy;
                    tone = at(c, r, seed + 7);
                } else if (d < second) {
                    second = d;
                }
            }
        }
        float seam = (float) (Math.sqrt(second) - Math.sqrt(nearest));
        float v = 2.6f + (tone - 0.5f) * 1.1f - (bx * 0.9f + by * 1.7f);
        if (seam < 0.09f) {
            v = 0.6f;
        } else if (seam < 0.18f) {
            v -= 0.7f;
        }
        return v + centred(x, y, 3, 2, seed + 30) * 1.6f + grain(x, y, 1, seed + 40) * 0.8f;
    }
}
