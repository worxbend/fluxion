package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Yield;

/** Digs the way for a body, cell by cell, and leaves alone what is too hard. Ore that goes this way is wasted. */
final class Jaws {
    enum Way { OPEN, DIGGING, SHUT }

    private final RunContext ctx;
    private final Yield eaten = new Yield();
    /** Energy not spent yet: loose cells take their cost at once or not at all. */
    private float energy;
    int removed;

    Jaws(RunContext ctx) {
        this.ctx = ctx;
    }

    /**
     * Works on the cells just ahead of a body.
     *
     * @param dx direction, sign only
     * @param reach px ahead
     * @param hardest dig cost in E it can manage
     * @param power E to spend in this tick
     * @param basaltOnly for the magmaw
     */
    Way open(Body b, int dx, int dy, int reach, float hardest, float power, boolean basaltOnly) {
        int left = (int) Math.floor(b.x);
        int top = (int) Math.floor(b.y);
        energy = Math.min(energy + power, Math.max(power, hardest));
        removed = 0;
        eaten.clear();
        boolean shut = false;
        boolean busy = false;
        for (int r = 1; r <= reach && !shut && !busy; r++) {
            int x0 = left + (dx < 0 ? -r : 0);
            int x1 = left + b.w + (dx > 0 ? r : 0);
            int y0 = top + (dy < 0 ? -r : 0);
            int y1 = top + b.h + (dy > 0 ? r : 0);
            for (int y = y0; y < y1 && !busy; y++) {
                for (int x = x0; x < x1; x++) {
                    int c = ctx.world().get(x, y);
                    if (!Nav.blocked(c)) {
                        continue;
                    }
                    int m = Cell.mat(c);
                    int cost = Materials.DIG_E16[m];
                    if (Nav.hard(m) || cost > hardest * 16 || basaltOnly && m != Mat.BASALT && m != Mat.GRAVEL && m != Mat.ASH) {
                        shut = true;
                        continue;
                    }
                    if (energy <= 0 || energy * 16 < cost && !solid(m)) {
                        busy = true;
                        break;
                    }
                    energy = ctx.terrain().dig(x, y, 0, energy, eaten);
                    if (Nav.blocked(ctx.world().get(x, y))) {
                        // Not through yet, or rubble in its place, which is next.
                        busy = energy <= 0;
                        x -= busy ? 0 : 1;
                    } else {
                        removed++;
                    }
                    if (busy) {
                        break;
                    }
                }
            }
        }
        if (removed > 0) {
            ctx.loot().wasted(eaten);
        }
        return shut ? Way.SHUT : busy || removed > 0 ? Way.DIGGING : Way.OPEN;
    }

    private static boolean solid(int mat) {
        return Materials.KIND[mat] == io.worxbend.lodeember.core.cell.Kind.SOLID;
    }
}
