package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.render.MaterialColors;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.util.Rng;

/** A small cut through a biome for the contract cards: its rock, its ores and what lies at the bottom of its caves. */
final class BiomeStrip {
    private BiomeStrip() {}

    /** @param ore material the contract is about, always shown, or 0 */
    static Texture bake(BiomeDef biome, int w, int h, int ore, long seed) {
        MaterialColors colors = new MaterialColors();
        Pixmap p = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        p.setBlending(Pixmap.Blending.None);
        int[][] mats = new int[h][w];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                mats[y][x] = material(biome, x, y, w, h, ore, seed);
            }
        }
        int deep = switch (biome.tier()) {
            case 1 -> Palette.mix(Palette.FUNGUS[0], Palette.SLATE[1], 0.5f);
            case 2 -> Palette.OCHRE[0];
            case 3 -> Palette.ICE[0];
            default -> Palette.EMBER[0];
        };
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int mat = mats[y][x];
                int rgb = Palette.mix(deep, Palette.INK[0], 0.3f * y / h);
                if (mat != Mat.AIR) {
                    boolean top = y > 0 && mats[y - 1][x] == Mat.AIR;
                    boolean left = x > 0 && mats[y][x - 1] == Mat.AIR;
                    boolean bottom = y + 1 < h && mats[y + 1][x] == Mat.AIR;
                    float level = (noise(x / 5.0, y / 4.0, seed) - 0.5f) * 2.6f + (top ? 1.6f : left ? 0.7f : 0) - (bottom ? 0.9f : 0);
                    rgb = colors.of(mat, (int) (Rng.mix(y * 1024L + x) >>> 60), level);
                }
                p.drawPixel(x, y, Palette.rgba(rgb, 255));
            }
        }
        Texture t = new Texture(p);
        p.dispose();
        return t;
    }

    private static int material(BiomeDef biome, int x, int y, int w, int h, int ore, long seed) {
        double cave = noise(x / 22.0, y / 9.0, seed ^ 77);
        double middle = 1 - Math.abs(y - h * 0.5) / (h * 0.5);
        if (cave * 0.6 + middle * 0.55 > 0.68) {
            boolean wet = y > h * 0.66;
            return !wet ? Mat.AIR : biome.tier() == 4 ? Mat.LAVA : biome.tier() == 2 ? Mat.OIL : Mat.WATER;
        }
        int pick = (int) (noise(x / 9.0, y / 7.0, seed ^ 5) * biome.veins().size() * 0.999);
        int mat = biome.veins().get(pick).mat();
        // Two veins: the one the contract wants, and whatever else grows here.
        if (blob(x, y, w * 0.22, h * 0.2) || blob(x, y, w * 0.8, h * 0.82)) {
            return ore != 0 ? ore : mat;
        }
        if (blob(x, y, w * 0.6, h * 0.12) || blob(x, y, w * 0.1, h * 0.88)) {
            return mat;
        }
        return biome.host()[noise(x / 16.0, y / 8.0, seed ^ 9) < 0.55 ? 0 : 1];
    }

    private static boolean blob(int x, int y, double cx, double cy) {
        double dx = (x - cx) / 9;
        double dy = (y - cy) / 4;
        return dx * dx + dy * dy + ((Rng.mix(y / 2 * 512L + x / 2) & 255) / 255.0 - 0.5) * 0.9 < 0.8;
    }

    /** Smooth value noise, 0 to 1. */
    static float noise(double x, double y, long seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        double a = corner(x0, y0, seed) * (1 - fx) + corner(x0 + 1, y0, seed) * fx;
        double b = corner(x0, y0 + 1, seed) * (1 - fx) + corner(x0 + 1, y0 + 1, seed) * fx;
        return (float) (a * (1 - fy) + b * fy);
    }

    private static double corner(int x, int y, long seed) {
        return (Rng.mix(seed ^ x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL) >>> 40) / (double) (1 << 24);
    }
}
