package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.gen.VeinGrower;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * {@code sys.vein_guard}: when the ore a contract needs is running out in its layer, a new vein appears in solid rock
 * near the player, out of sight. Counts the layer a few rows per tick.
 */
final class VeinGuard {
    private static final int ROWS_PER_TICK = 24;
    private static final float RESERVE = 1.5f;
    private static final int VEIN = 400;

    private final Expedition run;
    private final int ore;
    private final IntPredicate counts;
    private final Rng rng;
    private final List<Marker> placed = new ArrayList<>();
    private int top = -1;
    private int bottom;
    private int row;
    private int cells;

    VeinGuard(Expedition run, int ore, IntPredicate counts) {
        this.run = run;
        this.ore = ore;
        this.counts = counts;
        rng = run.rng("vein_guard");
    }

    /** @param needed cells still to be won */
    void tick(int needed) {
        // Hand-made worlds without a single vein are not a mountain that ran dry.
        if (run.layout().places(Place.Type.VEIN).isEmpty()) {
            return;
        }
        if (top < 0) {
            measure();
        }
        CellWorld world = run.world();
        for (int i = 0; i < ROWS_PER_TICK && row < bottom; i++, row++) {
            int start = world.idx(0, row);
            for (int c = start; c < start + world.w; c++) {
                if (counts.test(world.cells[c] & Cell.MAT_MASK)) {
                    cells++;
                }
            }
        }
        if (row < bottom) {
            return;
        }
        boolean scarce = needed > 0 && cells < RESERVE * needed;
        if (scarce) {
            place();
        }
        row = top;
        cells = 0;
    }

    private void measure() {
        CellWorld world = run.world();
        int x = run.layout().shaftX();
        for (int y = 0; y < world.h; y++) {
            if (run.layout().tierAt(x, y) == run.spec().tier()) {
                top = top < 0 ? y : top;
                bottom = y + 1;
            }
        }
        top = Math.max(0, top);
        row = top;
    }

    private void place() {
        Body b = run.player().body();
        int bestX = 0;
        int bestY = 0;
        int best = 0;
        for (int tries = 0; tries < 60; tries++) {
            float angle = rng.range(0, 6.2831853f);
            float away = rng.range(200, 500);
            int x = Math.round(b.centerX() + (float) StrictMath.cos(angle) * away);
            int y = Math.round(b.centerY() + (float) StrictMath.sin(angle) * away);
            boolean seen = Math.abs(x - b.centerX()) < 285 && Math.abs(y - b.centerY()) < 180;
            if (seen || x < 50 || x > run.world().w - 50 || y < top + 20 || y > bottom - 20 || y > run.tideY() - 40) {
                continue;
            }
            int rock = rockAround(x, y);
            if (rock > best) {
                best = rock;
                bestX = x;
                bestY = y;
            }
        }
        // 143 samples in all; a vein in mid-air would be no vein.
        if (best < 90 || VeinGrower.grow(run.world(), bestX, bestY, ore, VEIN, rng) == 0) {
            return;
        }
        placed.add(new Marker("vein", bestX, bestY));
        run.notice("msg.vein_found");
        run.events().cue("sfx.collapse", bestX, bestY);
    }

    private int rockAround(int x, int y) {
        int n = 0;
        for (int dy = -15; dy <= 15; dy += 3) {
            for (int dx = -18; dx <= 18; dx += 3) {
                int m = run.world().mat(x + dx, y + dy);
                n += Materials.KIND[m] == Kind.SOLID && m != Mat.BUILT_METAL
                        && !Materials.is(m, Materials.INDESTRUCTIBLE | Materials.ORE) ? 1 : 0;
            }
        }
        return n;
    }

    void markers(List<Marker> out) {
        out.addAll(placed);
    }

    int hiddenState() {
        return (row * 31 + cells) * 31 + placed.hashCode();
    }
}
