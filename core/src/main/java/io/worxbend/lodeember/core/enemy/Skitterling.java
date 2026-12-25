package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.phys.Body;

/** Runs on every surface, hops the last bit and chews through soft ground when there is no way round. */
final class Skitterling extends Climber {
    private static final float HOP_RANGE = 24;
    private static final float BITE_EVERY = 0.8f;
    private static final float SOFT = 1.5f;
    private static final float CHEW = 40;

    private float hopping;
    private float hopWait;

    Skitterling(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "run", health, power);
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.CLIMB;
    }

    @Override
    void think() {
        Body prey = ctx.player().body();
        float dx = prey.centerX() - body.centerX();
        float dy = prey.centerY() - body.centerY();
        hopWait = Math.max(0, hopWait - DT);
        if (bite == 0 && strike(2, def.damage(), Damage.Kind.MELEE, Math.signum(dx) * 40, -20, 0)) {
            bite = BITE_EVERY;
            cue("sfx.skitter_bite");
        }
        busy = gap() < 3 || atStructure(2);
        if (hopping > 0) {
            hopping -= DT;
            fall();
            if (body.onGround || body.hitLeft || body.hitRight) {
                hopping = 0;
            }
            return;
        }
        if (gap() < HOP_RANGE && gap() > 1 && hopWait == 0 && effects.speed() > 0 && sees()) {
            float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
            body.vx = dx / d * 170 * effects.speed();
            body.vy = Math.min(dy / d * 170, 0) - 70;
            body.onGround = false;
            hopping = 0.5f;
            hopWait = swarm.rng.range(0.7f, 1.3f);
            letGo();
            show("hop");
            return;
        }
        boolean path = route(Nav.Mode.CLIMB, holding() ? 2 : 1);
        if (!path) {
            wayX = prey.centerX();
            wayY = prey.centerY();
        }
        if (swim(wayX, wayY, def.speed())) {
            show("run");
            return;
        }
        if (!path && holding() && !swarm.preySafe()) {
            boolean flat = Math.abs(dx) > Math.abs(dy);
            Jaws.Way way = dig(flat ? sign(dx) : 0, flat ? 0 : sign(dy), 2, SOFT, CHEW * DT);
            if (way == Jaws.Way.DIGGING) {
                show("chew");
                busy = true;
                body.vx = flat ? sign(dx) * 12 : 0;
                body.vy = flat ? body.vy : sign(dy) * 12;
                return;
            }
        }
        show("run");
        crawl(wayX, wayY, def.speed());
        if (Math.abs(body.vx) + Math.abs(body.vy) < 25) {
            rest();
        } else if ((ctx.tick() + id * 7) % 48 == 0 && gap() < 150) {
            ctx.events().emit(new io.worxbend.lodeember.core.api.GameEvent.Cue("sfx.skitter_run", body.centerX(), body.centerY(), 0.4f));
        }
    }

    private static int sign(float v) {
        return v < 0 ? -1 : 1;
    }

    @Override
    void onDeath() {
        cue("sfx.skitter_die");
    }
}
