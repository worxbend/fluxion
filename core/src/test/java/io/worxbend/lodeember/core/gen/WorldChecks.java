package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.meta.Conditions;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The promises of game-design.md 5, 7 and 14, checked on cells and places only, without trusting the generator. */
final class WorldChecks {
    private WorldChecks() {}

    static void all(RunSpec spec, CellWorld w, List<Place> places) {
        gates(spec, w, places);
        content(spec, w, places);
        supply(spec, w, places);
        openShare(w);
        nothingReacts(w);
        nothingIsAboutToMove(w);
        switch (spec.contractId()) {
            case "msn.crucible" -> crucible(spec, w, places);
            case "msn.boilers" -> boilers(spec, w, places);
            case "msn.queen" -> arena(w, places);
            default -> { }
        }
    }

    private static List<Place> of(List<Place> places, Place.Type type) {
        return places.stream().filter(p -> p.type() == type).toList();
    }

    private static void gates(RunSpec spec, CellWorld w, List<Place> places) {
        List<Place> gates = of(places, Place.Type.GATE);
        assertEquals(Set.of("gate.t1_a", "gate.t2_a", "gate.t3_a", "gate.t4_a", "gate.t1_b", "gate.t2_b", "gate.t3_b", "gate.t4_b"),
                new HashSet<>(gates.stream().map(Place::ref).toList()));
        assertEquals(8, gates.size());
        for (Place g : gates) {
            BiomeDef b = Biomes.BY_TIER.get(g.tier());
            assertEquals("gate.t" + b.tier(), g.ref().substring(0, 7));
            float down = (g.y() - b.y0()) / (float) (b.y1() - b.y0());
            assertTrue(g.ref().endsWith("_a") ? down > 0 && down < 1 / 3f : down > 2 / 3f && down < 1, g + " at " + down);
            for (int x = g.x() - 32; x < g.x() + 32; x++) {
                assertEquals(Mat.BEDROCK, w.mat(x, g.y()), g.ref());
                for (int y = g.y() - 64; y < g.y(); y++) {
                    assertEquals(Mat.AIR, w.mat(x, y), g.ref() + " room at " + x + ", " + y);
                }
            }
        }
        if (spec.firstRun()) {
            Place g = gates.stream().filter(p -> p.ref().equals("gate.t1_a")).findFirst().orElseThrow();
            assertTrue(Tube.dist(g.x() - 1290, g.y() - 384) <= 300, "first gate " + g);
        }
    }

    private static void content(RunSpec spec, CellWorld w, List<Place> places) {
        for (int tier = 1; tier <= 4; tier++) {
            int t = tier;
            assertEquals(3, of(places, Place.Type.CACHE).stream().filter(p -> p.tier() == t).count());
            assertEquals(1, of(places, Place.Type.SHRINE).stream().filter(p -> p.tier() == t).count());
            assertEquals(14, of(places, Place.Type.GLOWCAP).stream().filter(p -> p.tier() == t).count());
            float more = tier == spec.tier() && Conditions.is(spec, Conditions.RICH) ? Conditions.RICH_VEINS : 1;
            for (BiomeDef.Vein v : Biomes.BY_TIER.get(tier).veins()) {
                String id = Materials.id(v.mat());
                long veins = of(places, Place.Type.VEIN).stream().filter(p -> p.tier() == t && p.ref().equals(id)).count();
                assertTrue(veins >= v.count(), id + " veins in layer " + tier + ": " + veins);
                int cells = Inspector.count(w, v.mat(), tier);
                // Eight veins of 72 to 128% each fall short of 85% about once in 200 worlds.
                assertTrue(cells > v.count() * v.cells() * more * 0.8f && cells < veins * v.cells() * more * 1.2f, id + " cells: " + cells);
            }
        }
        for (Place p : places) {
            switch (p.type()) {
                case GLOWCAP, CACHE, SHRINE -> {
                    assertTrue(w.mat(p.x(), p.y() - 6) == Mat.AIR && Materials.KIND[w.mat(p.x(), p.y() + 1)] == Kind.SOLID,
                            p + " stands on nothing");
                }
                case VEIN -> {
                    int mat = Materials.byId(p.ref());
                    int found = 0;
                    for (int y = p.y() - p.h(); y < p.y(); y++) {
                        for (int x = p.x() - p.w() / 2 - 1; x <= p.x() + p.w() / 2 + 1; x++) {
                            found += w.mat(x, y) == mat ? 1 : 0;
                        }
                    }
                    assertTrue(found > 180, p + " holds " + found);
                }
                default -> { }
            }
        }
        // Two closed lakes above the ember.
        List<Place> pockets = of(places, Place.Type.WATER_POCKET).stream().filter(p -> p.ref().equals("mat.water")).toList();
        assertEquals(2, pockets.size());
        for (Place p : pockets) {
            assertTrue(p.y() < 4400 + 1600 / 3, "near the top: " + p);
            assertTrue(sealed(w, p) >= 1200, p + " holds " + sealed(w, p));
        }
    }

