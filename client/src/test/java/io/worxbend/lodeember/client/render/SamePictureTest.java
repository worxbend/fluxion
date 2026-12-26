package io.worxbend.lodeember.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * Work on speed must not change a single px. The hash was first taken before the painter was made faster, and
 * anew when sandstone became quieter. If the art changes on purpose, look at the pictures and put in the new numbers.
 */
class SamePictureTest {
    /** Tiles, colours and test caves the pictures were made of. */
    private static final int ART = -1688180399;
    private static final int PICTURES = -2092134340;

    /** Things the caves do not have: falling and burning liquids, gases, lit and wet blastspar, half dug rock. */
    private static void litter(CellWorld world, int top) {
        int[] what = {Mat.WATER, Mat.OIL, Mat.ACID, Mat.LAVA, Mat.ICHOR, Mat.CRYO, Mat.MOLTEN_GOLD, Mat.SMOKE, Mat.STEAM, Mat.METHANE, Mat.FIRE,
            Mat.SAND, Mat.GRAVEL, Mat.BLASTSPAR, Mat.RIMEGLASS, Mat.EMBER, Mat.EMBER_QUENCHED, Mat.BASALT, Mat.IRON, Mat.GOLD, Mat.COAL,
            Mat.QUARTZ, Mat.BUILT_METAL};
        for (int n = 0; n < 160; n++) {
            int m = what[n % what.length];
            int x0 = Cavern.X - 20 + n * 137 % 520;
            int y0 = top - 30 + n * 71 % 320;
            for (int y = y0; y < y0 + 5 + n % 9; y++) {
                for (int x = x0; x < x0 + 6 + n % 11; x++) {
                    int c = CellWorld.fresh(m, x * 5 + y * 3 & 15);
                    c = Cell.withAux(c, n * 29 + x & 255);
                    if (m == Mat.BLASTSPAR) {
                        c = Cell.withTimer(c, n % 3 * 100);
                    }
                    if (n % 7 == 0) {
                        c |= Cell.BURNING;
                    }
                    world.set(x, y, c);
                }
            }
        }
    }

    @Test
    void everyPixelIsAsBefore() {
        MaterialTiles tiles = MaterialTiles.get();
        int art = Arrays.deepHashCode(tiles.tile) * 31 + Arrays.hashCode(tiles.color) + Arrays.hashCode(tiles.glow) + Arrays.hashCode(tiles.shine);
        int pictures = 7;
        for (int tier = 0; tier <= 4; tier++) {
            Cavern cave = new Cavern(tier);
            CellWorld world = cave.generate(RunSpec.first(1), _ -> { }).world();
            litter(world, cave.y());
            art = art * 31 + Arrays.hashCode(world.cells);
            LightGrid grid = new LightGrid();
            Lamp lamp = new Lamp();
            WorldPainter painter = new WorldPainter();
            Settings settings = new Settings();
            int[][] views = {{Cavern.X, cave.y()}, {Cavern.X + 33, cave.y() + 41}, {0, cave.groundY() - 200}, {world.w - 480, world.h - 270}};
            for (int v = 0; v < views.length; v++) {
                settings.outlineOre = v == 1;
                settings.reduceMotion = v == 2;
                settings.reduceFlashes = v == 3;
                int left = views[v][0];
                int top = Math.max(0, views[v][1]);
                grid.read(world, left, top);
                grid.source(left + 200, top + 130, 0xffe0b0, 1);
                grid.source(left + 90, top + 60, 0x40a0ff, 0.7f);
                grid.flow(v == 2 ? 2 : 4);
                painter.paint(world, grid, new WorldPainter.Scene(left, top, cave.groundY(), 997 + 50 * v, v, v == 1, v != 0, left + 240, top + 135),
                        settings);
                pictures = pictures * 31 + Arrays.hashCode(painter.pixels);
                pictures = pictures * 31 + Arrays.hashCode(painter.mask);
                pictures = pictures * 31 + Arrays.hashCode(grid.light);
                lamp.shine(world, left + 180 + 0.3f * v, top + 126 + 0.7f * v, v);
                pictures = pictures * 31 + Arrays.hashCode(lamp.through);
            }
        }
        assumeTrue(art == ART, "the tiles or caves were changed on purpose: art " + art + ", pictures " + pictures);
        assertEquals(PICTURES, pictures);
    }
}
