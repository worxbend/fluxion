package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.cell.CellEvents;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Yield;
import java.util.ArrayList;
import java.util.List;

/**
 * Notices when the player has emptied a vein and pays for it, once. A vein that burnt, was eaten or went under the lava
 * front pays nothing. Tells the client by {@code vfx.vein_done}, strength the veins cleared in this run.
 */
final class VeinTally {
    /** px between the player and a vein at which its ore is counted. */
    private static final int NEAR = 200;
    /** px around a vein in which ore that was won still belongs to it: rigs and blasts stand beside it. */
    private static final int REACH = 64;
    private static final int CHECK_EVERY = 15;
    /** Smaller ones are crumbs. */
    private static final int LEAST = 60;
    private static final float LEFT = 0.08f;
    private static final int LEFT_CELLS = 40;
    /** Share of the missing ore the player must have won. */
    private static final float OWN_WORK = 0.6f;
    private static final int GLIMMER = 2;
    /** Gold this close to the lava front melts by itself. */
    private static final int FRONT = 48;

    private static final class Vein {
        final Place place;
        final int mat;
        /** Others of the same ore whose boxes touch this one. A cell belongs to the nearest middle. */
        final List<Vein> neighbours = new ArrayList<>();
        /** Cells of ore when the player came; 0 before that. */
        int start;
        int won;
        float lastX;
        float lastY;
        boolean dirty;
        boolean done;

        Vein(Place place) {
            this.place = place;
            mat = Materials.byId(place.ref());
        }

        int left() {
            return place.x() - place.w() / 2 - 1;
        }

        int top() {
            return place.y() - place.h();
        }

        /** px from a point to the box, 0 inside. */
        float away(float x, float y) {
            float dx = Math.max(0, Math.max(left() - x, x - (left() + place.w() + 2)));
            float dy = Math.max(0, Math.max(top() - y, y - place.y()));
            return Math.max(dx, dy);
        }

        int fromMiddle(int x, int y) {
            int dx = x - place.x();
            int dy = y - (place.y() - place.h() / 2);
            return dx * dx + dy * dy;
        }
    }

    private final Expedition run;
    private final List<Vein> veins = new ArrayList<>();
    private int next;
    private int cleared;

    VeinTally(Expedition run) {
        this(run, run.layout().places(Place.Type.VEIN));
    }

    VeinTally(Expedition run, List<Place> places) {
        this.run = run;
        places.forEach(p -> veins.add(new Vein(p)));
        for (Vein a : veins) {
            for (Vein b : veins) {
                if (a != b && a.mat == b.mat && Math.abs(a.place.x() - b.place.x()) <= (a.place.w() + b.place.w()) / 2 + 2
                        && a.top() < b.place.y() && b.top() < a.place.y()) {
                    a.neighbours.add(b);
                }
            }
        }
        run.events().on(GameEvent.Reaction.class, r -> {
            if (r.type() == CellEvents.Type.ORE_MELTED && r.mat() == Mat.GOLD && r.y() < (long) run.tideY() - FRONT) {
                won(Mat.GOLD, 1, r.x(), r.y());
            }
        });
    }

    /** Ore was won in this place, by any method. */
    void mined(Yield yield, float x, float y) {
        for (int m = 0; m < yield.cells.length; m++) {
            if (yield.cells[m] > 0 && Materials.is(m, Materials.ORE)) {
                won(m == Mat.EMBER_QUENCHED ? Mat.EMBER : m, yield.cells[m], x, y);
            }
        }
    }

    private void won(int mat, int cells, float x, float y) {
        Vein best = null;
        float nearest = REACH;
        int middle = Integer.MAX_VALUE;
        for (Vein v : veins) {
            if (v.mat != mat || v.done || v.start == 0) {
                continue;
            }
            float away = v.away(x, y);
            int from = v.fromMiddle((int) x, (int) y);
            if (away < nearest || away == nearest && from < middle) {
                best = v;
                nearest = away;
                middle = from;
            }
        }
        if (best != null) {
            best.won += cells;
            best.lastX = x;
            best.lastY = y;
            best.dirty = true;
        }
    }

    void tick() {
        Body b = run.player().body();
        for (Vein v : veins) {
            if (v.start == 0 && !v.done && v.away(b.centerX(), b.centerY()) < NEAR) {
                v.start = count(v);
                v.done = v.start < LEAST;
                // One count a tick is enough; the next one waits.
                break;
            }
        }
        if (run.tick() % CHECK_EVERY != 0) {
            return;
        }
        for (int i = 0; i < veins.size(); i++) {
            Vein v = veins.get((next + i) % veins.size());
            if (v.dirty) {
                next = (next + i + 1) % veins.size();
                check(v);
                return;
            }
        }
    }

    private void check(Vein v) {
        v.dirty = false;
        int left = count(v);
        if (left > LEFT_CELLS || left > LEFT * v.start) {
            return;
        }
        v.done = true;
        if (v.won < OWN_WORK * (v.start - left)) {
            return;
        }
        cleared++;
        run.loot().drop(LootSystem.GLIMMER, GLIMMER + v.place.tier(), v.lastX, v.lastY);
        run.events().emit(new GameEvent.Cue("vfx.vein_done", v.lastX, v.lastY, cleared));
    }

    /** Cells of this ore in the box that belong to no neighbour. */
    private int count(Vein v) {
        int n = 0;
        for (int y = v.top(); y < v.place.y(); y++) {
            for (int x = v.left(); x < v.left() + v.place.w() + 2; x++) {
                int m = run.world().mat(x, y);
                if ((m == v.mat || m == Mat.EMBER_QUENCHED && v.mat == Mat.EMBER) && mine(v, x, y)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static boolean mine(Vein v, int x, int y) {
        for (Vein o : v.neighbours) {
            if (o.away(x, y) == 0 && o.fromMiddle(x, y) < v.fromMiddle(x, y)) {
                return false;
            }
        }
        return true;
    }

    int cleared() {
        return cleared;
    }

    int hiddenState() {
        int h = next * 31 + cleared;
        for (Vein v : veins) {
            if (v.start > 0 || v.done) {
                h = (((h * 31 + v.start) * 31 + v.won) * 31 + Float.floatToIntBits(v.lastX)) * 31 + Float.floatToIntBits(v.lastY);
                h = h * 4 + (v.dirty ? 1 : 0) + (v.done ? 2 : 0);
            }
        }
        return h;
    }
}
