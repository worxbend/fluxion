package io.worxbend.lodeember.core.cell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReactionTest {
    /** Each row of the table, played out by two cells locked up together, does what it says and nothing else. */
    @Test
    void everyRuleOfTheTableHappens() {
        for (int at = 0; at < Reactions.TABLE.length; at++) {
            if (Reactions.TABLE[at] != 0) {
                int self = at >> 7;
                int other = at & 127;
                int seed = 0;
                while (!reacts(self, other, Reactions.TABLE[at], seed)) {
                    seed++;
                    assertTrue(seed < 60, Materials.id(self) + " never acts on " + Materials.id(other));
                }
            }
        }
    }

    /** False if one of the two was gone before anything happened. */
    private static boolean reacts(int self, int other, int rule, int seed) {
        try (Box b = new Box(64, 64, seed)) {
            b.fill(18, 18, 23, 24, Mat.BEDROCK);
            int top = b.w.idx(20, 20);
            int bottom = b.w.idx(20, 21);
            b.w.cells[top] = CellWorld.fresh(self, 3);
            b.w.cells[bottom] = CellWorld.fresh(other, 5);
            b.w.wake(20, 20, 20, 21);
            for (int i = 0; i < 1500; i++) {
                b.step();
                int one = b.w.cells[top];
                int two = b.w.cells[bottom];
                if (same(one, self) && same(two, other)) {
                    continue;
                }
                if (same(one, other) && same(two, self)) {
                    continue; // The heavier one sank.
                }
                boolean asWritten = expected(one, two, self, other, rule) || expected(two, one, self, other, rule);
                if (!asWritten && (one == 0 || two == 0 || Cell.mat(one) == Mat.SMOKE || Cell.mat(two) == Mat.SMOKE)) {
                    return false; // Burnt out or boiled away alone.
                }
                assertTrue(asWritten, Materials.id(self)
                        + " and " + Materials.id(other) + " became " + Materials.id(Cell.mat(one)) + " and " + Materials.id(Cell.mat(two)));
                int type = (rule >>> 24) - 1;
                assertEquals(type < 0 ? 0 : 1, b.events.size());
                if (type >= 0) {
                    assertEquals(type, b.events.type(0).ordinal());
                    assertEquals(20, b.events.x(0));
                }
                return true;
            }
            return false;
        }
    }

    private static boolean same(int cell, int mat) {
        int start = CellWorld.fresh(mat, 0);
        return Cell.mat(cell) == mat && !Cell.burning(cell) && (Cell.timer(cell) == 0) == (Cell.timer(start) == 0);
    }

    private static boolean expected(int one, int two, int self, int other, int rule) {
        return became(one, self, rule & 0xFF) && became(two, other, rule >>> 8 & 0xFF);
    }

    private static boolean became(int cell, int was, int result) {
        return switch (result) {
            case Reactions.KEEP -> same(cell, was);
            case Reactions.HALF -> cell == 0 || same(cell, was);
            case Reactions.IGNITE -> Cell.mat(cell) == was && Cell.burning(cell);
            case Reactions.WET -> Cell.wet(cell);
            case Reactions.FUSE -> Cell.lit(cell);
            default -> Cell.mat(cell) == result && !Cell.burning(cell);
        };
    }

    @Test
    void aCoalVeinBurnsForHalfAMinuteAndIsLost() {
        try (Box b = new Box(192, 192, 8)) {
            b.fill(0, 90, 192, 192, Mat.STONE).fill(80, 80, 106, 100, Mat.COAL);
            b.w.set(80, 85, Mat.COAL | Cell.BURNING);
            while (b.count(Mat.COAL) > 26 && b.ticks < 4000) {
                b.run(20);
            }
            float seconds = b.ticks / 60f;
            assertTrue(seconds > 15 && seconds < 40, "95% gone after " + seconds + " s");
            b.settle(4000);
            assertEquals(520 - b.count(Mat.COAL), b.count(CellEvents.Type.ORE_BURNT));
            assertTrue(b.count(Mat.ASH) > 100);
        }
    }

    @Test
    void mossIsAFuseAndOilBurnsOnWater() {
        try (Box b = new Box(256, 64, 8)) {
            b.fill(0, 40, 256, 64, Mat.STONE).fill(10, 38, 250, 40, Mat.MOSS);
            b.w.set(10, 38, Mat.MOSS | Cell.BURNING);
            b.settle(3000);
            assertTrue(b.count(Mat.MOSS) < 24, "left over: " + b.count(Mat.MOSS));
        }
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 40, 64, 64, Mat.WATER).fill(0, 38, 64, 40, Mat.OIL);
            b.w.set(10, 38, Mat.OIL | Cell.BURNING);
            b.settle(3000);
            assertTrue(b.count(Mat.OIL) < 26, "left over: " + b.count(Mat.OIL));
            assertTrue(b.count(Mat.WATER) > 1400);
        }
    }

    @Test
    void waterPutsOutBurningCoal() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 40, 64, 64, Mat.STONE).fill(20, 40, 30, 44, Mat.COAL);
            for (int x = 20; x < 30; x++) {
                b.w.set(x, 40, Mat.COAL | Cell.BURNING);
            }
            b.fill(0, 10, 64, 30, Mat.WATER);
            b.settle(3000);
            assertTrue(b.count(Mat.COAL) > 12, "saved " + b.count(Mat.COAL));
        }
    }

    @Test
    void moltenGoldSetsAfterTwelveSecondsAndNoneIsLost() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 50, 64, 64, Mat.STONE).fill(20, 30, 40, 40, Mat.MOLTEN_GOLD);
            b.run(360);
            assertTrue(b.count(Mat.GOLD) < 10, "after 6 s");
            b.run(360);
            assertTrue(b.count(Mat.GOLD) > 60 && b.count(Mat.MOLTEN_GOLD) > 60, "half of it after 12 s");
            b.settle(2000);
            assertEquals(200, b.count(Mat.GOLD));
            assertEquals(200, b.count(CellEvents.Type.ORE_SET));
        }
    }

    @Test
    void heatKeepsGoldMolten() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 50, 64, 64, Mat.STONE).fill(20, 45, 40, 50, Mat.MOLTEN_GOLD);
            for (int i = 0; i < 1500; i++) {
                b.step(new HeatZone(32, 48, 40, 60, false));
            }
            assertEquals(100, b.count(Mat.MOLTEN_GOLD));
        }
    }

    @Test
    void waterSoaksIntoBlastsparForTenSeconds() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(20, 30, 40, 50, Mat.BLASTSPAR).fill(20, 28, 40, 30, Mat.WATER);
            b.fill(18, 20, 20, 50, Mat.STONE).fill(40, 20, 42, 50, Mat.STONE);
            b.run(420);
            assertTrue(Cell.wet(b.w.get(30, 30)));
            assertTrue(Cell.wet(b.w.get(30, 45)), "soaks through");
            b.fill(20, 20, 40, 30, Mat.AIR);
            b.run(400);
            assertTrue(Cell.wet(b.w.get(30, 30)));
            b.run(400);
            assertEquals(0, Cell.timer(b.w.get(30, 30)), "dry again");
            assertTrue(b.settle(1000) < 1000);
            assertEquals(0, b.count(CellEvents.Type.FUSE_BLOWN));
        }
    }

    @Test
    void aFuseTakesSixTenthsOfASecondAndSpreads() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(20, 30, 40, 50, Mat.BLASTSPAR);
            b.w.set(30, 40, Cell.withTimer(Mat.BLASTSPAR, Cell.FUSE_FULL));
            while (b.count(CellEvents.Type.FUSE_BLOWN) == 0 && b.ticks < 100) {
                b.step();
            }
            assertEquals(36, b.ticks, 1);
            assertEquals(30, b.events.x(0));
            assertTrue(Cell.lit(b.w.get(31, 40)) || Cell.lit(b.w.get(29, 40)) || Cell.lit(b.w.get(30, 41)));
        }
    }

    @Test
    void aSplashQuenchesEmberSeveralCellsDeepButNotEndlessly() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 0, 64, 64, Mat.STONE).fill(20, 10, 40, 16, Mat.WATER).fill(20, 16, 40, 50, Mat.EMBER);
            assertTrue(b.settle(3000) < 3000);
            int depth = b.count(Mat.EMBER_QUENCHED) / 20;
            assertTrue(depth >= 5 && depth <= 9, "depth " + depth);
            assertEquals(b.count(Mat.EMBER_QUENCHED), b.count(CellEvents.Type.QUENCHED));
        }
    }

    @Test
    void acidEatsAboutTwiceItsVolume() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 20, 64, 64, Mat.LOAM).fill(20, 10, 40, 20, Mat.ACID);
            int before = b.count(Mat.LOAM);
            b.settle(5000);
            assertEquals(0, b.count(Mat.ACID));
            assertEquals(400, before - b.count(Mat.LOAM), 90);
        }
    }

    @Test
    void acidDriesUpOnBedrock() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 50, 64, 64, Mat.BEDROCK).fill(20, 47, 30, 50, Mat.ACID);
            int ticks = b.settle(3000);
            assertEquals(0, b.count(Mat.ACID));
            assertTrue(ticks > 60 && ticks < 900, "after " + ticks + " ticks");
        }
    }

    @Test
    void steamRainsFromACeiling() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 0, 64, 4, Mat.STONE).fill(0, 60, 64, 64, Mat.STONE).fill(20, 20, 40, 40, Mat.STEAM);
            b.settle(3000);
            int water = b.count(Mat.WATER);
            assertTrue(water > 40 && water < 200, "drops: " + water);
        }
    }

    @Test
    void coldZonesFreezeAndQuench() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 50, 64, 64, Mat.STONE);
            b.fill(10, 45, 20, 50, Mat.LAVA).fill(9, 40, 10, 50, Mat.STONE).fill(20, 40, 21, 50, Mat.STONE);
            b.fill(21, 45, 30, 50, Mat.EMBER).fill(30, 40, 31, 50, Mat.STONE).fill(31, 45, 40, 50, Mat.WATER);
            b.fill(40, 40, 41, 50, Mat.STONE);
            for (int i = 0; i < 60; i++) {
                b.step(new HeatZone(25, 47, 24, 200, true));
            }
            assertEquals(50, b.count(Mat.OBSIDIAN));
            assertEquals(45, b.count(Mat.EMBER_QUENCHED));
            assertEquals(45, b.count(Mat.ICE));
            assertEquals(45, b.count(CellEvents.Type.QUENCHED));
        }
    }

    @Test
    void hotZonesMeltLightAndSetOff() {
        try (Box b = new Box(64, 64, 8)) {
            b.fill(0, 0, 64, 64, Mat.STONE);
            b.fill(10, 30, 20, 40, Mat.GOLD).fill(24, 30, 30, 40, Mat.BLASTSPAR).fill(40, 30, 50, 40, Mat.COAL);
            b.fill(32, 30, 38, 40, Mat.RIMEGLASS);
            for (int i = 0; i < 20; i++) {
                b.step(new HeatZone(30, 35, 28, 400, false));
            }
            int melted = b.count(Mat.MOLTEN_GOLD);
            assertTrue(melted > 80, "melted " + melted);
            assertTrue(b.count(Mat.WATER) > 45);
            assertTrue(Cell.lit(b.w.get(27, 35)));
            assertTrue(Cell.burning(b.w.get(45, 35)));
            assertEquals(melted, b.count(CellEvents.Type.ORE_MELTED));
        }
    }
}