    /** Water in a closed pocket; fails if the space inside connects to anything else. */
    private static int sealed(CellWorld w, Place p) {
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        Set<Integer> seen = new HashSet<>();
        queue.add(new int[] {p.x(), p.y() - 3});
        seen.add(p.y() - 3 << 11 | p.x());
        int water = 0;
        while (!queue.isEmpty()) {
            int[] at = queue.poll();
            assertTrue(seen.size() < p.w() * p.h() * 1.4f, p + " is not closed");
            water += w.mat(at[0], at[1]) == Mat.WATER ? 1 : 0;
            for (int side = 0; side < 4; side++) {
                int x = at[0] + (side == 0 ? 1 : side == 1 ? -1 : 0);
                int y = at[1] + (side == 2 ? 1 : side == 3 ? -1 : 0);
                if (Materials.KIND[w.mat(x, y)] != Kind.SOLID && seen.add(y << 11 | x)) {
                    queue.add(new int[] {x, y});
                }
            }
        }
        return water;
    }

    private static void supply(RunSpec spec, CellWorld w, List<Place> places) {
        for (String ore : List.of("mat.iron", "mat.coal")) {
            assertTrue(of(places, Place.Type.VEIN).stream().anyMatch(p -> p.ref().equals(ore)
                    && Tube.dist(p.x() - 1290, p.y() - p.h() / 2f - 384) <= 250), "no " + ore + " near the shaft");
        }
        if (spec.contractId().equals("msn.haul")) {
            int mat = Materials.byId(spec.resourceId().replace("res.", "mat."));
            assertTrue(Inspector.count(w, mat, spec.tier()) >= 3 * 16 * spec.target(), "three quotas of " + spec.resourceId());
        }
        for (int tier = 1; tier <= 3; tier++) {
            List<Integer> lakes = Inspector.lakes(w, Mat.WATER, tier);
            assertTrue(lakes.size() >= 2 && lakes.get(1) >= 1500, "lakes in layer " + tier + ": " + lakes);
        }
        assertTrue(Inspector.count(w, Mat.LAVA, 4) > 8000, "lava in layer 4");
        assertTrue(Inspector.count(w, Mat.OIL, 2) > 1500, "oil in layer 2");
        assertTrue(Inspector.count(w, Mat.METHANE, 2) > 2000, "gas in layer 2");
        if (Variants.of(spec, 2) == Variants.Variant.BLACKDAMP) {
            assertEquals(0, Inspector.count(w, Mat.ACID, 2), "acid in the Blackdamp Works");
        } else {
            assertTrue(Inspector.count(w, Mat.ACID, 2) > 100, "acid in layer 2");
        }
    }

    private static void openShare(CellWorld w) {
        for (BiomeDef b : Biomes.BY_TIER.subList(1, 5)) {
            float open = 1 - WorldPicture.share(w, b, Kind.SOLID, Kind.POWDER);
            assertEquals(b.openShare(), open, 0.055f, b.id());
        }
    }

    private static void nothingReacts(CellWorld w) {
        for (int y = 1; y < w.h - 1; y++) {
            for (int x = 1; x < w.w - 1; x++) {
                int mat = w.mat(x, y);
                if (mat == Mat.LAVA || mat == Mat.WATER || mat == Mat.ACID || mat == Mat.EMBER || mat == Mat.OIL) {
                    for (int other : new int[] {w.mat(x + 1, y), w.mat(x - 1, y), w.mat(x, y + 1), w.mat(x, y - 1)}) {
                        assertTrue(!Finish.reacts(mat, other), Materials.id(mat) + " touches " + Materials.id(other) + " at " + x + ", " + y);
                    }
                }
            }
        }
    }

    private static boolean gives(int mat, int density) {
        return switch (Materials.KIND[mat]) {
            case EMPTY, GAS, FIRE -> true;
            case LIQUID -> Materials.DENSITY[mat] < density;
            default -> false;
        };
    }

