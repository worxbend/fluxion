package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.Foes;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Yield;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;
import java.util.function.IntConsumer;

/**
 * The drill. It opens a lane as high as the body, near rock first, and trims the rest of its disc with what is left. Some
 * ores answer back: blastspar heats up, dry ember spills lava, rimeglass bursts with cold.
 */
final class Drill {
    static final int REACH = 28;
    /** Half the lane a walking body needs. */
    static final int LANE = 8;
    static final float DAMAGE = 25;
    /** Seconds of drilling that set off dry blastspar. */
    static final float SPAR_HEAT = 1.2f;
    /** Seconds of heat lost per second off the ore. */
    private static final float SPAR_COOLING = 2;
    /** Ore further away than this from the last bite is another vein. */
    private static final int SAME_VEIN = 48;
    /** A blastspar timer from here up is a burning fuse, below it means wet. */
    static final int FUSE = 128;
    static final int EMBER_PER_SPILL = 8;
    static final int LAVA_PER_SPILL = 4;
    static final int RIMEGLASS_PER_BURST = 16;
    private static final int BURST_RADIUS = 10;
    private static final float HIT_EVERY = 0.1f;
    private static final int TRIM = 1 << 28;

    private final RunContext ctx;
    private final Body body;
    private final IntConsumer effects;
    private final Rng rng;
    private final Yield all = new Yield();
    private final Yield one = new Yield();
    private final int[] lastX = new int[Mat.MAX];
    private final int[] lastY = new int[Mat.MAX];
    private int[] order = new int[8192];
    private float sparHeat;
    private int sparX;
    private int sparY;
    private int ember;
    private int rimeglass;
    private float hitWait;

    /** @param effects gives its owner {@link Status} bits: the cold burst reaches his hands */
    Drill(RunContext ctx, Body body, IntConsumer effects) {
        this.ctx = ctx;
        this.body = body;
        this.effects = effects;
        rng = ctx.rng("drill");
    }

    /** Share of the way to setting off the vein being drilled. */
    float heat01() {
        return Math.min(1, sparHeat / SPAR_HEAT);
    }

    void rest(float dt) {
        sparHeat = Math.max(0, sparHeat - SPAR_COOLING * dt);
        hitWait = Math.max(0, hitWait - dt);
    }

    /** @return cells dug */
    int work(Aim aim, float dt) {
        int radius = Math.round(ctx.stats().get(Stat.DRILL_RADIUS));
        float reach = Math.min(aim.distance(), REACH);
        int n = survey(aim, reach, radius);
        all.clear();
        float energy = ctx.stats().get(Stat.DRILL_POWER) * dt;
        boolean spar = false;
        for (int i = 0; i < n && energy > 0; i++) {
            int x = (int) Math.floor(aim.x()) - 64 + (order[i] >>> 7 & 0x7F);
            int y = (int) Math.floor(aim.y()) - 64 + (order[i] & 0x7F);
            int mat = ctx.world().mat(x, y);
            if (mat == Mat.BLASTSPAR && Cell.timer(ctx.world().get(x, y)) == 0) {
                spar = true;
                sparHeat = Math.abs(x - sparX) + Math.abs(y - sparY) > SAME_VEIN ? 0 : sparHeat;
                sparX = x;
                sparY = y;
            }
            one.clear();
            energy = ctx.terrain().dig(x, y, 0, energy, one);
            if (one.cells[mat] > 0) {
                all.cells[mat] += one.cells[mat];
                lastX[mat] = x;
                lastY[mat] = y;
            }
        }
        collect();
        react(spar, dt);
        bite(aim, reach + radius, dt);
        return all.total();
    }

