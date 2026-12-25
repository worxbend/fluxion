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

    private int count(int mat) {
        int n = 0;
        for (int c : world.cells) {
            n += Cell.mat(c) == mat ? 1 : 0;
        }
        return n;
    }

    @Test
    void wadesThroughLooseGravelInATunnelAndLosesNone() {
        fill(0, 0, 256, 128, Mat.STONE);
        fill(10, 82, 240, 100, Mat.AIR);
        fill(80, 95, 200, 100, Mat.GRAVEL);
        int gravel = count(Mat.GRAVEL);
        Body b = walker(30, 100);
        b.onGround = true;
        run(b, 92, 60);
        assertTrue(b.x > 100, "18 px high, so there is no way over it, at " + b.x);
        assertEquals(100, b.footY());
        assertEquals(gravel, count(Mat.GRAVEL));
    }

    @Test
    void deepPowderStopsABody() {
        fill(0, 0, 256, 128, Mat.STONE);
        fill(10, 82, 240, 100, Mat.AIR);
        fill(80, 90, 200, 100, Mat.SAND);
        Body b = walker(30, 100);
        b.onGround = true;
        run(b, 92, 60);
        assertEquals(80, b.x + b.w);
    }

    @Test
    void sandThatSettlesOnTheFeetIsShakenOff() {
        fill(0, 100, 256, 128, Mat.STONE);
        Body b = walker(60, 100);
        fill(56, 95, 64, 100, Mat.SAND);
        run(b, 0, 2);
        assertTrue(terrain.isFree(56, 84, 8, 16));
        assertEquals(40, count(Mat.SAND));
    }

    @Test
    void neverEndsInsideRockHoweverRoughTheGround() {
        Rng rng = new Rng(77);
        for (int round = 0; round < 40; round++) {
            for (int y = 0; y < 128; y++) {
                for (int x = 0; x < 256; x++) {
                    boolean rock = y > 100 || x < 4 || x > 251;
                    world.put(x, y, rock ? Mat.STONE : Mat.AIR);
                }
            }
            for (int i = 0; i < 60; i++) {
                int x = rng.below(240);
                int y = 30 + rng.below(80);
                fill(x, y, x + rng.between(1, 14), y + rng.between(1, 10), rng.chance(0.3f) ? Mat.GRAVEL : Mat.STONE);
            }
            fill(120, 4, 136, 24, Mat.AIR);
            Body b = walker(128, 22);
            for (int t = 0; t < 200; t++) {
                if (t % 20 == 0) {
                    b.vx = rng.range(-280, 280);
                    b.vy = rng.range(-280, 280);
                }
                b.vy = Math.min(b.vy + 520 * DT, 280);
                terrain.move(b, DT);
                assertTrue(terrain.isFree((int) Math.floor(b.x), (int) Math.floor(b.y), b.w, b.h), "round " + round + " tick " + t);
            }
        }
    }

    private Yield blast(int x, int y, int radius, float power, boolean ignites) {
        Yield out = new Yield();
        terrain.explode(new Blast(x, y, radius, power, 0, 0, ignites), out);
        return out;
    }

    @Test
    void aSatchelOpensItsWholeRadiusInStone() {
        fill(0, 0, 256, 128, Mat.STONE);
        Yield out = blast(128, 64, 26, 40, false);
        assertTrue(out.cells[Mat.STONE] > 0.95 * Math.PI * 26 * 26, "broke " + out.cells[Mat.STONE]);
        assertEquals(Mat.STONE, world.mat(128, 64 + 28));
        assertTrue(world.mat(128 + 24, 64) != Mat.STONE);
    }

    @Test
    void hardRockCastsAShadow() {
        fill(0, 0, 256, 128, Mat.LOAM);
        fill(100, 60, 160, 64, Mat.BUILT_METAL);
        blast(128, 74, 30, 9, false);
        assertEquals(Mat.LOAM, world.mat(128, 55), "behind the wall");
        assertEquals(Mat.AIR, world.mat(128, 93), "in front of it");
        assertEquals(Mat.BUILT_METAL, world.mat(128, 62));
        assertTrue(Cell.aux(world.get(128, 63)) > 0, "damaged, though");
        for (int i = 0; i < 3; i++) {
            blast(128, 74, 30, 9, false);
        }
        assertEquals(Mat.AIR, world.mat(128, 63), "and gives in after a few");
    }

    @Test
    void nothingBreaksBedrock() {
        fill(100, 60, 160, 64, Mat.BEDROCK);
        fill(0, 0, 256, 60, Mat.LOAM);
        blast(128, 70, 40, 1000, true);
        assertEquals(Mat.LOAM, world.mat(128, 58));
        assertEquals(Mat.BEDROCK, world.mat(128, 63));
    }

    @Test
    void blastsLightTheRimAndSetOffDryBlastspar() {
        fill(0, 0, 256, 128, Mat.LOAM);
        fill(152, 40, 160, 90, Mat.COAL);
        fill(100, 60, 106, 70, Mat.BLASTSPAR);
        for (int y = 40; y < 50; y++) {
            for (int x = 120; x < 136; x++) {
                world.set(x, y, Cell.withTimer(Mat.BLASTSPAR, Cell.WET_FULL));
            }
        }
        Yield out = blast(128, 64, 32, 40, true);
        int burning = 0;
        for (int c : world.cells) {
            burning += Cell.mat(c) == Mat.COAL && Cell.burning(c) ? 1 : 0;
        }
        assertTrue(burning > 5, "coal burning: " + burning);
        assertTrue(Cell.lit(world.get(105, 64)), "dry blastspar is lit, not broken");
        assertTrue(out.cells[Mat.BLASTSPAR] > 100, "wet blastspar just breaks");
    }

    @Test
    void waterIsThrownButNeverLost() {
        fill(0, 100, 256, 128, Mat.STONE);
        fill(100, 80, 156, 100, Mat.WATER);
        FlyingDebris debris = new FlyingDebris(world);
        GridTerrain here = new GridTerrain(world, debris, new Rng(5));
        here.explode(new Blast(128, 90, 18, 2, 0, 0, false), new Yield());
        assertTrue(debris.count() > 100);
        for (int i = 0; i < 300; i++) {
            debris.tick(DT);
        }
        assertEquals(0, debris.count());
        assertTrue(count(Mat.WATER) >= 56 * 20 * 0.97, "left: " + count(Mat.WATER));
    }

    @Test
    void siphonTakesOneLiquidAtATime() {
        fill(40, 40, 50, 50, Mat.WATER);
        fill(40, 50, 50, 60, Mat.OIL);
        Terrain.Hit hit = new Terrain.Hit();
        assertEquals(8, terrain.siphon(45, 45, 6, -1, 8, hit));
        assertEquals(Mat.WATER, hit.mat);
        assertEquals(0, terrain.siphon(45, 45, 6, Mat.LAVA, 8, hit));
        assertEquals(100, terrain.siphon(45, 55, 20, Mat.OIL, 500, hit));
        assertEquals(92, count(Mat.WATER));
    }
}
