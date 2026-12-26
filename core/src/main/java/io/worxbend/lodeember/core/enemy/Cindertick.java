package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Blast;

/** A running bomb. Water makes it a dud. */
final class Cindertick extends Walker {
    private static final int RADIUS = 14;
    private static final int FLAMES = 30;
    private static final float FUSE = 0.5f;
    private static final float TRIGGER = 9;

    private float fuse;

    Cindertick(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "run", health, power);
        shrugOff(Mat.FIRE);
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.WALK;
    }

    @Override
    int immune() {
        return Status.BURNING;
    }

    private boolean dud() {
        return effects.has(Status.WET) || effects.has(Status.FROZEN);
    }

    @Override
    void think() {
        if (dud()) {
            fuse = 0;
            show("dud");
            stalk(def.speed() * 0.5f, 36);
            busy = gap() < 12;
            return;
        }
        if (fuse > 0) {
            busy = true;
            fuse -= DT;
            show("fuse");
            body.vx *= 0.94f;
            fall();
            if (fuse <= 0) {
                kill();
            }
            return;
        }
        show("run");
        stalk(def.speed(), 36);
        boolean near = gap() < TRIGGER && !swarm.preySafe();
        if (near || atStructure(3)) {
            fuse = FUSE;
            cue("sfx.tick_fuse");
        }
    }

    /** Killed or burnt down, it goes off either way. */
    @Override
    void onDeath() {
        if (dud()) {
            cue("vfx.steam");
            return;
        }
        int x = (int) body.centerX();
        int y = (int) body.centerY();
        ctx.blast(new Blast(x, y, RADIUS, 6, def.damage() * power, id, true));
        int lit = 0;
        for (int r = 0; r <= 9 && lit < FLAMES; r++) {
            for (int dy = -r; dy <= r && lit < FLAMES; dy++) {
                for (int dx = -r; dx <= r && lit < FLAMES; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) == r && put(Mat.FIRE, x + dx, y + dy)) {
                        lit++;
                    }
                }
            }
        }
    }

    @Override
    void onHurt(Damage d) {
        // One caught by the blast of another follows at once.
        if (d.kind() == Damage.Kind.BLAST && !dud() && fuse == 0) {
            fuse = 0.15f;
        }
    }
}
