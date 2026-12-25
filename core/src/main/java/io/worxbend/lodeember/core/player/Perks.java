package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.combat.Foes;
import io.worxbend.lodeember.core.combat.Kindle;
import io.worxbend.lodeember.core.combat.Lightning;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;

/** Level-ups that act on their own: {@code up.conductor} and {@code up.exhaust_burn}. */
final class Perks {
    static final float CONDUCTOR_DAMAGE = 15;
    static final int CONDUCTOR_JUMPS = 2;
    static final float CONDUCTOR_RADIUS = 60;
    static final float EXHAUST_DAMAGE = 40;
    static final int EXHAUST_LENGTH = 24;
    private static final float EXHAUST_EVERY = 0.1f;

    private final RunContext ctx;
    private final Body body;
    private final Lightning lightning;
    /** Places of kills. They arc one tick later, because the swarm is still busy when it reports a kill. */
    private List<GameEvent.EnemyKilled> kills = new ArrayList<>();
    private float exhaustWait;

    Perks(RunContext ctx, Body body, Lightning lightning) {
        this.ctx = ctx;
        this.body = body;
        this.lightning = lightning;
        ctx.events().on(GameEvent.EnemyKilled.class, e -> {
            if (ctx.stats().rank("up.conductor") > 0) {
                kills.add(e);
            }
        });
    }

    void tick(boolean thrusting, float dt) {
        List<GameEvent.EnemyKilled> due = kills;
        kills = new ArrayList<>();
        for (GameEvent.EnemyKilled k : due) {
            conduct(k.x(), k.y());
        }
        exhaustWait = Math.max(0, exhaustWait - dt);
        if (thrusting && ctx.stats().rank("up.exhaust_burn") > 0) {
            exhaust();
        }
    }

    private void conduct(float x, float y) {
        List<EnemyView> near = Foes.near(ctx, x, y, CONDUCTOR_RADIUS);
        for (EnemyView e : near.subList(0, Math.min(CONDUCTOR_JUMPS, near.size()))) {
            lightning.bolt(x, y, e.body().centerX(), e.body().centerY());
            ctx.targets().damage(e.id(), Damage.of(CONDUCTOR_DAMAGE, Damage.Kind.ARC, TargetGroup.PLAYER));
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
