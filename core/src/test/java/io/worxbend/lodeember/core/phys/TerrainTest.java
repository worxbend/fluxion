package io.worxbend.lodeember.core.phys;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Flood;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Rng;
import org.junit.jupiter.api.Test;

class TerrainTest {
    private static final float DT = 1 / 60f;
    private final CellWorld world = new CellWorld(256, 128);
    private final Terrain terrain = new GridTerrain(world, new FlyingDebris(world), new Rng(1));

    private void fill(int x0, int y0, int x1, int y1, int mat) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                world.put(x, y, mat);
            }
        }
    }

    private Body walker(float x, float footY) {
        Body b = new Body(8, 16);
        b.placeFeet(x, footY);
        return b;
    }

    private void run(Body b, float vx, int ticks) {
        for (int i = 0; i < ticks; i++) {
            b.vx = vx;
            b.vy = Math.min(b.vy + 520 * DT, 280);
            terrain.move(b, DT);
        }
    }

    @Test
    void landsOnTheFloor() {
        fill(0, 100, 256, 128, Mat.STONE);
        Body b = walker(50, 40);
        run(b, 0, 120);
        assertTrue(b.onGround);
        assertEquals(100, b.footY());
        assertEquals(Mat.STONE, b.groundMat);
        assertTrue(b.touches(Mat.STONE));
    }

    @Test
    void walksOverSmallStepsButNotWalls() {
        fill(0, 100, 256, 128, Mat.STONE);
        fill(80, 96, 256, 100, Mat.STONE);
        fill(120, 90, 256, 100, Mat.STONE);
        Body b = walker(50, 100);
        b.onGround = true;
        run(b, 92, 120);
        assertEquals(96, b.footY());
        assertEquals(120, b.x + b.w);
        assertTrue(b.hitRight);
    }

    @Test
    void platformsHoldUntilDroppedThrough() {
        fill(0, 120, 256, 128, Mat.STONE);
        fill(40, 80, 90, 82, Mat.PLATFORM);
        Body b = walker(60, 60);
        run(b, 0, 60);
        assertEquals(80, b.footY());
        b.dropThrough = true;
        run(b, 0, 60);
        assertEquals(120, b.footY());
        b.dropThrough = false;
        b.vy = -300;
        b.onGround = false;
        terrain.move(b, 0.15f);
        assertFalse(b.hitCeiling, "rises through from below");
    }

    @Test
    void diggingSpendsEnergyAndRemembersDamage() {
        fill(0, 0, 256, 128, Mat.SANDSTONE);
        Yield got = new Yield();
        terrain.dig(60, 60, 5, 3, got);
        assertEquals(1, got.cells[Mat.SANDSTONE], "2 E each: one broken, one half done");
        assertEquals(0, terrain.dig(60, 60, 5, 1, got));
        assertEquals(2, got.total());
        fill(100, 60, 101, 61, Mat.BEDROCK);
        assertEquals(1000, terrain.dig(100, 60, 0, 1000, got), "nothing to spend it on");
        assertEquals(Mat.BEDROCK, world.mat(100, 60));
    }

    @Test
    void raycastReportsTheSideItHit() {
        fill(100, 0, 110, 128, Mat.STONE);
        Terrain.Hit hit = new Terrain.Hit();
        assertTrue(terrain.raycast(50.5f, 50.5f, 150.5f, 60.5f, hit));
        assertEquals(100, hit.x);
        assertEquals(-1, hit.nx);
        assertEquals(49.7f, hit.dist, 0.1f);
        assertFalse(terrain.raycast(50.5f, 50.5f, 90.5f, 50.5f, hit));
    }

    @Test
    void nearestFreeFindsTheOpening() {
        fill(0, 0, 256, 128, Mat.STONE);
        fill(70, 50, 78, 66, Mat.AIR);
        long place = terrain.nearestFree(64, 50, 8, 16, 12);
        assertEquals(70, Terrain.unpackX(place));
        assertEquals(50, Terrain.unpackY(place));
        assertEquals(Terrain.NOWHERE, terrain.nearestFree(10, 50, 8, 16, 12));
    }

    @Test
    void bodiesCountPowderThatIsStillFalling() {
        Body b = walker(60, 60);
        for (int i = 0; i < 40; i++) {
            world.set(56 + i % 8, 46 + i / 8, Cell.withAux(Mat.GRAVEL, 10));
        }
        terrain.move(b, 0);
        assertEquals(40, b.fallingCells);
        fill(56, 46, 64, 51, Mat.AIR);
        terrain.move(b, 0);
        assertEquals(0, b.fallingCells);
    }

    @Test
    void sprayedCellsKeepWhatWasPackedIntoThem() {
        fill(0, 100, 256, 128, Mat.STONE);
        FlyingDebris debris = new FlyingDebris(world);
        debris.spray(Mat.OIL | Cell.BURNING, 50.5f, 98, 0, 60);
        for (int i = 0; i < 30; i++) {
            debris.tick(DT);
        }
        assertEquals(Mat.OIL, world.mat(50, 99));
        assertTrue(Cell.burning(world.get(50, 99)));
    }

    @Test
    void aFloodedAreaStopsAtItsSidesAndSparesSolids() {
        fill(40, 90, 44, 100, Mat.STONE);
        Flood.area(world, 20, 80, 60, 100, Mat.LAVA);
        assertEquals(Mat.LAVA, world.mat(20, 80));
        assertEquals(Mat.LAVA, world.mat(59, 99));
        assertEquals(Mat.STONE, world.mat(41, 95));
        assertEquals(Mat.AIR, world.mat(19, 90));
        assertEquals(Mat.AIR, world.mat(60, 90));
        assertEquals(Mat.AIR, world.mat(30, 100));
    }
}