    /** No liquid can fall or run, no powder can fall or roll. */
    private static void nothingIsAboutToMove(CellWorld w) {
        for (int y = 0; y < w.h - 1; y++) {
            int row = w.idx(0, y);
            for (int x = 0; x < w.w; x++) {
                int mat = w.cells[row + x] & Cell.MAT_MASK;
                Kind kind = Materials.KIND[mat];
                if (kind != Kind.LIQUID && kind != Kind.POWDER) {
                    continue;
                }
                int density = Materials.DENSITY[mat];
                String at = Materials.id(mat) + " at " + x + ", " + y;
                assertTrue(!gives(w.mat(x, y + 1), density), at + " falls");
                for (int side = -1; side <= 1; side += 2) {
                    boolean open = gives(w.mat(x + side, y), density);
                    assertTrue(!open || kind == Kind.POWDER && !gives(w.mat(x + side, y + 1), density), at + " runs off");
                }
            }
        }
    }

    private static void crucible(RunSpec spec, CellWorld w, List<Place> places) {
        Place c = of(places, Place.Type.CRUCIBLE).getFirst();
        BiomeDef b = Biomes.BY_TIER.get(spec.tier());
        assertTrue(c.y() > (b.y0() + b.y1()) / 2 && c.y() < b.y1(), "lower half: " + c);
        assertTrue(c.w() >= 160);
        int room = 0;
        for (int y = c.y() - Place.CRUCIBLE_H; y < c.y(); y++) {
            assertEquals(Mat.BUILT_METAL, w.mat(c.x() - Place.CRUCIBLE_W / 2, y));
            assertEquals(Mat.BUILT_METAL, w.mat(c.x() + Place.CRUCIBLE_W / 2 - 1, y));
            for (int x = c.x() - Place.CRUCIBLE_W / 2; x < c.x() + Place.CRUCIBLE_W / 2; x++) {
                room += w.mat(x, y) == Mat.AIR ? 1 : 0;
            }
        }
        assertTrue(room >= spec.target(), "vessel holds " + room);
        assertEquals(Mat.AIR, w.mat(c.x(), c.y() - Place.CRUCIBLE_H - 1));
        assertTrue(of(places, Place.Type.VEIN).stream().filter(p -> p.ref().equals("mat.gold")
                && Tube.dist(p.x() - c.x(), p.y() - p.h() / 2f - c.y()) <= 300).count() >= 2, "two gold veins near the crucible");
        assertTrue(Inspector.count(w, Mat.GOLD, spec.tier()) >= 2.5 * spec.target());
    }

    private static void boilers(RunSpec spec, CellWorld w, List<Place> places) {
        List<Place> boilers = of(places, Place.Type.BOILER);
        List<Place> pockets = of(places, Place.Type.WATER_POCKET).stream().filter(p -> p.ref().equals("msn.boilers")).toList();
        assertEquals(3, boilers.size());
        assertEquals(3, pockets.size());
        for (int i = 0; i < 3; i++) {
            Place b = boilers.get(i);
            assertEquals(spec.tier(), b.tier());
            Place next = boilers.get((i + 1) % 3);
            float apart = Tube.dist(b.x() - next.x(), b.y() - next.y());
            assertTrue(apart >= 350 && apart <= 900, "boilers " + apart + " px apart");
            Place p = pockets.get(i);
            assertTrue(Tube.dist(b.x() - p.x(), b.y() - p.y()) <= 120);
            assertTrue(p.y() < b.y(), "water runs down to the boiler");
            assertTrue(sealed(w, p) >= 900, p + " holds " + sealed(w, p));
            assertEquals(Mat.BUILT_METAL, w.mat(b.x(), b.y()));
        }
    }

    private static void arena(CellWorld w, List<Place> places) {
        Place a = of(places, Place.Type.BOSS_ARENA).getFirst();
        Place door = of(places, Place.Type.ARENA_DOOR).getFirst();
        assertEquals(380, a.w());
        assertEquals(200, a.h());
        assertTrue(Math.abs(a.y() - 100 - 5700) < 60);
        assertEquals(Mat.AIR, w.mat(door.x(), door.y() - 10));
        assertTrue(door.y() < a.y() - 60, "above the rising lava");
        int ice = 0;
        int lava = 0;
        for (int y = a.y() - 240; y < a.y() + 12; y++) {
            for (int x = a.x() - 190; x < a.x() + 190; x++) {
                ice += w.mat(x, y) == Mat.ICE ? 1 : 0;
                lava += w.mat(x, y) == Mat.LAVA ? 1 : 0;
                if (y > a.y() - 60 && y < a.y() && (x == a.x() - 190 || x == a.x() + 189)) {
                    // The rising lava must stay in the dome.
                    assertTrue(Materials.KIND[w.mat(x + (x < a.x() ? -1 : 1), y)] == Kind.SOLID, "wall at " + x + ", " + y);
                }
            }
        }
        assertTrue(ice >= 6 * 500, "ice above the dome: " + ice);
        assertTrue(lava > 800, "lava in the floor: " + lava);
    }
}
