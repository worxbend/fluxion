package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayDeque;
import org.junit.jupiter.api.Test;

class VeinGrowerTest {
    private static final int[] ORES = {Mat.IRON, Mat.COAL, Mat.GOLD, Mat.BLASTSPAR, Mat.RIMEGLASS, Mat.EMBER};

    private static CellWorld rock() {
        CellWorld w = new CellWorld(256, 256);
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                w.put(x, y, Mat.STONE);
            }
        }
        w.sleepAll();
        return w;
    }

    private static int count(CellWorld w, int mat) {
        int n = 0;
        for (int y = 0; y < w.h; y++) {
            for (int x = 0; x < w.w; x++) {
                n += w.mat(x, y) == mat ? 1 : 0;
            }
        }
        return n;
    }

    @Test
    void aVeinInSolidRockIsExactAndInOnePiece() {
        for (int ore : ORES) {
            for (int seed = 0; seed < 8; seed++) {
                CellWorld w = rock();
                assertEquals(400, VeinGrower.grow(w, 128, 128, ore, 400, new Rng(seed)));
                assertEquals(400, count(w, ore));
                assertEquals(400, piece(w, ore), "one piece, so that blastspar goes up as a whole");
                assertTrue(w.awakeChunks() > 0, "a live world has to look at it");
            }
        }
    }

    /** Size of the first connected piece, corners not counted. */
    private static int piece(CellWorld w, int mat) {
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        java.util.HashSet<Integer> seen = new java.util.HashSet<>();
        for (int i = 0; i < 65536 && queue.isEmpty(); i++) {
            if (w.mat(i & 255, i >> 8) == mat) {
                queue.add(i);
                seen.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int at = queue.poll();
            for (int to : new int[] {at + 1, at - 1, at + 256, at - 256}) {
                if (w.mat(to & 255, to >> 8) == mat && seen.add(to)) {
                    queue.add(to);
                }
            }
        }
        return seen.size();
    }

    @Test
    void onALiveWorldOnlyPlainRockChanges() {
        CellWorld w = rock();
        int[] keep = {Mat.BUILT_METAL, Mat.PLATFORM, Mat.GOLD, Mat.WATER, Mat.AIR, Mat.SAND, Mat.BEDROCK, Mat.ROOT};
        for (int i = 0; i < keep.length; i++) {
            for (int y = 100; y < 160; y++) {
                for (int x = 60 + i * 18; x < 68 + i * 18; x++) {
                    w.put(x, y, keep[i]);
                }
            }
        }
        CellWorld before = rock();
        System.arraycopy(w.cells, 0, before.cells, 0, w.cells.length);
        assertEquals(500, VeinGrower.grow(w, 128, 130, Mat.IRON, 500, new Rng(5)));
        for (int y = 0; y < 256; y++) {
            for (int x = 0; x < 256; x++) {
                if (w.mat(x, y) != before.mat(x, y)) {
                    assertEquals(Mat.STONE, before.mat(x, y));
                    assertEquals(Mat.IRON, w.mat(x, y));
                }
            }
        }
    }

    @Test
    void reportsHowMuchFitted() {
        CellWorld w = new CellWorld(256, 256);
        assertEquals(0, VeinGrower.grow(w, 128, 128, Mat.IRON, 400, new Rng(1)), "no rock, no ore");
        for (int y = 120; y < 130; y++) {
            for (int x = 120; x < 130; x++) {
                w.put(x, y, Mat.LOAM);
            }
        }
        assertEquals(100, VeinGrower.grow(w, 128, 128, Mat.IRON, 400, new Rng(1)));
        assertEquals(100, count(w, Mat.IRON));
    }

    @Test
    void worksAtTheEdgeOfTheWorld() {
        for (int[] at : new int[][] {{0, 0}, {255, 0}, {0, 255}, {255, 255}, {-20, 128}}) {
            CellWorld w = rock();
            int grown = VeinGrower.grow(w, at[0], at[1], Mat.COAL, 300, new Rng(3));
            assertEquals(grown, count(w, Mat.COAL));
        }
    }
}
