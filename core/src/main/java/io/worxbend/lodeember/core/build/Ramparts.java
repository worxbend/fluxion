package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/** Raises the walls and turrets of {@code bld.ramparts} when the siege begins. */
final class Ramparts {
    /** From the middle of the base to the middle of a wall: where {@code bld.ramparts} shows them. */
    static final int WALL_AT = 203;
    /** The first turret stands this far from the pad, towards the middle of the base. */
    private static final int TURRET_AT = 44;
    private static final int SEARCH = 48;

    private final RunContext ctx;
    private final StructureSystem system;

    Ramparts(RunContext ctx, StructureSystem system) {
        this.ctx = ctx;
        this.system = system;
    }

    void raise() {
        if (ctx.stats().get(Stat.RAMPART_HEALTH) > 0) {
            stand(StructureTypes.RAMPART_WALL, ctx.layout().baseX() - WALL_AT);
            stand(StructureTypes.RAMPART_WALL, ctx.layout().baseX() + WALL_AT);
        }
        int off = pad() - ctx.layout().baseX();
        int inner = off < 0 ? off + TURRET_AT : off - TURRET_AT;
        int turrets = Math.round(ctx.stats().get(Stat.RAMPART_TURRETS));
        for (int i = 0; i < Math.min(turrets, 4); i++) {
            int side = (i & 1) == 0 ? 1 : -1;
            // The first by the pad and the second across from it, because attacks come from both sides; then the walls.
            if (i < 2 || !mount(side)) {
                stand(StructureTypes.RAMPART_TURRET, ctx.layout().baseX() + side * inner);
            }
        }
    }

    /** A turret on top of a wall, leaning out so far that it can shoot straight down its outer face. */
    private boolean mount(int side) {
        Built wall = system.wallAt(ctx.layout().baseX() + side * WALL_AT);
        if (wall == null) {
            return false;
        }
        StructureDef def = StructureTypes.RAMPART_TURRET;
        int middle = side > 0 ? wall.x() + wall.box.w + 1 : wall.x() - 1;
        system.raise(def, middle - def.w() / 2, wall.y() - def.h());
        return true;
    }

    private int pad() {
        for (Prop p : ctx.props()) {
            if (p.type().equals("prop.ascender")) {
                return p.x();
            }
        }
        return ctx.layout().baseX();
    }

    /** Sets it on the ground at this column. If the place is taken it moves aside. */
    private void stand(StructureDef def, int centerX) {
        for (int i = 0; i <= SEARCH; i++) {
            int x = centerX - def.w() / 2 + ((i & 1) == 1 ? (i + 1) / 2 : -i / 2);
            int y = floor(x + def.w() / 2) - def.h();
            if (system.clearOfStructures(x, y, def.w(), def.h())) {
                system.raise(def, x, y);
                return;
            }
        }
    }

    /** The ground at a column, searched from a little above the level of the base. */
    private int floor(int x) {
        int ground = ctx.layout().groundY();
        for (int y = ground - 24; y < ground + 40; y++) {
            int m = ctx.world().mat(x, y);
            if (Materials.blocks(m) && m != Mat.BUILT_METAL && m != Mat.PLATFORM) {
                return y;
            }
        }
        return ground;
    }
}
