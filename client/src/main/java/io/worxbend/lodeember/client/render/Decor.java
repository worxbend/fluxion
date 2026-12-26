package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.sprite.TileNoise;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;

/**
 * Small life on natural rock: roots, chains, frost, grass, glowing caps. It only depends on the cells it hangs from or
 * stands on, so it goes when they are dug away. Never drawn over cells, never touches the simulation.
 */
final class Decor {
    private static final int W = WorldPainter.W;
    private static final int H = WorldPainter.H;
    /** Longest thing that hangs. */
    private static final int LONGEST = 44;
    /** Longest crystal on an open vein. */
    private static final int CRYSTAL = 17;

    private CellWorld world;
    private int[] pixels;
    private int left;
    private int top;

    void paint(CellWorld cells, WorldPainter.Scene s, int[] into, int[] surface, boolean still) {
        world = cells;
        pixels = into;
        left = s.left();
        top = s.top();
        for (int y = Math.max(1, top - LONGEST); y < Math.min(world.h - 1, top + H + CRYSTAL); y++) {
            int tier = BiomeLook.tierAt(s.groundY(), y);
            int row = world.idx(0, y);
            for (int x = Math.max(4, left - CRYSTAL); x < Math.min(world.w - 4, left + W + CRYSTAL); x++) {
                int here = world.cells[row + x] & 255;
                // Only the edge of the rock carries anything; that is a few px of many.
                if (here == 0) {
                    continue;
                }
                boolean below = world.cells[row + x + world.stride] == 0;
                boolean above = world.cells[row + x - world.stride] == 0;
                if (!below && !above) {
                    continue;
                }
                boolean gem = here == Mat.EMBER || here == Mat.RIMEGLASS || here == Mat.BLASTSPAR;
                if (!gem && !natural(here)) {
                    continue;
                }
                int luck = TileNoise.hash(x, y, 501);
                if (gem) {
                    if (luck % 1000 < 110) {
                        crystals(x, y, above, here, luck / 1000);
                    }
                    continue;
                }
                if (below) {
                    hang(x, y + 1, tier, here, luck, still ? 0 : s.tick());
                }
                if (y > top - 2 && above) {
                    grow(x, y - 1, y <= surface[x] + 3 ? 0 : tier, here, luck / 7);
                }
            }
        }
    }

    private static boolean natural(int m) {
        return m >= Mat.LOAM && m <= Mat.ICE && m != Mat.SAND && m != Mat.GRAVEL;
    }

    private void hang(int x, int y, int tier, int rock, int luck, long tick) {
        int pick = luck % 1000;
        int size = luck / 1000 % 100;
        switch (tier) {
            case 0, 1 -> {
                // Little grows in the Dust Galleries, the only sandstone up here.
                if (pick < (rock == Mat.SANDSTONE ? 12 : 55)) {
                    vine(x, y, 5 + size * size / 330, pick % 3 == 0 ? Palette.TIMBER : Palette.MOSS, tick, pick % 7 == 0);
                }
            }
            case 2 -> {
                if (pick < 14) {
                    chain(x, y, 8 + size / 3);
                } else if (pick < 30) {
                    vine(x, y, 3 + size / 12, Palette.CHITIN, 0, false);
                }
            }
            case 3 -> {
                if (pick < 90 && rock != Mat.QUARTZ) {
                    icicle(x, y, 2 + size / 14);
                }
            }
            default -> {
                if (pick < 30) {
                    vine(x, y, 3 + size / 9, Palette.BASALT, 0, false);
                }
            }
        }
    }

    /** A shard that grows out of a vein into the open, away from the rock. */
    private void crystals(int x, int y, boolean up, int vein, int luck) {
        int[] ramp = vein == Mat.EMBER ? Palette.EMBER : vein == Mat.RIMEGLASS ? Palette.ICE : Palette.BLAST;
        int glow = vein == Mat.EMBER ? 225 : vein == Mat.RIMEGLASS ? 120 : 90;
        int length = 5 + luck % (CRYSTAL - 5);
        float half = 0.9f + length * 0.12f;
        double lean = (luck / 100 % 100 / 100.0 - 0.5) * 1.5;
        double dirX = Math.sin(lean);
        double dirY = Math.cos(lean) * (up ? -1 : 1);
        int last = ramp.length - 1;
        for (int j = -length; j <= length; j++) {
            for (int i = -length; i <= length; i++) {
                double along = i * dirX + j * dirY;
                double across = i * dirY - j * dirX;
                // Straight sides and a point.
                double room = along > length * 0.62 ? half * (length - along) / (length * 0.38) : half * (0.8 + 0.3 * along / length);
                if (along < 0 || along > length || Math.abs(across) > room) {
                    continue;
                }
                double side = across * (up ? 1 : -1);
                int level = side > half * 0.3 ? last - 1 : side > -half * 0.35 ? last - 2 : last - 4;
                if (Math.abs(side - half * 0.3) < 0.5) {
                    level = last;
                }
                put(x + i, y + j, ramp[Math.max(1, along < 2 ? level - 1 : level)], (int) (glow * (0.5 + 0.5 * along / length)));
            }
        }
    }

