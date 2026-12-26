package io.worxbend.lodeember.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PaintingTest {
    private static WorldPainter.Scene scene(int left, int top, int ground, boolean eye) {
        return new WorldPainter.Scene(left, top, ground, 100, 0, false, eye, left + 240, top + 135);
    }

    private static WorldPainter paint(CellWorld world, WorldPainter.Scene s, Settings settings) {
        LightGrid grid = new LightGrid();
        grid.read(world, s.left(), s.top());
        WorldPainter painter = new WorldPainter();
        painter.paint(world, grid, s, settings);
        return painter;
    }

    /** Across the edge of a tile the picture changes no more than elsewhere. */
    @Test
    void materialTilesHaveNoSeam() {
        MaterialTiles tiles = MaterialTiles.get();
        int size = MaterialTiles.SIZE;
        for (int m = 1; m < Materials.count(); m++) {
            short[] t = tiles.tile[m];
            // How much each row and column differs from the one before it; line 0 is the seam.
            long[] down = new long[size];
            long[] across = new long[size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int here = t[y * size + x] & 255;
                    across[x] += Math.abs(here - (t[y * size + (x + size - 1) % size] & 255));
                    down[y] += Math.abs(here - (t[(y + size - 1) % size * size + x] & 255));
                }
            }
            assertTrue(across[0] <= 1.15 * Arrays.stream(across).skip(1).max().orElseThrow() + 200, Materials.id(m) + " left and right");
            assertTrue(down[0] <= 1.15 * Arrays.stream(down).skip(1).max().orElseThrow() + 200, Materials.id(m) + " top and bottom");
        }
    }

    @Test
    void paintingNeverTouchesTheWorldAndRepeats() {
        Cavern cave = new Cavern(0);
        CellWorld world = cave.generate(RunSpec.first(1), _ -> {}).world();
        int before = Arrays.hashCode(world.cells);
        WorldPainter.Scene s = scene(Cavern.X, cave.y(), cave.groundY(), false);
        int[] a = paint(world, s, new Settings()).pixels.clone();
        int[] b = paint(world, s, new Settings()).pixels;
        assertTrue(Arrays.equals(a, b));
        assertEquals(before, Arrays.hashCode(world.cells));
    }

    @Test
    void theWholeWorldCanBeShown() {
        Cavern cave = new Cavern(4);
        CellWorld world = cave.generate(RunSpec.first(1), _ -> {}).world();
        for (int[] at : new int[][] {{0, 0}, {world.w - 480, 0}, {0, world.h - 270}, {world.w - 480, world.h - 270}, {100, 250}}) {
            int[] px = paint(world, scene(at[0], at[1], cave.groundY(), true), new Settings()).pixels;
            assertTrue(Arrays.stream(px).distinct().count() > 3);
        }
    }

    @Test
    void theEyeAndTheOutlineMakeOreStandOut() {
        Cavern cave = new Cavern(0);
        CellWorld world = cave.generate(RunSpec.first(1), _ -> {}).world();
        Settings settings = new Settings();
        long plain = glow(paint(world, scene(Cavern.X, cave.y(), cave.groundY(), false), settings));
        long eye = glow(paint(world, scene(Cavern.X, cave.y(), cave.groundY(), true), settings));
        assertTrue(eye > plain, eye + " " + plain);
        settings.outlineOre = true;
        assertTrue(glow(paint(world, scene(Cavern.X, cave.y(), cave.groundY(), false), settings)) > plain);
    }

    private static long glow(WorldPainter p) {
        return Arrays.stream(p.pixels).asLongStream().map(c -> c & 255).sum();
    }

    @Test
    void everyMaterialLooksDifferent() {
        java.util.Set<Integer> looks = new java.util.HashSet<>();
        for (int m = 1; m < Materials.count(); m++) {
            CellWorld world = new CellWorld(512, 320);
            for (int y = 0; y < world.h; y++) {
                for (int x = 0; x < world.w; x++) {
                    world.put(x, y, m);
                }
            }
            assertTrue(looks.add(Arrays.hashCode(paint(world, scene(0, 20, 0, false), new Settings()).pixels)), Materials.id(m));
        }
        assertNotEquals(Mat.AIR, looks.size());
    }

    @Test
    void theMoodChangesWithDepthWithoutAJump() {
        float[] a = new float[3];
        float[] b = new float[3];
        for (int y = 0; y < 6000; y++) {
            BiomeLook.ambient(384, y, a);
            BiomeLook.ambient(384, y + 1, b);
            for (int k = 0; k < 3; k++) {
                assertEquals(a[k], b[k], 0.01f, "at " + y);
                assertTrue(a[k] > 0.35f && a[k] < 1, "rock stays readable at " + y);
            }
        }
    }

    /** Scenes for captures must at least start and run. */
    @Test
    void renderScenariosRun() {
        Registry<Scenario> all = new Registry<>("scenario", Scenario::name);
        RenderScenarios.register(all);
        for (Scenario s : all.all()) {
            var run = s.start(1);
            for (int t = 0; t < 3; t++) {
                run.tick(s.script().input(t, run));
            }
            assertTrue(Staged.of(run).gates() != null, s.name());
        }
    }
}
