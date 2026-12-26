package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code msn.crucible}: fill the vessel with molten gold. The vessel holds less than some contracts ask for, so it
 * swallows part of what is poured in: the level in it shows the share of the goal.
 */
final class CrucibleContract implements Contract {
    private static final int W = 48;
    private static final int H = 36;
    private static final int KEEP_WARM = 40;
    private static final int CELLS_PER_SOLID_UNIT = 8;
    /** On top of the pay if every cell was poured in molten. */
    private static final float POUR_BONUS = 0.5f;
    private static final float FULL = 0.85f;

    private final Expedition run;
    private final Place at;
    private final int target;
    private final VeinGuard guard;
    /** The metal of the vessel, as x and y pairs. It cannot be destroyed. */
    private final List<int[]> shell = new ArrayList<>();
    /** Open cells inside the vessel when it is empty. */
    private int room;
    private int inside;
    private int swallowed;
    /** Cells that came as solid gold from the bag. All others arrived molten. */
    private int thrown;
    /** Of the thrown and poured, how many were poured, as it stood when the vessel was full: scooping some out again costs nothing. */
    private int earned;
    private boolean complete;

    CrucibleContract(Expedition run) {
        this.run = run;
        List<Place> places = run.layout().places(Place.Type.CRUCIBLE);
        if (places.isEmpty()) {
            throw new IllegalStateException("The world has no crucible for msn.crucible, seed " + run.spec().seed());
        }
        at = places.getFirst();
        target = run.spec().target();
        guard = new VeinGuard(run, Mat.GOLD, m -> m == Mat.GOLD || m == Mat.MOLTEN_GOLD);
    }

    @Override
    public void tick() {
        if (room == 0) {
            measure();
            run.base().lendSiphon();
        }
        int carried = run.loot().count("res.gold") * CELLS_PER_SOLID_UNIT;
        guard.tick(target - done() - carried);
        if (!run.near(at.x(), at.y())) {
            return;
        }
        run.heat(new HeatZone(at.x(), at.y() - H / 2, KEEP_WARM, 60, false));
        if (run.tick() % 6 == 0) {
            mend();
            weigh();
        }
    }

    private void measure() {
        CellWorld world = run.world();
        for (int y = at.y() - H; y < at.y(); y++) {
            for (int x = at.x() - W / 2; x < at.x() + W / 2; x++) {
                if (world.mat(x, y) == Mat.BUILT_METAL) {
                    shell.add(new int[] {x, y});
                }
                room += Materials.KIND[world.mat(x, y)] == Kind.SOLID ? 0 : 1;
            }
        }
        room = Math.max(1, room);
    }

    private void mend() {
        for (int[] c : shell) {
            if (run.world().mat(c[0], c[1]) != Mat.BUILT_METAL) {
                run.world().put(c[0], c[1], Mat.BUILT_METAL);
            }
        }
    }

    private void weigh() {
        CellWorld world = run.world();
        inside = 0;
        for (int y = at.y() - H; y < at.y(); y++) {
            for (int x = at.x() - W / 2; x < at.x() + W / 2; x++) {
                inside += gold(world.mat(x, y)) ? 1 : 0;
            }
        }
        if (!complete && inside + swallowed >= target) {
            earned = poured();
            complete = true;
        }
        if (complete) {
            return;
        }
        int show = Math.round((inside + swallowed) * Math.min(1, FULL * room / target));
        // From the bottom row up, so the level sinks evenly.
        for (int y = at.y() - 1; y >= at.y() - H && inside > show; y--) {
            for (int x = at.x() - W / 2; x < at.x() + W / 2 && inside > show; x++) {
                if (gold(world.mat(x, y))) {
                    world.set(x, y, 0);
                    inside--;
                    swallowed++;
                }
            }
        }
    }

    private static boolean gold(int mat) {
        return mat == Mat.MOLTEN_GOLD || mat == Mat.GOLD;
    }

    /** Solid gold from the bag counts half. */
    private void throwIn() {
        int missing = target - inside - swallowed;
        int units = Math.min(run.loot().count("res.gold"), (missing + CELLS_PER_SOLID_UNIT - 1) / CELLS_PER_SOLID_UNIT);
        if (units <= 0) {
            run.notice("msg.cannot_pay");
            return;
        }
        run.loot().take("res.gold", units);
        int cells = units * CELLS_PER_SOLID_UNIT;
        thrown += cells;
        // Poured in as real metal as far as it fits, from the bottom up.
        for (int y = at.y() - 1; y >= at.y() - H && cells > 0; y--) {
            for (int x = at.x() - W / 2; x < at.x() + W / 2 && cells > 0; x++) {
                if (run.world().mat(x, y) == Mat.AIR && enclosed(x, y)) {
                    run.world().put(x, y, Mat.MOLTEN_GOLD);
                    cells--;
                    inside++;
                }
            }
        }
        swallowed += cells;
        run.events().cue("sfx.gold_pour", at.x(), at.y() - H);
    }

    /** Between two walls of the vessel, not beside it. */
    private boolean enclosed(int x, int y) {
        return wall(x, y, -1) && wall(x, y, 1);
    }

    private boolean wall(int x, int y, int step) {
        for (int xx = x; Math.abs(xx - at.x()) <= W / 2 + 1; xx += step) {
            if (Materials.KIND[run.world().mat(xx, y)] == Kind.SOLID) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean complete() {
        return complete;
    }

    @Override
    public String title() {
        return "The Pour";
    }

    private int poured() {
        return complete ? earned : Math.clamp(inside + swallowed - thrown, 0, target);
    }

    @Override
    public float bonus() {
        return POUR_BONUS * poured() / target;
    }

    @Override
    public String task() {
        return "Fill the crucible. Poured molten: +" + (int) (100 * bonus() + 1e-3f) + "% pay";
    }

    @Override
    public int done() {
        return complete ? target : Math.min(target, inside + swallowed);
    }

    @Override
    public int target() {
        return target;
    }

    @Override
    public void spots(List<Spot> out) {
        String prompt = complete ? null : "Throw in solid gold, no bonus";
        out.add(new Spot(new Prop(5000, "prop.crucible", null, at.x(), at.y(), W, H, complete ? "open" : done() > 0 ? "work" : "idle",
                progress01(), prompt), W / 2 + 20, this::throwIn));
    }

    @Override
    public void markers(List<Marker> out) {
        out.add(new Marker("objective", at.x(), at.y()));
        guard.markers(out);
    }

    @Override
    public int hiddenState() {
        return ((guard.hiddenState() * 31 + inside) * 31 + swallowed) * 31 + poured();
    }
}
