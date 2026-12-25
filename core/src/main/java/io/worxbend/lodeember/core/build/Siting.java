package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Body;
import java.util.List;

/** Finds the place a structure really gets: next to its neighbour, down on the floor, against the wall. */
final class Siting {
    static final int REACH = 64;
    /** How far a ghost jumps to an end of another platform. */
    private static final int SNAP = 8;
    /** How far a ghost slides up or down to find its footing. */
    private static final int SLIDE = 12;

    private final RunContext ctx;
    private final List<Built> standing;
    /** Result of the last {@link #find}. */
    int x;
    int y;

    Siting(RunContext ctx, List<Built> standing) {
        this.ctx = ctx;
        this.standing = standing;
    }

    /** Looks for a place near a wish. Leaves it in {@link #x} and {@link #y}, the wish itself if there is none. */
    boolean find(StructureDef def, int wishX, int wishY, int w, int h) {
        x = wishX;
        y = wishY;
        boolean platform = def.id().equals("str.platform");
        if (platform) {
            snapToNeighbour(wishX, wishY, w);
            return inReach(x, y, w, h) && fits(def, x, y, w, h);
        }
        for (int i = 0; i <= 2 * SLIDE; i++) {
            // 0, 1, -1, 2, -2: the nearest, and down before up.
            int at = wishY + ((i & 1) == 1 ? (i + 1) / 2 : -i / 2);
            if (inReach(x, at, w, h) && fits(def, x, at, w, h) && held(def, x, at, w, h)) {
                y = at;
                return true;
            }
        }
        return false;
    }

    private void snapToNeighbour(int wishX, int wishY, int w) {
        int best = SNAP * SNAP * 2 + 1;
        for (Built b : standing) {
            if (!b.def.id().equals("str.platform")) {
                continue;
            }
            for (int side = -1; side <= 1; side += 2) {
                int dx = b.x() + side * w - wishX;
                int dy = b.y() - wishY;
                if (Math.abs(dx) <= SNAP && Math.abs(dy) <= SNAP && dx * dx + dy * dy < best) {
                    best = dx * dx + dy * dy;
                    x = b.x() + side * w;
                    y = b.y();
                }
            }
        }
    }

    private boolean inReach(int px, int py, int w, int h) {
        Body p = ctx.player().body();
        float dx = p.centerX() - Math.clamp(p.centerX(), px, px + w);
        float dy = p.centerY() - Math.clamp(p.centerY(), py, py + h);
        return dx * dx + dy * dy <= REACH * REACH;
    }

    /** Open ground, and nobody in the way. A platform may run into rock with up to half its length. */
    boolean fits(StructureDef def, int px, int py, int w, int h) {
        if (px < 0 || py < 0 || px + w > ctx.world().w || py + h > ctx.world().h) {
            return false;
        }
        boolean platform = def.id().equals("str.platform");
        int rock = 0;
        for (int yy = py; yy < py + h; yy++) {
            for (int xx = px; xx < px + w; xx++) {
                int m = ctx.world().mat(xx, yy);
                if (Materials.KIND[m] == Kind.SOLID) {
                    if (!platform || m == Mat.PLATFORM) {
                        return false;
                    }
                    rock++;
                }
            }
        }
        if (rock > w * h / 2) {
            return false;
        }
        for (Built b : standing) {
            if (overlaps(b.box, px, py, w, h)) {
                return false;
            }
        }
        // Nobody minds a floor that lets him through, or a gate he can stand in.
        if (platform) {
            return true;
        }
        int solidTop = Built.solidRow(def, 0, h) ? py : py + h - Built.PLINTH;
        if (overlaps(ctx.player().body(), px, solidTop, w, py + h - solidTop)) {
            return false;
        }
        for (EnemyView e : ctx.swarm().living()) {
            if (overlaps(e.body(), px, solidTop, w, py + h - solidTop)) {
                return false;
            }
        }
        return true;
    }

    /** Machines stand on a floor under at least a third of their width. A bulwark may lean on anything at any side. */
    private boolean held(StructureDef def, int px, int py, int w, int h) {
        int under = 0;
        for (int xx = px; xx < px + w; xx++) {
            under += Materials.blocks(ctx.world().mat(xx, py + h)) ? 1 : 0;
        }
        if (under * 3 >= w) {
            return true;
        }
        if (!def.id().equals("str.bulwark")) {
            return false;
        }
        int touching = under;
        for (int xx = px; xx < px + w; xx++) {
            touching += Materials.blocks(ctx.world().mat(xx, py - 1)) ? 1 : 0;
        }
        for (int yy = py; yy < py + h; yy++) {
            touching += Materials.blocks(ctx.world().mat(px - 1, yy)) ? 1 : 0;
            touching += Materials.blocks(ctx.world().mat(px + w, yy)) ? 1 : 0;
        }
        return touching > 0;
    }

    static boolean overlaps(Body b, int x, int y, int w, int h) {
        return b.x < x + w && b.x + b.w > x && b.y < y + h && b.y + b.h > y;
    }
}
