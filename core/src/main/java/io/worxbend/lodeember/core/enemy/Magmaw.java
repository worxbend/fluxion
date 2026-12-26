package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;

/** At home in lava: swims in it, leaps out of it and melts its way through basalt. Water turns it to slow stone. */
final class Magmaw extends Walker {
    private static final float IN_LAVA = 130;
    private static final float HARD_FOR = 4;
    private static final float DRIPS = 12;

    private float hardened;
    private float leap;
    private float leapWait;
    private float drip;
    /** Drops since the last flame, on the floor of the base. */
    private int drops;

    Magmaw(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "swim", health, power);
        shrugOff(Mat.LAVA, Mat.FIRE, Mat.EMBER, Mat.MOLTEN_GOLD);
        leapWait = 1;
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.MAGMA;
    }

    @Override
    int immune() {
        return Status.BURNING;
    }

    @Override
    float weight() {
        return 2;
    }

    @Override
    void think() {
        hardened = Math.max(0, hardened - DT);
        leapWait = Math.max(0, leapWait - DT);
        if (waterIsNear(body) || effects.has(Status.WET) || effects.has(Status.CHILLED)) {
            harden();
            effects.end(Status.WET);
            effects.end(Status.CHILLED);
        }
        Body prey = ctx.player().body();
        float dx = prey.centerX() - body.centerX();
        float dy = prey.centerY() - body.centerY();
        if (bite == 0 && hardened == 0
                && strike(1, def.damage(), Damage.Kind.MELEE, Math.signum(dx) * 90, -50, Status.BURNING)) {
            bite = 0.8f;
        }
        busy = gap() < 3 || atStructure(2);
        if (leap > 0) {
            leap -= DT;
            show("leap");
            fall();
            if (body.onGround || body.submerged > 0.35f && body.vy > 0) {
                leap = 0;
            }
            return;
        }
        float slow = hardened > 0 ? 0.3f : 1;
        boolean lava = body.submerged > 0.35f && body.liquidMat == Mat.LAVA;
        float d = distance(prey.centerX(), prey.centerY());
        if (hardened == 0 && leapWait == 0 && (body.onGround || lava) && effects.speed() > 0 && d > 30 && d < 135 && sees()) {
            leap(dx, dy);
            return;
        }
        show("swim");
        boolean path = route(Nav.Mode.MAGMA, 3);
        if (!path) {
            wayX = prey.centerX();
            wayY = prey.centerY();
        }
        if (lava) {
            float wx = wayX - body.centerX();
            float wy = wayY - body.centerY();
            float w = Math.max(1, (float) Math.sqrt(wx * wx + wy * wy));
            body.vx += Math.clamp(wx / w * IN_LAVA * slow - body.vx, -12, 12);
            body.vy += Math.clamp(wy / w * IN_LAVA * slow - body.vy, -12, 12);
            if ((body.hitLeft || body.hitRight) && body.submerged < 0.9f) {
                body.vy = -140;
            }
        } else {
            head(wayX, wayY, def.speed() * slow, 26, path);
        }
        meltThrough();
        if (hardened > 0 || Math.abs(body.vx) + Math.abs(body.vy) < 6) {
            rest();
        }
        if (hardened == 0 && !lava) {
            drip();
        }
    }

    private void meltThrough() {
        float wx = wayX - body.centerX();
        float wy = wayY - body.centerY();
        int sx = body.hitLeft && wx < 0 ? -1 : body.hitRight && wx > 0 ? 1 : 0;
        boolean roof = wy < -5 && !ctx.terrain().isFree((int) body.x, (int) body.y - 2, body.w, 2);
        int sy = wy > 5 && body.onGround ? 1 : roof ? -1 : 0;
        if ((sx != 0 || sy != 0) && digBasalt(sx, sy, 2, hardened > 0 ? 6 : 30) == Jaws.Way.DIGGING) {
            body.vx = Math.signum(wx) * 30;
            if (sy < 0) {
                body.vy = -30;
                body.onGround = false;
            }
        }
    }

    private void leap(float dx, float dy) {
        float t = 0.35f + Math.abs(dx) / 400;
        body.vx = Math.clamp(dx / t, -230, 230);
        body.vy = Math.clamp(dy / t - GRAVITY * t / 2, -260, 60);
        body.onGround = false;
        leap = 1.2f;
        leapWait = 2.4f;
        cue("sfx.magmaw_leap");
    }

    private void drip() {
        drip += DRIPS * DT;
        if (drip >= 1) {
            drip--;
            float tail = body.centerX() - Math.signum(body.vx) * (body.w / 2f - 1);
            // Lava would lie on the bedrock of the base for good and take the ground from whoever has to hold it.
            boolean home = atBase();
            if (home && ++drops % 3 != 0) {
                return;
            }
            ctx.debris().spray(home ? Mat.FIRE : Mat.LAVA, tail, body.centerY(), swarm.rng.range(-15, 15), swarm.rng.range(-30, 0));
        }
    }

    private boolean atBase() {
        return ctx.layout().inBase(body.centerX(), body.footY());
    }

    private void harden() {
        if (hardened == 0) {
            cue("sfx.sizzle");
            cue("vfx.steam");
        }
        hardened = HARD_FOR;
        leap = 0;
    }

    @Override
    void splash(int cell) {
        super.splash(cell);
        int m = cell & 0xFF;
        if (m == Mat.WATER || m == Mat.CRYO) {
            harden();
        }
    }

    @Override
    void onHurt(Damage d) {
        if (d.kind() == Damage.Kind.COLD) {
            harden();
        }
    }

    @Override
    float toll(Damage.Kind kind, int source) {
        return kind == Damage.Kind.FIRE ? 0 : hardened > 0 ? 2 : 1;
    }

    @Override
    void onDeath() {
        boolean home = atBase();
        if (home) {
            cue("vfx.steam");
            cue("sfx.sizzle");
        }
        for (int i = 0; i < (home ? 4 : 14) && hardened == 0; i++) {
            ctx.debris().spray(home ? Mat.FIRE : Mat.LAVA, body.centerX(), body.centerY(), swarm.rng.range(-70, 70), swarm.rng.range(-120, 0));
        }
    }

    @Override
    int hiddenState() {
        return drops * 31 + Float.floatToIntBits(drip);
    }

    @Override
    public int variant() {
        return hardened > 0 ? 1 : 0;
    }
}
