package io.worxbend.lodeember.core.phys;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import org.junit.jupiter.api.Test;

class FlyingDebrisTest {
    private static final float DT = 1 / 60f;
    private final CellWorld world = new CellWorld(128, 128);
    private final FlyingDebris debris = new FlyingDebris(world);

    private int count(int mat) {
        int n = 0;
        for (int c : world.cells) {
            n += Cell.mat(c) == mat ? 1 : 0;
        }
        return n;
    }

    private void land() {
        for (int i = 0; i < 400 && debris.count() > 0; i++) {
            debris.tick(DT);
        }
        assertEquals(0, debris.count());
    }

    @Test
    void fastPixelsDoNotPassThinWalls() {
        for (int y = 0; y < 128; y++) {
            world.put(60, y, Mat.STONE);
        }
        for (int i = 0; i < 50; i++) {
            debris.spray(Mat.SAND, 20, 20 + i, 1500, 0);
        }
        land();
        for (int y = 0; y < 128; y++) {
            for (int x = 60; x < 128; x++) {
                assertTrue(world.mat(x, y) != Mat.SAND);
            }
        }
    }

    @Test
    void rockComesDownAsRubbleAndOreAsOre() {
        world.put(20, 20, Mat.STONE);
        world.put(40, 20, Mat.IRON);
        world.put(60, 20, Mat.BEDROCK);
        debris.eject(20, 20, 0, 0);
        debris.eject(40, 20, 0, 0);
        debris.eject(60, 20, 0, 0);
        assertEquals(2, debris.count());
        land();
        assertEquals(Mat.GRAVEL, world.mat(20, 127));
        assertEquals(Mat.IRON, world.mat(40, 127));
        assertEquals(Mat.BEDROCK, world.mat(60, 20));
    }

    @Test
    void oreIsNeverLostHoweverMuchFlies() {
        for (int i = 0; i < FlyingDebris.CAP; i++) {
            debris.spray(Mat.ASH, 64, 20, 0, 0);
        }
        for (int i = 0; i < 500; i++) {
            debris.spray(Mat.MOLTEN_GOLD, 64.5f, 60.5f, 0, 0);
            debris.spray(Mat.SAND, 64.5f, 60.5f, 0, 0);
        }
        assertEquals(500, count(Mat.MOLTEN_GOLD), "straight into the grid");
        assertEquals(0, count(Mat.SAND), "dropped");
        world.put(10, 10, Mat.GOLD);
        debris.eject(10, 10, 0, -50);
        assertEquals(Mat.GOLD, world.mat(10, 10), "stays where it is");
    }

    @Test
    void oreFindsAPlaceEvenInSolidRock() {
        for (int y = 0; y < 128; y++) {
            for (int x = 0; x < 128; x++) {
                world.put(x, y, x == 64 && y == 64 ? Mat.AIR : Mat.STONE);
            }
        }
        for (int i = 0; i < 40; i++) {
            debris.spray(Mat.GOLD, 64.5f, 64.5f, 0, 0);
        }
        land();
        assertEquals(40, count(Mat.GOLD));
    }

    @Test
    void sparksMakeRoomForMaterial() {
        for (int i = 0; i < FlyingDebris.CAP; i++) {
            debris.spark(-1, 64, 20, 0, 0, 60);
        }
        world.put(10, 10, Mat.SAND);
        debris.eject(10, 10, 0, 0);
        assertEquals(Mat.AIR, world.mat(10, 10));
        assertEquals(FlyingDebris.CAP, debris.count());
        land();
        assertEquals(1, count(Mat.SAND));
    }
}