    /** Lists the cells to dig: first the lane from near to far, then the rim of the disc. */
    private int survey(Aim aim, float reach, int radius) {
        CellWorld world = ctx.world();
        int left = (int) Math.floor(aim.x()) - 64;
        int top = (int) Math.floor(aim.y()) - 64;
        int span = Math.min(63, (int) Math.ceil(reach) + radius + 1);
        // Aimed level or up, nothing is cut below the feet: the way ahead stays level, and nobody sinks while drilling
        // at the ceiling. Aimed slightly down, only the lane goes deeper.
        float floor = aim.dy() < 0.35f ? body.footY() : Float.MAX_VALUE;
        int n = 0;
        for (int ry = 64 - span; ry <= 64 + span; ry++) {
            for (int rx = 64 - span; rx <= 64 + span; rx++) {
                int c = world.get(left + rx, top + ry);
                int m = Cell.mat(c);
                if (Materials.DIG_E16[m] == 0 || m == Mat.BUILT_METAL || m == Mat.PLATFORM
                        || m == Mat.BLASTSPAR && Cell.timer(c) >= FUSE) {
                    continue;
                }
                float dx = left + rx + 0.5f - aim.x();
                float dy = top + ry + 0.5f - aim.y();
                float along = dx * aim.dx() + dy * aim.dy();
                float aside = Math.abs(dx * aim.dy() - dy * aim.dx());
                float off = along - Math.clamp(along, 0, reach);
                if (off * off + aside * aside > (radius + 0.5f) * (radius + 0.5f)) {
                    continue;
                }
                boolean lane = aside <= LANE;
                if (top + ry >= floor && (!lane || aim.dy() <= 0)) {
                    continue;
                }
                if (n == order.length) {
                    order = Arrays.copyOf(order, 2 * n);
                }
                order[n++] = (lane ? 0 : TRIM) | (int) (along + 32) << 14 | rx << 7 | ry;
            }
        }
        Arrays.sort(order, 0, n);
        return n;
    }

    /** One pile of loot and one puff of dust per material, where its last cell broke. */
    private void collect() {
        for (int m = 0; m < all.cells.length; m++) {
            if (all.cells[m] > 0) {
                ctx.events().emit(new GameEvent.Dug(m, all.cells[m], lastX[m], lastY[m]));
                if (Materials.is(m, Materials.ORE)) {
                    one.clear();
                    one.cells[m] = all.cells[m];
                    ctx.loot().mined(one, Loot.Method.DRILLED, lastX[m] + 0.5f, lastY[m] + 0.5f);
                }
            }
        }
    }

    private void react(boolean spar, float dt) {
        if (spar) {
            sparHeat += dt;
            if (sparHeat >= SPAR_HEAT - 1e-4f) {
                light();
                sparHeat = 0;
            }
        } else {
            sparHeat = Math.max(0, sparHeat - SPAR_COOLING * dt);
        }
        ember += all.cells[Mat.EMBER];
        for (; ember >= EMBER_PER_SPILL; ember -= EMBER_PER_SPILL) {
            for (int i = 0; i < LAVA_PER_SPILL; i++) {
                ctx.debris().spray(Mat.LAVA, lastX[Mat.EMBER] + 0.5f, lastY[Mat.EMBER] + 0.5f, rng.range(-40, 40),
                        rng.range(-50, 0));
            }
        }
        rimeglass += all.cells[Mat.RIMEGLASS];
        for (; rimeglass >= RIMEGLASS_PER_BURST; rimeglass -= RIMEGLASS_PER_BURST) {
            int x = lastX[Mat.RIMEGLASS];
            int y = lastY[Mat.RIMEGLASS];
            ctx.heat(new HeatZone(x, y, BURST_RADIUS, 4 * BURST_RADIUS * BURST_RADIUS, true));
            effects.accept(Status.CHILLED);
            ctx.events().cue("sfx.freeze", x, y);
            ctx.events().cue("vfx.cold_burst", x, y);
        }
    }

    /** Starts the fuse of the cells round the bit. What is lit can no longer be drilled away. */
    private void light() {
        CellWorld world = ctx.world();
        for (int y = sparY - 5; y <= sparY + 5; y++) {
            for (int x = sparX - 5; x <= sparX + 5; x++) {
                int c = world.get(x, y);
                if (Cell.mat(c) == Mat.BLASTSPAR && Cell.timer(c) == 0) {
                    world.set(x, y, Cell.withTimer(c, 255));
                }
            }
        }
        ctx.events().cue("sfx.blastspar_fizz", sparX, sparY);
    }

    /** Hurts what stands in the bit, ten times a second. */
    private void bite(Aim aim, float reach, float dt) {
        hitWait -= dt;
        if (hitWait > 0) {
            return;
        }
        hitWait += HIT_EVERY;
        for (EnemyView e : Foes.cone(ctx, aim.x(), aim.y(), aim.dx(), aim.dy(), reach, LANE, 0)) {
            ctx.targets().damage(e.id(), Damage.of(DAMAGE * HIT_EVERY, Damage.Kind.MELEE, TargetGroup.PLAYER));
        }
    }
}
