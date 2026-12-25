package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;

/** A slow wall of ice. Hard to hurt from the front unless it has been heated; freezes its way across lakes. */
final class Rimeback extends Walker {
    private static final float SLAM_RANGE = 20;
    private static final float REAR = 21 / 60f;
    private static final float SLAM = 10 / 60f;
    private static final float THAWED = 6;
    private static final float TURN = 0.7f;
    private static final float ARMOUR = 0.3f;
    private static final int FROST = 16;

    private boolean left;
    private float turning;
    private float rear;
    private float slam;
    private float wait;
    private float thawed;

    Rimeback(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "walk", health, power);
        body.stepUp = 6;
        left = true;
        shrugOff(Mat.CRYO);
    }

    @Override
    Nav.Mode mode() {
        return widest();
    }

    @Override
    int immune() {
        return Status.CHILLED | Status.FROZEN;
    }

    @Override
    float weight() {
        return 4;
    }

    @Override
    void think() {
        thawed = Math.max(0, thawed - DT);
        wait = Math.max(0, wait - DT);
        if (effects.has(Status.BURNING) || body.touches(Mat.LAVA) || body.touches(Mat.FIRE)) {
            melt();
        }
        if (thawed == 0) {
            freezeWater();
        }
        if (rear > 0) {
            busy = true;
            rear -= DT;
            show("rear");
            walk(0, 0);
            if (rear <= 0) {
                slam = SLAM;
                crash();
            }
            return;
        }
        if (slam > 0) {
            busy = true;
            slam -= DT;
            show("slam");
            walk(0, 0);
            return;
        }
        Body prey = ctx.player().body();
        boolean want = Math.abs(body.vx) > 8 || !body.onGround ? wayX < body.centerX() : prey.centerX() < body.centerX();
        turning = want != left ? turning + DT : 0;
        if (turning >= TURN) {
            left = want;
            turning = 0;
        }
        show("walk");
        boolean ahead = prey.centerX() < body.centerX() == left;
        boolean near = gap() < SLAM_RANGE && ahead && !swarm.preySafe();
        if (wait == 0 && effects.speed() > 0 && body.onGround && (near || atStructure(6))) {
            rear = REAR;
            return;
        }
        boolean path = stalk(want == left ? def.speed() : def.speed() * 0.3f, 20);
        busy = gap() < SLAM_RANGE;
        shoulder(path);
        if (Math.abs(body.vx) < 4) {
            rest();
        }
    }

    /** Breaks ice and stone that has it wedged. */
    private void shoulder(boolean path) {
        int dir = body.hitLeft ? -1 : body.hitRight ? 1 : 0;
        if (dir != 0 && (!path || !wayUp)) {
            dig(dir, 0, 2, 3, 220 * DT);
        }
    }

    private void crash() {
        wait = 1.4f;
        cue("sfx.rimeback_slam");
        cue("vfx.dust");
        float x0 = left ? body.x - 24 : body.x + body.w - 6;
        float side = left ? -1 : 1;
        strike(x0, body.y - 6, x0 + 30, body.footY() + 6, def.damage(), Damage.Kind.MELEE, side * 160, -110, Status.CHILLED);
        for (int i = 0; i < 5; i++) {
            ctx.debris().spark(0xbfe4ffff, body.centerX() + side * 14, body.footY() - 2, side * swarm.rng.range(20, 120),
                    swarm.rng.range(-110, -20), 22);
        }
    }

    private void freezeWater() {
        // A firm sheet to stand on first.
        int foot = (int) Math.floor(body.footY());
        for (int x = (int) body.x - 5; x < body.x + body.w + 5; x++) {
            for (int y = foot; y < foot + 3; y++) {
                freeze(x, y);
            }
        }
        for (int i = 0; i < 40; i++) {
            int dx = swarm.rng.between(-FROST, FROST);
            int dy = swarm.rng.between(-FROST, FROST);
            if (dx * dx + dy * dy <= FROST * FROST) {
                freeze((int) body.centerX() + dx, (int) body.footY() + dy);
            }
        }
        if (body.submerged > 0.2f) {
            // Rises through the ice it makes instead of being locked in.
            body.vy = -40;
            body.onGround = false;
        }
    }

    private void freeze(int x, int y) {
        boolean inside = x >= body.x - 1 && x <= body.x + body.w && y >= body.y && y < Math.floor(body.footY());
        Body p = ctx.player().body();
        boolean player = x >= p.x - 1 && x <= p.x + p.w && y >= p.y && y < p.y + p.h;
        if (!inside && !player && ctx.world().mat(x, y) == Mat.WATER) {
            ctx.world().put(x, y, Mat.ICE);
        }
    }

    private void melt() {
        if (thawed == 0) {
            cue("vfx.steam");
        }
        thawed = THAWED;
    }

    @Override
    void onHurt(Damage d) {
        if (d.kind() == Damage.Kind.FIRE) {
            melt();
        }
    }

    @Override
    float toll(Damage.Kind kind, int source) {
        if (thawed > 0 || kind == Damage.Kind.FIRE || kind == Damage.Kind.ACID || kind == Damage.Kind.CRUSH) {
            return 1;
        }
        Body from = swarm.bodyOf(source);
        if (from == null) {
            return 1;
        }
        float dx = from.centerX() - body.centerX();
        float dy = Math.abs(from.centerY() - body.centerY());
        return dx < 0 == left && dy <= 2 * Math.abs(dx) ? ARMOUR : 1;
    }

    @Override
    public int variant() {
        return thawed > 0 ? 1 : 0;
    }

    @Override
    public boolean facingLeft() {
        return left;
    }
}
