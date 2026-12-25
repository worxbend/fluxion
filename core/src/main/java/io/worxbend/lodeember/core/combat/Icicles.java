package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/**
 * Hanging ice that breaks off when a shot hits it or a blast shakes it. An icicle is a piece of ice at most
 * {@link #MAX_WIDTH} wide with nothing under its tip.
 */
final class Icicles {
    static final float DAMAGE = 15;
    private static final int MAX_WIDTH = 8;
    private static final int MIN_LENGTH = 4;
    private static final int MAX_LENGTH = 48;
    private static final int MAX_PER_SHAKE = 8;

    private final RunContext ctx;

    Icicles(RunContext ctx) {
        this.ctx = ctx;
    }

    /** Drops the icicle this cell belongs to, if it is one. */
    boolean hit(int x, int y) {
        CellWorld world = ctx.world();
        if (world.mat(x, y) != Mat.ICE) {
            return false;
        }
        int bottom = y;
        int at = x;
        while (bottom - y < MAX_LENGTH && inRow(at, bottom + 1) != NONE) {
            at = inRow(at, bottom + 1);
            bottom++;
        }
        int top = y;
        int up = x;
        while (bottom - top < MAX_LENGTH && inRow(up, top - 1) != NONE && width(up, top - 1) <= MAX_WIDTH) {
            up = inRow(up, top - 1);
            top--;
        }
        // It has to hang from something and end in the open.
        if (bottom - top + 1 < MIN_LENGTH || width(at, bottom) > MAX_WIDTH || !open(at, bottom + 1)
                || !Materials.blocks(world.mat(up, top - 1))) {
            return false;
        }
        int cells = 0;
        int row = at;
        for (int yy = bottom; yy >= top; yy--) {
            row = yy == bottom ? at : inRow(row, yy);
            int left = left(row, yy);
            int right = left + width(row, yy);
            if (right - left > MAX_WIDTH) {
                break;
            }
            for (int xx = left; xx < right; xx++) {
                world.set(xx, yy, 0);
                cells++;
            }
        }
        Projectiles.Spec spec = new Projectiles.Spec("shot.icicle", 1, 3, 600, DAMAGE, Damage.Kind.CRUSH, 0, 0, false, 0,
                0, 0, Mat.SNOW, Math.min(24, cells / 2));
        ctx.projectiles().fire(spec, Team.NEUTRAL, TargetGroup.NONE, at + 0.5f, bottom + 0.5f, 0, 40);
        ctx.events().cue("sfx.shatter", at, bottom);
        return true;
    }

    /** An explosion shakes loose what hangs within twice its radius. */
    void shake(int x, int y, int radius) {
        CellWorld world = ctx.world();
        int dropped = 0;
        for (int yy = y - radius * 2; yy <= y + radius * 2; yy++) {
            for (int xx = x - radius * 2; xx <= x + radius * 2; xx++) {
                if (world.mat(xx, yy) == Mat.ICE && open(xx, yy + 1) && hit(xx, yy) && ++dropped == MAX_PER_SHAKE) {
                    return;
                }
            }
        }
    }

    private static final int NONE = Integer.MIN_VALUE;

    /** An ice cell of this row that touches the column, straight or one aside; else {@link #NONE}. */
    private int inRow(int x, int y) {
        for (int d = 0; d <= 2; d++) {
            int xx = x + (d == 0 ? 0 : d == 1 ? -1 : 1);
            if (ctx.world().mat(xx, y) == Mat.ICE) {
                return xx;
            }
        }
        return NONE;
    }

    private int left(int x, int y) {
        int left = x;
        while (x - left <= MAX_WIDTH && ctx.world().mat(left - 1, y) == Mat.ICE) {
            left--;
        }
        return left;
    }

    private int width(int x, int y) {
        int left = left(x, y);
        int right = x;
        while (right - x <= MAX_WIDTH && ctx.world().mat(right + 1, y) == Mat.ICE) {
            right++;
        }
        return right - left + 1;
    }

    private boolean open(int x, int y) {
        Kind k = Materials.KIND[ctx.world().mat(x, y)];
        return k == Kind.EMPTY || k == Kind.GAS;
    }
}
