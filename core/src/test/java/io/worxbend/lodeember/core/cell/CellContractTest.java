package io.worxbend.lodeember.core.cell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CellContractTest {
    @Test
    void packedFieldsDoNotOverlap() {
        int c = Cell.withTimer(Cell.withAux(Cell.of(Mat.PLATFORM, 13), 200), 255) | Cell.BURNING | Cell.DIR;
        assertEquals(Mat.PLATFORM, Cell.mat(c));
        assertEquals(13, Cell.shade(c));
        assertEquals(200, Cell.aux(c));
        assertEquals(255, Cell.timer(c));
        assertTrue(Cell.burning(c));
        assertEquals(0, c & Cell.STAMP_MASK);
        assertEquals(0, Cell.of(Mat.AIR, 9), "air is exactly 0");
    }

    @Test
    void everyMaterialIsDefined() {
        assertEquals(36, Materials.count());
        for (int m = 0; m < Materials.count(); m++) {
            assertNotNull(Materials.id(m), "id " + m);
            assertEquals(m, Materials.byId(Materials.id(m)));
        }
    }

    @Test
    void damageOfTheHardestCellFitsInAux() {
        for (int m = 0; m < Materials.count(); m++) {
            assertTrue(Materials.DIG_E16[m] <= 255, Materials.id(m));
        }
    }

    @Test
    void borderIsBedrockAndCannotBeWritten() {
        CellWorld w = new CellWorld(128, 64);
        w.put(-1, 5, Mat.SAND);
        w.put(128, 5, Mat.SAND);
        assertEquals(Mat.BEDROCK, w.mat(-1, 5));
        assertEquals(Mat.BEDROCK, w.mat(128, 5));
        assertEquals(Mat.BEDROCK, Cell.mat(w.cells[w.idx(-CellWorld.PAD, 63 + CellWorld.PAD)]));
        w.put(3, 3, Mat.BEDROCK);
        w.put(3, 3, Mat.SAND);
        assertEquals(Mat.BEDROCK, w.mat(3, 3));
    }

    @Test
    void writingWakesNeighbouringChunks() {
        CellWorld w = new CellWorld(128, 128);
        assertEquals(0, w.awakeChunks());
        w.put(63, 63, Mat.SAND);
        assertEquals(4, w.awakeChunks());
        w.sleepAll();
        w.put(20, 20, Mat.SAND);
        assertEquals(1, w.awakeChunks());
        assertFalse(w.awake(1, 0));
    }

    @Test
    void windowStaysInsideTheWorld() {
        CellWorld w = new CellWorld(2048, 1024);
        assertEquals(new SimWindow(0, 0, 16, 12, 0, 0), SimWindow.around(w, 0, 0));
        assertEquals(new SimWindow(16, 4, 32, 16, 31, 15), SimWindow.around(w, 2047, 1023));
        assertEquals(new SimWindow(0, 0, 1, 2, 0, 0), SimWindow.around(new CellWorld(64, 128), 10, 10));
    }

    @Test
    void eventsKeepTheirFields() {
        CellEvents a = new CellEvents();
        CellEvents b = new CellEvents();
        for (int i = 0; i < 300; i++) {
            b.add(CellEvents.Type.SIZZLE, 2047, 6143, Mat.LAVA);
        }
        a.add(CellEvents.Type.ORE_SET, 1, 2, Mat.GOLD);
        a.addAll(b);
        assertEquals(301, a.size());
        assertEquals(CellEvents.Type.SIZZLE, a.type(300));
        assertEquals(2047, a.x(300));
        assertEquals(6143, a.y(300));
        assertEquals(Mat.LAVA, a.mat(300));
    }

    @Test
    void floodFillsEverythingButSolids() {
        CellWorld w = new CellWorld(64, 64);
        w.put(5, 40, Mat.STONE);
        w.put(6, 40, Mat.SAND);
        w.sleepAll();
        Flood.rows(w, 39, 64, Mat.LAVA);
        assertEquals(Mat.STONE, w.mat(5, 40));
        assertEquals(Mat.LAVA, w.mat(6, 40));
        assertEquals(Mat.LAVA, w.mat(0, 39));
        assertEquals(Mat.AIR, w.mat(0, 38));
        assertTrue(w.awake(0, 0));
    }
}