    private void vine(int x, int y, int length, int[] ramp, long tick, boolean lit) {
        float phase = x * 1.7f;
        for (int k = 0; k < length; k++) {
            // The free end sways a little.
            double sway = Math.sin(k * 0.22 + phase) * 1.4 + (tick == 0 ? 0 : Math.sin(tick * 0.018 + phase) * k * 0.03);
            int at = x + (int) Math.round(sway);
            if (k == 0) {
                at = x;
            }
            if (!put(at, y + k, Palette.at(ramp, 3.4f - k * 0.05f), 0) && k > 2) {
                return;
            }
            if (ramp == Palette.MOSS && k % 4 == 1) {
                put(at + (k % 8 == 1 ? 1 : -1), y + k, Palette.MOSS[4], 0);
            }
            if (k == length - 1 && lit && length > 9) {
                put(at, y + k + 1, Palette.FUNGUS[5], 220);
            }
        }
    }

    private void chain(int x, int y, int length) {
        for (int k = 0; k < length; k++) {
            if (k % 3 != 2 && !put(x, y + k, Palette.STEEL[k % 3 == 0 ? 3 : 2], 0)) {
                return;
            }
        }
        for (int i = -1; i <= 1; i++) {
            put(x + i, y + length, Palette.STEEL[2], 0);
        }
    }

    private void icicle(int x, int y, int length) {
        for (int k = 0; k < length; k++) {
            put(x, y + k, Palette.ICE[k == length - 1 ? 6 : 4], 0);
            if (k < length / 2) {
                put(x + 1, y + k, Palette.ICE[3], 0);
                put(x - 1, y + k, Palette.ICE[5], 0);
            }
        }
    }

    private void grow(int x, int y, int tier, int rock, int luck) {
        int pick = Math.floorMod(luck, 1000);
        boolean earth = rock == Mat.LOAM || rock == Mat.STONE || rock == Mat.MOSS || rock == Mat.CLAY;
        switch (tier) {
            case 0 -> {
                if (earth && pick < 620) {
                    blade(x, y, 1 + pick % 4 / 2 + (pick < 60 ? 2 : 0), Palette.MOSS, pick < 12 ? Palette.EMBER[5] : 0);
                }
            }
            case 1 -> {
                if (earth && pick < 300) {
                    blade(x, y, 1 + (pick < 60 ? 1 : 0), Palette.MOSS, 0);
                } else if (pick > 986) {
                    cap(x, y);
                }
            }
            case 3 -> {
                if (pick < 160) {
                    blade(x, y, 1 + (pick < 30 ? 2 : 0), Palette.ICE, 0);
                }
            }
            case 4 -> {
                if (pick < 25) {
                    put(x, y, Palette.EMBER[4], 230);
                    put(x, y - 1, Palette.EMBER[3], 160);
                }
            }
            default -> {
                if (pick < 60) {
                    put(x, y, Palette.at(Palette.OCHRE, 2 + pick % 3), 0);
                }
            }
        }
    }

    private void blade(int x, int y, int height, int[] ramp, int flower) {
        for (int k = 0; k < height; k++) {
            put(x, y - k, ramp[Math.min(ramp.length - 1, 3 + k)], 0);
        }
        if (flower != 0) {
            put(x, y - height, flower, 90);
        }
    }

    /** A thumbnail of a glow cap; the real, edible ones are props. */
    private void cap(int x, int y) {
        put(x, y, Palette.BONE[2], 0);
        put(x, y - 1, Palette.BONE[3], 0);
        for (int i = -1; i <= 1; i++) {
            put(x + i, y - 2, Palette.FUNGUS[4], 170);
        }
        put(x, y - 3, Palette.FUNGUS[5], 200);
    }

    /** False if the spot is taken by a cell. Off-screen spots count as free. */
    private boolean put(int wx, int wy, int rgb, int glow) {
        if (world.get(wx, wy) != 0) {
            return false;
        }
        int x = wx - left;
        int y = wy - top;
        if (x >= 0 && y >= 0 && x < W && y < H) {
            pixels[y * W + x] = Palette.rgba(rgb, glow);
        }
        return true;
    }
}
