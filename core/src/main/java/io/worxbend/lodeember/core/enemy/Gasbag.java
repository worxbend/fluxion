package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;

/** Drifts above the player and fills the room with methane. Any flame sets it off. */
final class Gasbag extends Enemy {
    private static final int ABOVE = 50;
    private static final float LEAK_RANGE = 150;
    private static final float LEAK = 20;
    private static final float BURST_DAMAGE = 35;
    private static final int BURST_RADIUS = 24;
    /** What comes out of one that is shot without being lit. */
    private static final int LAST_BREATH = 60;

    private float lit;
    private float gas;
    private boolean flash;

    Gasbag(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "drift", health, power);
        body.stepUp = 0;
        body.stepDown = 0;
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.FLY;
    }

    @Override
    float teeth() {
        return 0;
    }

    @Override
    void think() {
        if (lit > 0) {
            busy = true;
            lit -= DT;
            show("lit");
            body.vx *= 0.9f;
            body.vy *= 0.9f;
            if (lit <= 0) {
                kill();
            }
            return;
        }
        if (effects.has(Status.BURNING)) {
            light();
            return;
        }
        Body prey = ctx.player().body();
        float hoverY = prey.y - ABOVE;
        float x = prey.centerX();
        float y = hoverY;
        boolean overhead = distance(prey.centerX(), hoverY) < 130 && sees();
        if (!overhead) {
            if (route(Nav.Mode.FLY, 4)) {
                x = wayX;
                y = wayY;
            }
        } else if (!ctx.terrain().isFree((int) body.x, (int) body.y - 3, body.w, 3)) {
            // Low ceiling: slide along below it.
            y = body.centerY() + 2;
        }
        float dx = x - body.centerX();
        float dy = y - body.centerY();
        float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
        float speed = Math.min(def.speed(), d * 2) * effects.speed();
        float bob = (float) StrictMath.sin((ctx.tick() + id * 13) * 0.06) * 5;
        body.vx += Math.clamp(dx / d * speed - body.vx, -1.5f, 1.5f);
        body.vy += Math.clamp(dy / d * speed + bob - body.vy, -1.5f, 1.5f);
        body.onGround = false;
        busy = overhead;
        boolean near = distance(prey.centerX(), prey.centerY()) < LEAK_RANGE && !swarm.preySafe();
        show(near ? "leak" : "drift");
        if (near) {
            leak();
        }
    }

    private void leak() {
        gas += LEAK * DT;
        if ((ctx.tick() + id) % 50 == 0) {
            cue("sfx.gasbag_leak");
        }
        while (gas >= 1) {
            gas--;
            put(Mat.METHANE, (int) body.x + swarm.rng.between(-2, body.w + 1), (int) body.footY() + swarm.rng.between(0, 3));
        }
    }

    private void light() {
        if (lit <= 0) {
            lit = 0.35f;
            flash = true;
        }
    }

    @Override
    void onHurt(Damage d) {
        boolean flame = d.kind() == Damage.Kind.FIRE || d.kind() == Damage.Kind.ARC || d.kind() == Damage.Kind.BLAST;
        flash |= flame;
        if (flame) {
            light();
        }
    }

    @Override
    void onDeath() {
        cue("sfx.gasbag_pop");
        int x = (int) body.centerX();
        int y = (int) body.centerY();
        if (flash || effects.has(Status.BURNING)) {
            ctx.blast(new Blast(x, y, BURST_RADIUS, 5, BURST_DAMAGE * power, id, true));
            return;
        }
        int out = 0;
        for (int i = 0; i < 300 && out < LAST_BREATH; i++) {
            out += put(Mat.METHANE, x + swarm.rng.between(-8, 8), y + swarm.rng.between(-8, 8)) ? 1 : 0;
        }
    }
}
