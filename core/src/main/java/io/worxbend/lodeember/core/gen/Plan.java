package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/** Step 1: where the route and the rooms go. No cells yet. */
final class Plan {
    static final int GROUND = 384;
    static final int BASE_X = 1024;
    static final int BASE_HALF = 210;
    static final int SHAFT_X = 1290;
    /** First row of the bedrock floor. */
    static final int FLOOR = 6000;
    /** Bedrock columns at each side. */
    static final int SIDE = 16;
    static final int ROUTE_END = 5950;
    /** Rock between the route and a gate room beside it. */
    private static final int GATE_ASIDE = 66;
    static final int ARENA_FLOOR = 5800;

    /** px between the first gate and the first chest at most. */
    static final int CHEST_NEAR = 330;

    /** No room for something: the caller starts again with another seed. */
    static final class Failed extends RuntimeException {
        Failed(String what) {
            super("No room for " + what);
        }
    }

    final RunSpec spec;
    final Tube route;
    final List<Room> rooms = new ArrayList<>();
    private final Rng rng;
    private final List<Room> firstGates = new ArrayList<>();
    private boolean arenaLeft;

    Plan(RunSpec spec, long seed) {
        this.spec = spec;
        rng = Rng.of(seed, "gen.route");
        route = route();
        rooms.addAll(firstGates);
        for (Room gate : rooms) {
            if (clearance(gate) < 24) {
                throw new Failed(gate.ref());
            }
        }
        rng.reseed(Rng.of(seed, "gen.rooms").next());
        if (spec.contractId().equals("msn.queen")) {
            int x = arenaLeft ? rng.between(300, 480) : CellWorld.DEFAULT_W - rng.between(300, 480);
            rooms.add(new Room(Room.Kind.ARENA, spec.contractId(), 4, x, ARENA_FLOOR, 380, 200, 44, arenaLeft ? 1 : -1, 0));
        }
        for (int tier = 1; tier <= 4; tier++) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            secondGate(b);
            if (spec.tier() == tier) {
                mission(b);
            }
        }
        for (int tier = 1; tier <= 4; tier++) {
            scenery(Biomes.BY_TIER.get(tier));
        }
        // Last, so that everything else is where it would be without the condition.
        BiomeDef own = Biomes.BY_TIER.get(spec.tier());
        if (Conditions.is(spec, Conditions.GASSY)) {
            more(own, Room.Kind.DOME, Mat.METHANE);
        } else if (Conditions.is(spec, Conditions.FLOODED)) {
            more(own, Room.Kind.LAKE, Mat.WATER);
        }
    }

    /** Three more, smaller each time there is no room; a layer that is full gets fewer. */
    private void more(BiomeDef b, Room.Kind kind, int inside) {
        for (int i = 0; i < Conditions.MORE_ROOMS; i++) {
            for (int shrink = 0; shrink < 3; shrink++) {
                int w = rng.between(150, 200) - shrink * 30;
                int h = 90 - shrink * 10;
                try {
                    place(b, 0.05f, 0.95f, "more of " + kind, (x, y) -> new Room(kind, "", b.tier(), x, y, w, h, 18, 0, inside), _ -> true);
                    break;
                } catch (Failed e) {
                    // Tight in here.
                }
            }
        }
    }

    /** Swings from side to side, passes the first gate of every layer, and leaves one side free for the arena. */
    private Tube route() {
        List<float[]> points = new ArrayList<>();
        points.add(new float[] {SHAFT_X, GROUND - 6});
        points.add(new float[] {SHAFT_X, spec.firstRun() ? 502 : 515});
        int dir = rng.chance(0.5f) ? 1 : -1;
        for (int tier = 1; tier <= 4; tier++) {
            BiomeDef b = Biomes.BY_TIER.get(tier);
            int height = b.y1() - b.y0();
            int gateY = tier > 1 ? b.y0() + rng.between(height / 10, height * 3 / 10)
                    : spec.firstRun() ? rng.between(612, 636) : rng.between(650, 820);
            dir = wander(points, gateY - 98, dir);
            float[] last = points.getLast();
            boolean first = tier == 1 && spec.firstRun();
            float reach = first ? 30 : (gateY - 98 - last[1]) * 1.3f;
            float x = clampX(last[0] + dir * rng.range(reach * 0.3f, reach), gateY);
            points.add(new float[] {x, gateY - 98});
            points.add(new float[] {x, gateY + 56});
            // On the far side of the bend, so that the way in does not cut the room. The first one stays near the shaft.
            int side = first ? -dir : dir;
            firstGates.add(new Room(Room.Kind.GATE, "gate.t" + tier + "_a", tier, Math.round(x) + side * GATE_ASIDE, gateY,
                    64, 64, 16, -side, 0));
        }
        wander(points, ROUTE_END, dir);
        points.add(new float[] {points.getLast()[0], ROUTE_END});
        float[] px = new float[points.size()];
        float[] py = new float[points.size()];
        for (int i = 0; i < px.length; i++) {
            px[i] = points.get(i)[0];
            py[i] = points.get(i)[1];
        }
        return Tube.through(px, py, 3);
    }

    /** Adds turns until less than 60 px of height are left above {@code goalY}. */
    private int wander(List<float[]> points, int goalY, int dir) {
        while (goalY - points.getLast()[1] > 120) {
            float[] last = points.getLast();
            float drop = Math.min(rng.range(60, 135), goalY - last[1] - 60);
            float y = last[1] + drop;
            if (last[1] < 5200 && y >= 5200) {
                arenaLeft = last[0] > CellWorld.DEFAULT_W / 2f;
            }
            if (rng.chance(0.4f)) {
                dir = -dir;
            }
            float want = last[0] + dir * rng.range(30, 1.75f * drop);
            float x = clampX(want, y);
            if (x != want) {
                dir = -dir;
            }
            points.add(new float[] {x, y});
        }
        return dir;
    }

    private float clampX(float x, float y) {
        boolean boss = spec.contractId().equals("msn.queen") && y >= 5200;
        float lo = boss && arenaLeft ? 800 : 230;
        float hi = CellWorld.DEFAULT_W - (boss && !arenaLeft ? 800 : 230);
        return Math.clamp(x, lo, hi);
    }

    /** Off the route, at least 500 px to the side of it. */
    private void secondGate(BiomeDef b) {
        int height = b.y1() - b.y0();
        for (int tries = 0; tries < 60; tries++) {
            int y = b.y0() + rng.between(height * 7 / 10, height * 9 / 10);
            float rx = routeX(y);
            int side = rx < CellWorld.DEFAULT_W / 2f ? 1 : -1;
            int x = Math.round(rx) + side * rng.between(520, 760);
            Room gate = new Room(Room.Kind.GATE, "gate.t" + b.tier() + "_b", b.tier(), x, y, 64, 64, 16, -side, 0);
            if (free(gate)) {
                rooms.add(gate);
                return;
            }
        }
        throw new Failed("the second gate of " + b.id());
    }

    private void mission(BiomeDef b) {
        String id = spec.contractId();
        int tier = b.tier();
        if (id.equals("msn.crucible")) {
            place(b, 0.55f, 0.92f, "crucible", (x, y) -> new Room(Room.Kind.CRUCIBLE, id, tier, x, y, 216, 116, 24, 0, 0),
                    _ -> true);
        } else if (id.equals("msn.boilers")) {
            for (int tries = 0; tries < 40; tries++) {
                int before = rooms.size();
                try {
                    for (int i = 0; i < 3; i++) {
                        boiler(b, rooms.subList(before, rooms.size()).stream().filter(r -> r.kind() == Room.Kind.BOILER).toList());
                    }
                    return;
                } catch (Failed e) {
                    rooms.subList(before, rooms.size()).clear();
                }
            }
            throw new Failed("three boilers");
        }
    }

    /** The boiler hall with its closed water pocket beside and a little above it, so a channel runs downhill. */
    private void boiler(BiomeDef b, List<Room> others) {
        int side = rng.chance(0.5f) ? 1 : -1;
        Room both = find(b, 0.12f, 0.92f, "a boiler", (x, y) -> new Room(Room.Kind.BOILER, "", b.tier(), x, y, 204, 74, 18, side, 0),
                r -> others.stream().allMatch(o -> o.distance(r) > 420 && o.distance(r) < 820));
        int x = both.x() - side * 50;
        rooms.add(new Room(Room.Kind.BOILER, spec.contractId(), b.tier(), x, both.y(), 104, 66, 18, side, 0));
        rooms.add(new Room(Room.Kind.POCKET, spec.contractId(), b.tier(), x + side * 104, both.y() - 24, 72, 36, 12, -side, Mat.WATER));
    }

    private void scenery(BiomeDef b) {
        int tier = b.tier();
        if (tier == 4) {
            for (int i = 0; i < 2; i++) {
                place(b, 0.05f, 0.24f, "a water pocket",
                        (x, y) -> new Room(Room.Kind.POCKET, "mat.water", tier, x, y, 96, 40, 16, 0, Mat.WATER), _ -> true);
            }
        }
        int[] lakes = switch (tier) {
            case 1 -> new int[] {Mat.WATER, Mat.WATER, Mat.WATER};
            case 2 -> new int[] {Mat.WATER, Mat.WATER, Mat.WATER, Mat.OIL, Mat.OIL, Mat.OIL};
            case 3 -> new int[] {Mat.WATER, Mat.WATER, Mat.WATER, Mat.WATER};
            default -> new int[] {Mat.LAVA, Mat.LAVA, Mat.LAVA, Mat.LAVA, Mat.LAVA};
        };
        for (int liquid : lakes) {
            int w = tier == 1 ? rng.between(190, 260) : rng.between(200, 320);
            int h = tier == 3 ? rng.between(130, 200) : rng.between(90, 130);
            place(b, 0.08f, 0.95f, "a lake", (x, y) -> new Room(Room.Kind.LAKE, "", tier, x, y, w, h, 18, 0, liquid), _ -> true);
        }
        if (tier == 2) {
            for (int i = 0; i < 4; i++) {
                int w = rng.between(130, 210);
                place(b, 0.05f, 0.95f, "a dome", (x, y) -> new Room(Room.Kind.DOME, "", tier, x, y, w, 100, 18, 0, Mat.METHANE),
                        _ -> true);
            }
        }
        place(b, 0.3f, 0.92f, "a shrine", (x, y) -> new Room(Room.Kind.SHRINE, "poi.shrine", tier, x, y, 92, 66, 16, 0, 0), _ -> true);
        for (int i = 0; i < 3; i++) {
            if (i == 0 && tier == 1 && spec.firstRun() && firstChest(b)) {
                continue;
            }
            // One cache per third of the layer.
            float from = 0.06f + i * 0.3f;
            place(b, from, from + 0.28f, "a cache",
                    (x, y) -> new Room(Room.Kind.CACHE, "poi.cache", tier, x, y, 44, 32, 14, 0, 0), _ -> true);
        }
    }

    /** Those who play for the first time find a chest where they find their first gate. False if there is no room. */
    private boolean firstChest(BiomeDef b) {
        Room gate = firstGates.getFirst();
        for (int tries = 0; tries < 300; tries++) {
            int x = gate.x() + rng.between(-CHEST_NEAR, CHEST_NEAR);
            Room r = new Room(Room.Kind.CACHE, "poi.cache", b.tier(), x, gate.y() + rng.between(-CHEST_NEAR, CHEST_NEAR), 44, 32, 14, 0, 0);
            if (r.distance(gate) <= CHEST_NEAR && inside(b, r) && free(r)) {
                rooms.add(r);
                return true;
            }
        }
        return false;
    }

    private interface Shape {
        Room at(int x, int y);
    }

    private void place(BiomeDef b, float from, float to, String what, Shape shape, Predicate<Room> fits) {
        rooms.add(find(b, from, to, what, shape, fits));
    }

    private Room find(BiomeDef b, float from, float to, String what, Shape shape, Predicate<Room> fits) {
        int height = b.y1() - b.y0();
        for (int tries = 0; tries < 300; tries++) {
            int y = b.y0() + Math.round(height * rng.range(from, to));
            Room r = shape.at(rng.between(40, CellWorld.DEFAULT_W - 40), y);
            if (inside(b, r) && fits.test(r) && free(r)) {
                return r;
            }
        }
        throw new Failed(what + " in " + b.id());
    }

    private static boolean inside(BiomeDef b, Room r) {
        return r.left() - r.shell() >= SIDE + 8 && r.right() + r.shell() <= CellWorld.DEFAULT_W - SIDE - 8
                && r.top() - r.shell() >= b.y0() + 24 && r.y() + r.shell() <= b.y1() - 24;
    }

    private boolean free(Room r) {
        for (Room o : rooms) {
            if (r.near(o.left(), o.top(), o.right(), o.y(), r.shell() + o.shell())) {
                return false;
            }
        }
        return clearance(r) >= r.shell() + 24;
    }

    /** Distance from the edge of a room to the middle of the route. */
    float clearance(Room r) {
        float best = Float.MAX_VALUE;
        for (int i = 0; i < route.size(); i++) {
            float dx = Math.max(0, Math.max(r.left() - route.x()[i], route.x()[i] - r.right()));
            float dy = Math.max(0, Math.max(r.top() - route.y()[i], route.y()[i] - r.y()));
            best = Math.min(best, Tube.dist(dx, dy));
        }
        return best;
    }

    /** Is this point less than {@code r} px from the middle of the route? */
    boolean onRoute(float x, float y, float r) {
        for (int i = routeIndex(y - r); i < route.size() && route.y()[i] <= y + r; i++) {
            float dx = route.x()[i] - x;
            float dy = route.y()[i] - y;
            if (dx * dx + dy * dy < r * r) {
                return true;
            }
        }
        return false;
    }

    float routeX(float y) {
        return route.x()[routeIndex(y)];
    }

    /** First route point at or below a row. */
    int routeIndex(float y) {
        int lo = 0;
        int hi = route.size() - 1;
        while (lo < hi) {
            int mid = lo + hi >>> 1;
            if (route.y()[mid] < y) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    List<Room> rooms(Room.Kind kind) {
        return Collections.unmodifiableList(rooms.stream().filter(r -> r.kind() == kind).toList());
    }
}
