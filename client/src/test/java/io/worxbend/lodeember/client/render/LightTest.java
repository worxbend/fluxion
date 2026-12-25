package io.worxbend.lodeember.client.render;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;

/** Light grid, headlamp and explored memory, all without a window. */
class LightTest {
    private static CellWorld room(boolean wall) {
        CellWorld world = new CellWorld(1024, 512);
        for (int y = 0; y < world.h; y++) {
            for (int x = 0; x < world.w; x++) {
                boolean open = x > 300 && x < 500 && y > 200 && y < 260 && !(wall && x > 398 && x < 412);
                if (!open) {
                    world.put(x, y, Mat.STONE);
                }
            }
        }
        return world;
    }

    private static LightGrid lit(CellWorld world, int left, int top) {
        LightGrid grid = new LightGrid();
        grid.read(world, left, top);
        grid.source(350, 230, 0xffffff, 1);
        grid.flow(4);
        return grid;
    }

    @Test
    void lightFadesWithDistanceAndFasterInRock() {
        LightGrid grid = lit(room(false), 200, 100);
        assertTrue(grid.at(350, 230) > grid.at(390, 230));
        assertTrue(grid.at(390, 230) > grid.at(450, 230));
        assertTrue(grid.at(450, 230) > 0.1f, "crosses a hall");
        assertTrue(grid.at(350, 290) < 0.3f * grid.at(410, 230), "dies in the rock");
    }

    @Test
    void wallsCastShade() {
        assertTrue(lit(room(true), 200, 100).at(430, 230) < 0.6f * lit(room(false), 200, 100).at(430, 230));
    }

    /** The grid is fixed to the world, so a moving camera must not change what a spot looks like. */
    @Test
    void lightDoesNotCrawlWithTheCamera() {
        CellWorld world = room(true);
        assertEquals(lit(world, 200, 100).at(430, 230), lit(world, 217, 91).at(430, 230), 0.004f);
    }

    @Test
    void glowingCellsAreSources() {
        CellWorld world = room(false);
        for (int x = 400; x < 420; x++) {
            world.put(x, 259, Mat.LAVA);
        }
        LightGrid grid = new LightGrid();
        grid.read(world, 200, 100);
        grid.flow(4);
        assertTrue(grid.at(410, 250) > 0.5f);
        assertTrue(grid.at(310, 210) < grid.at(410, 250));
    }

    @Test
    void edgesOfTheWorldAreSafe() {
        CellWorld world = room(false);
        for (int[] corner : new int[][] {{0, 0}, {world.w - 480, 0}, {0, world.h - 270}, {world.w - 480, world.h - 270}}) {
            LightGrid grid = lit(world, corner[0], corner[1]);
            for (float v : grid.light) {
                assertTrue(v >= 0 && v <= 1.01f);
            }
        }
    }

    @Test
    void theLampShinesForwardAndStopsAtRock() {
        Lamp lamp = new Lamp();
        lamp.shine(room(false), 350, 230, 0);
        assertTrue(lamp.at(440, 230) > 2 * lamp.at(310, 230) * Math.exp(-0.5), "a cone ahead");
        assertTrue(lamp.at(440, 230) > lamp.at(440, 290) * 5, "rock below stays dark");
        assertEquals(0, lamp.at(350 + Lamp.REACH + 1, 230));
        Lamp blocked = new Lamp();
        blocked.shine(room(true), 350, 230, 0);
        assertTrue(blocked.at(440, 230) < 0.5f * lamp.at(440, 230));
        Lamp back = new Lamp();
        back.shine(room(false), 450, 230, (float) Math.PI);
        assertTrue(back.at(360, 230) > 0.3f, "also across the seam of the angle");
    }

    @Test
    void whatWasSeenStaysKnown() {
        Explored known = new Explored(new CellWorld(1024, 512));
        assertFalse(known.seen(403, 201));
        known.lit(100, 50);
        assertTrue(known.seen(403, 201));
        assertFalse(known.seen(404, 201));
        for (int i = 0; i < 100; i++) {
            known.lit(100, 50);
        }
        assertEquals(255, known.level(100, 50));
        known.lit(-1, 9999);
        assertEquals(0, known.level(-1, 9999));
    }

    @Test
    void theSkyEndsAtTheGroundAndNotInTheShaft() {
        CellWorld world = new CellWorld(1024, 512);
        for (int y = 300; y < world.h; y++) {
            for (int x = 0; x < world.w; x++) {
                if (x < 500 || x > 530) {
                    world.put(x, y, Mat.STONE);
                }
            }
        }
        int[] line = SurfaceLine.of(world, 300);
        int[] flat = new int[line.length];
        java.util.Arrays.fill(flat, 300);
        assertArrayEquals(flat, line);
    }
}
