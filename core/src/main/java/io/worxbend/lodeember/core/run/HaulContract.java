package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.List;
import java.util.Locale;
import java.util.function.IntPredicate;

/** {@code msn.haul}: bring a quota of one ore together, carried and banked both count. */
final class HaulContract implements Contract {
    private static final int SIGHT = 450;

    private final Expedition run;
    private final ResourceDef ore;
    private final int target;
    private final VeinGuard guard;
    private boolean complete;
    private Marker vein;

    HaulContract(Expedition run) {
        this.run = run;
        ore = Resources.ALL.get(run.spec().resourceId());
        target = run.spec().target();
        IntPredicate wanted = m -> m == ore.ore() || ore.ore() == Mat.EMBER && m == Mat.EMBER_QUENCHED
                || ore.ore() == Mat.GOLD && m == Mat.MOLTEN_GOLD;
        guard = new VeinGuard(run, ore.ore(), wanted);
    }

    @Override
    public void tick() {
        int have = have();
        if (have >= target) {
            // What is banked already stays banked; the rest is sealed into the crate.
            int sealed = Math.max(0, target - run.bank().broughtHome(ore.id()));
            run.loot().take(ore.id(), sealed);
            run.phases().seal(ore.id(), sealed);
            complete = true;
            return;
        }
        guard.tick((target - have - run.loot().lying(ore.id())) * Resources.CELLS_PER_UNIT);
        if (run.tick() % 60 == 0) {
            vein = nearestVein();
        }
    }

    private int have() {
        return run.loot().count(ore.id()) + run.bank().broughtHome(ore.id());
    }

    /** A known vein within sight of the compass that still has something in it. */
    private Marker nearestVein() {
        Body b = run.player().body();
        Marker best = null;
        float least = (float) SIGHT * SIGHT;
        for (Place p : run.layout().places(Place.Type.VEIN)) {
            float dx = p.x() - b.centerX();
            float dy = p.y() - b.centerY();
            float d = dx * dx + dy * dy;
            if (d < least && p.ref().equals(Materials.id(ore.ore())) && rich(p)) {
                least = d;
                best = new Marker("objective", p.x(), p.y());
            }
        }
        return best;
    }

    private boolean rich(Place p) {
        int cells = 0;
        for (int y = p.y() - 16; y <= p.y() + 16; y += 2) {
            for (int x = p.x() - 20; x <= p.x() + 20; x += 2) {
                cells += (run.world().get(x, y) & Cell.MAT_MASK) == ore.ore() ? 4 : 0;
            }
        }
        return cells >= 64;
    }

    @Override
    public boolean complete() {
        return complete;
    }

    @Override
    public String title() {
        return "Ore Quota: " + ore.name();
    }

    @Override
    public String task() {
        return "Bring together " + target + " " + ore.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public int done() {
        return complete ? target : Math.min(target, have());
    }

    @Override
    public int target() {
        return target;
    }

    @Override
    public void markers(List<Marker> out) {
        if (vein != null) {
            out.add(vein);
        }
        guard.markers(out);
    }

    @Override
    public int hiddenState() {
        return guard.hiddenState();
    }
}
