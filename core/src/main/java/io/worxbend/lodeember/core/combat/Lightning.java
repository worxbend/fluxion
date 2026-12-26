package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Body;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Electricity: jumps between bodies, and runs through water, built metal and iron veins. */
public final class Lightning {
    /** How far a current runs through a conductor. */
    public static final int REACH = 100;
    private static final int SIDE = 2 * REACH + 1;
    private static final int VISIBLE_SPARKS = 5;

    private final RunContext ctx;
    /** Cells of the live conductor around {@link #liveX}, {@link #liveY}: equal to {@link #mark} when live. */
    private final int[] live = new int[SIDE * SIDE];
    private final int[] queue = new int[SIDE * SIDE];
    private int mark;
    private int liveX;
    private int liveY;

    public Lightning(RunContext ctx) {
        this.ctx = ctx;
    }

    /** A bolt to look at; lights gas on its way. */
    public void bolt(float x0, float y0, float x1, float y1) {
        ctx.events().emit(new GameEvent.Beam("vfx.arc", x0, y0, x1, y1));
        CellWorld world = ctx.world();
        float dx = x1 - x0;
        float dy = y1 - y0;
        int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy))));
        for (int i = 0; i <= steps; i++) {
            int x = (int) Math.floor(x0 + dx * i / steps);
            int y = (int) Math.floor(y0 + dy * i / steps);
            if (world.mat(x, y) == Mat.METHANE) {
                world.put(x, y, Mat.FIRE);
            }
        }
    }

    /**
     * Jumps from a point to the nearest bodies not struck yet, each jump starting from the last body.
     *
     * @param struck ids to leave out; those hit are added
     * @param damage of the shot itself; every jump multiplies it by {@code fade}
     * @param wetKeeps a jump to somebody wet loses nothing
     */
    public void chain(float x, float y, int jumps, float radius, float damage, float fade, boolean wetKeeps, int source,
            Set<Integer> struck) {
        float fromX = x;
        float fromY = y;
        float amount = damage;
        for (int i = 0; i < jumps; i++) {
            EnemyView next = null;
            for (EnemyView e : Foes.near(ctx, fromX, fromY, radius)) {
                if (!struck.contains(e.id()) && Foes.sees(ctx, fromX, fromY, e.body())) {
                    next = e;
                    break;
                }
            }
            if (next == null) {
                return;
            }
            struck.add(next.id());
            float toX = next.body().centerX();
            float toY = next.body().centerY();
            bolt(fromX, fromY, toX, toY);
            amount *= wetKeeps && (next.status() & Status.WET) != 0 ? 1 : fade;
            ctx.targets().damage(next.id(), Damage.of(amount, Damage.Kind.ARC, source));
            fromX = toX;
            fromY = toY;
        }
    }

    /**
     * Puts the conductor at a cell under current: whatever touches it is hit once, the player too.
     *
     * @return cells under current, 0 if the cell does not conduct
     */
    public int electrify(int x, int y, float damage, int source, Set<Integer> struck) {
        int n = spread(x, y);
        if (n == 0) {
            return 0;
        }
        for (int i = 1; i <= VISIBLE_SPARKS && n > 12; i++) {
            int from = queue[(i - 1) * (n - 1) / VISIBLE_SPARKS];
            int to = queue[i * (n - 1) / VISIBLE_SPARKS];
            ctx.events().emit(new GameEvent.Beam("vfx.arc", worldX(from), worldY(from), worldX(to), worldY(to)));
        }
        List<EnemyView> near = Foes.near(ctx, x, y, REACH + 2);
        for (EnemyView e : near) {
            if (!struck.contains(e.id()) && touchesLive(e.body())) {
                struck.add(e.id());
                ctx.targets().damage(e.id(), Damage.of(damage, Damage.Kind.ARC, source));
            }
        }
        if (!struck.contains(TargetGroup.PLAYER) && touchesLive(ctx.player().body())) {
            struck.add(TargetGroup.PLAYER);
            ctx.targets().damage(TargetGroup.PLAYER, Damage.of(damage, Damage.Kind.ARC, source));
        }
        return n;
    }

    public static Set<Integer> nobody() {
        return new HashSet<>();
    }

    private int spread(int x, int y) {
        CellWorld world = ctx.world();
        if (!Materials.is(world.mat(x, y), Materials.CONDUCTS)) {
            return 0;
        }
        if (++mark == Integer.MAX_VALUE) {
            Arrays.fill(live, 0);
            mark = 1;
        }
        liveX = x;
        liveY = y;
        int size = 0;
        int start = REACH * SIDE + REACH;
        live[start] = mark;
        queue[size++] = start;
        for (int i = 0; i < size; i++) {
            int rx = queue[i] % SIDE;
            int ry = queue[i] / SIDE;
            for (int d = 0; d < 4; d++) {
                int nx = rx + (d == 0 ? 1 : d == 1 ? -1 : 0);
                int ny = ry + (d == 2 ? 1 : d == 3 ? -1 : 0);
                int ox = nx - REACH;
                int oy = ny - REACH;
                if (ox * ox + oy * oy > REACH * REACH || live[ny * SIDE + nx] == mark
                        || !Materials.is(world.mat(x + ox, y + oy), Materials.CONDUCTS)) {
                    continue;
                }
                live[ny * SIDE + nx] = mark;
                queue[size++] = ny * SIDE + nx;
            }
        }
        return size;
    }

    private float worldX(int at) {
        return liveX + at % SIDE - REACH + 0.5f;
    }

    private float worldY(int at) {
        return liveY + at / SIDE - REACH + 0.5f;
    }

    /** In or right beside a live cell. */
    private boolean touchesLive(Body b) {
        int x0 = (int) Math.floor(b.x) - 1 - liveX + REACH;
        int y0 = (int) Math.floor(b.y) - 1 - liveY + REACH;
        for (int y = Math.max(0, y0); y <= Math.min(SIDE - 1, y0 + b.h + 1); y++) {
            for (int x = Math.max(0, x0); x <= Math.min(SIDE - 1, x0 + b.w + 1); x++) {
                if (live[y * SIDE + x] == mark) {
                    return true;
                }
            }
        }
        return false;
    }
}
