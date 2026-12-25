package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;

/** Keeps its distance and lobs acid that eats the floor from under you. */
final class Spitter extends Walker {
    private static final float NEAR = 90;
    private static final float FAR = 160;
    private static final float RELOAD = 2.2f;
    private static final float INHALE = 0.4f;
    private static final float SPIT = 0.14f;
    private static final float SHOT_SPEED = 235;
    private static final float SHOT_GRAVITY = 0.6f;

    private final Projectiles.Spec blob;
    private float reload;
    private float inhale;
    private float spit;

    Spitter(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "walk", health, power);
        shrugOff(Mat.ACID);
        reload = 0.6f + swarm.rng.unit();
        blob = new Projectiles.Spec("shot.acid", SHOT_GRAVITY, 2, 240, def.damage() * power, Damage.Kind.ACID,
                Status.CORRODED, 0, false, 0, 0, 0, Mat.ACID, 30);
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.WALK;
    }

    @Override
    int immune() {
        return Status.CORRODED;
    }

    @Override
    void think() {
        reload = Math.max(0, reload - DT);
        Body prey = ctx.player().body();
        float dx = prey.centerX() - body.centerX();
        float d = distance(prey.centerX(), prey.centerY());
        boolean sees = d < FAR + 60 && sees();
        if (inhale > 0) {
            busy = true;
            inhale -= DT;
            show("inhale");
            walk(0, 0);
            if (inhale <= 0) {
                spit(dx, prey.centerY() - mouthY());
            }
            return;
        }
        if (spit > 0) {
            busy = true;
            spit -= DT;
            show("spit");
            walk(0, 0);
            return;
        }
        show("walk");
        if (!sees || d > FAR) {
            stalk(def.speed(), 30);
        } else {
            busy = true;
            if (d < NEAR) {
                // Backs off, but not into a corner for ever.
                int away = dx < 0 ? 1 : -1;
                head(body.centerX() + away * 30, body.centerY(), def.speed() * 1.2f, 24, false);
            } else {
                walk(0, 0);
                rest();
            }
            if (reload == 0 && effects.speed() > 0) {
                reload = RELOAD;
                inhale = INHALE;
                cue("sfx.spitter_inhale");
            }
        }
        if (bite == 0 && atStructure(3) && strike(3, def.damage(), Damage.Kind.ACID, 0, 0, 0)) {
            busy = true;
            bite = 1;
        }
    }

    private float mouthY() {
        return body.y + 3;
    }

    private void spit(float dx, float dy) {
        spit = SPIT;
        cue("sfx.spitter_spit");
        float[] v = lob(dx + ctx.player().body().vx * 0.25f, dy, SHOT_SPEED, GRAVITY * SHOT_GRAVITY);
        ctx.projectiles().fire(blob, Team.HOSTILE, id, body.centerX(), mouthY(), v[0], v[1]);
    }

    /** Speed that carries a shot to a point by the flatter of the two arcs, or as far as it can. */
    static float[] lob(float dx, float dy, float speed, float gravity) {
        float x = Math.max(1, Math.abs(dx));
        float v2 = speed * speed;
        // dy grows downward: the target height above the mouth is -dy.
        float root = v2 * v2 - gravity * (gravity * x * x + 2 * -dy * v2);
        double angle = root < 0 ? Math.PI / 4 : StrictMath.atan2(v2 - (float) Math.sqrt(root), gravity * x);
        return new float[] {Math.signum(dx == 0 ? 1 : dx) * speed * (float) StrictMath.cos(angle),
            -speed * (float) StrictMath.sin(angle)};
    }

    @Override
    void onDeath() {
        for (int i = 0; i < 8; i++) {
            ctx.debris().spray(Mat.ACID, body.centerX(), body.centerY(), swarm.rng.range(-60, 60), swarm.rng.range(-90, 0));
        }
    }

    @Override
    public boolean facingLeft() {
        return Math.abs(body.vx) > 4 && !busy ? body.vx < 0 : ctx.player().body().centerX() < body.centerX();
    }
}
