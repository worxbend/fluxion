package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.combat.Foes;
import io.worxbend.lodeember.core.combat.Kindle;
import io.worxbend.lodeember.core.combat.Lightning;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** Level-ups that act on their own when something dies or flies: conductor, exhaust burn, and two overclocks. */
final class Perks {
    static final float CONDUCTOR_DAMAGE = 15;
    static final int CONDUCTOR_JUMPS = 2;
    static final float CONDUCTOR_RADIUS = 60;
    /** Arcs that one kill can lead to in all, those of its victims included. */
    static final int CONDUCTOR_ARCS = 6;
    static final float SHATTER_DAMAGE = 40;
    static final float SHATTER_RADIUS = 30;
    static final float SPILL_DAMAGE = 3;
    static final float SPILL_RADIUS = 20;
    /** Bursts, of ice or of oil, that one kill can lead to in all. */
    static final int SHATTER_BURSTS = 5;
    static final int SLOW_BURN_CELLS = 14;
    static final float EXHAUST_DAMAGE = 40;
    static final int EXHAUST_LENGTH = 24;
    private static final float EXHAUST_EVERY = 0.1f;

    /** What one kill may still set off, shared by everything that dies of it. */
    private static final class Chain {
        int arcs = CONDUCTOR_ARCS;
        int bursts = SHATTER_BURSTS;
    }

    /** @param status of the body when it died @param step 0 for a kill of the player's own */
    private record Death(float x, float y, int status, Chain chain, int step) {}

    private final RunContext ctx;
    private final Body body;
    private final Lightning lightning;
    private final Rng rng;
    /** What died. It has its effect one tick later, because the swarm is still busy when it reports a kill. */
    private List<Death> deaths = new ArrayList<>();
    /** The death whose effect is being dealt out right now, or null: whatever dies meanwhile belongs to its chain. */
    private Death cause;
    private float exhaustWait;

    Perks(RunContext ctx, Body body, Lightning lightning) {
        this.ctx = ctx;
        this.body = body;
        this.lightning = lightning;
        rng = ctx.rng("perks");
        ctx.events().on(GameEvent.EnemyKilled.class, k -> {
            if (has("up.conductor") || has("up.oc_flamer") || has("up.oc_cryo")) {
                deaths.add(new Death(k.x(), k.y(), statusOf(k), cause == null ? new Chain() : cause.chain,
                        cause == null ? 0 : cause.step + 1));
            }
        });
    }

    private boolean has(String card) {
        return ctx.stats().rank(card) > 0;
    }

    /** The dead are still in the list while they are being reported. */
    private int statusOf(GameEvent.EnemyKilled k) {
        for (EnemyView e : ctx.swarm().living()) {
            if (e.health01() <= 0 && e.type().equals(k.type()) && e.body().centerX() == k.x() && e.body().centerY() == k.y()) {
                return e.status();
            }
        }
        return 0;
    }

    void tick(boolean thrusting, float dt) {
        List<Death> due = deaths;
        deaths = new ArrayList<>();
        for (Death d : due) {
            cause = d;
            if (has("up.conductor")) {
                conduct(d);
            }
            if (has("up.oc_cryo") && (d.status & Status.FROZEN) != 0) {
                shatter(d);
            }
            if (has("up.oc_flamer") && (d.status & Status.BURNING) != 0) {
                spill(d);
            }
        }
        cause = null;
        exhaustWait = Math.max(0, exhaustWait - dt);
        if (thrusting && has("up.exhaust_burn")) {
            exhaust();
        }
    }

    /** From a kill, and once more from those it kills, but weaker. Water keeps it as strong as it was. */
    private void conduct(Death d) {
        if (d.step > 1) {
            return;
        }
        List<EnemyView> near = Foes.near(ctx, d.x, d.y, CONDUCTOR_RADIUS);
        for (EnemyView e : near.subList(0, Math.min(CONDUCTOR_JUMPS, near.size()))) {
            if (d.chain.arcs-- <= 0) {
                return;
            }
            lightning.bolt(d.x, d.y, e.body().centerX(), e.body().centerY());
            boolean full = d.step == 0 || (e.status() & Status.WET) != 0;
            ctx.targets().damage(e.id(), Damage.of(full ? CONDUCTOR_DAMAGE : CONDUCTOR_DAMAGE / 2, Damage.Kind.ARC, TargetGroup.PLAYER));
        }
    }

    /** A frozen body flies apart. Those it kills frozen follow a tick later, as long as the chain lasts. */
    private void shatter(Death d) {
        if (d.chain.bursts-- <= 0) {
            return;
        }
        ctx.events().cue("vfx.cold_burst", d.x, d.y);
        ctx.events().cue("sfx.shatter", d.x, d.y);
        for (EnemyView e : Foes.near(ctx, d.x, d.y, SHATTER_RADIUS)) {
            if (Foes.sees(ctx, d.x, d.y, e.body())) {
                ctx.targets().damage(e.id(), new Damage(SHATTER_DAMAGE, Damage.Kind.COLD, TargetGroup.PLAYER,
                        Math.signum(e.body().centerX() - d.x) * 60, -30, Status.CHILLED, 0));
            }
        }
    }

    /** Burning oil on the floor, and a splash of it over those who stand around. */
    private void spill(Death d) {
        for (int i = 0; i < SLOW_BURN_CELLS; i++) {
            ctx.debris().spray(Mat.OIL | Cell.BURNING, d.x, d.y, rng.range(-70, 70), rng.range(-110, 0));
        }
        if (d.chain.bursts-- > 0) {
            for (EnemyView e : Foes.near(ctx, d.x, d.y, SPILL_RADIUS)) {
                if (Foes.sees(ctx, d.x, d.y, e.body())) {
                    ctx.targets().damage(e.id(), new Damage(SPILL_DAMAGE, Damage.Kind.FIRE, TargetGroup.PLAYER, 0, 0, Status.BURNING, 0));
                }
            }
        }
    }

    private void exhaust() {
        float x = body.centerX();
        float y = body.footY();
        ctx.heat(new HeatZone((int) x, (int) y + EXHAUST_LENGTH / 2, EXHAUST_LENGTH / 2, 24, false));
        if (exhaustWait > 0) {
            return;
        }
        exhaustWait = EXHAUST_EVERY;
        for (EnemyView e : Foes.cone(ctx, x, y, 0, 1, EXHAUST_LENGTH, 5, 0.3f)) {
            ctx.targets().damage(e.id(), new Damage(EXHAUST_DAMAGE * EXHAUST_EVERY, Damage.Kind.FIRE, TargetGroup.PLAYER,
                    0, 0, Status.BURNING, 0));
        }
        Kindle.at(ctx.world(), (int) x, (int) y + EXHAUST_LENGTH / 2, 6, 2);
    }
}
