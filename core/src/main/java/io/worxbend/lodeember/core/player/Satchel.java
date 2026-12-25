package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;

/** Three charges to throw; once one sticks, the next press sets off all that stick. */
final class Satchel {
    static final int CHARGES = 3;
    static final float RETURN_SECONDS = 20;
    static final int RADIUS = 26;
    private static final float DAMAGE = 100;
    private static final float POWER = 40;
    private static final float THROW = 210;
    /** Ten minutes: a charge waits as long as anyone could want. */
    private static final int LIFE = 36_000;

    private final RunContext ctx;
    private int charges = CHARGES;
    private float waited;

    Satchel(RunContext ctx) {
        this.ctx = ctx;
    }

    int charges() {
        return charges;
    }

    void tick(float dt) {
        if (charges == CHARGES) {
            return;
        }
        waited += dt;
        if (waited >= RETURN_SECONDS) {
            waited = 0;
            charges++;
        }
    }

    void press(Aim aim) {
        if (ctx.projectiles().detonate(TargetGroup.PLAYER) > 0) {
            ctx.events().cue("sfx.satchel_beep", aim.x(), aim.y());
            return;
        }
        if (charges == 0) {
            ctx.events().cue("sfx.ui_deny", aim.x(), aim.y());
            return;
        }
        charges--;
        int radius = Math.round(RADIUS * ctx.stats().get(Stat.BLAST_RADIUS));
        ctx.projectiles().fire(new Projectiles.Spec("shot.satchel", 0.8f, 2, LIFE, DAMAGE, Damage.Kind.BLAST, 0, 0, true,
                0, radius, POWER, Mat.AIR, 0), Team.FRIENDLY, TargetGroup.PLAYER, aim.atX(4), aim.atY(4),
                aim.dx() * THROW, aim.dy() * THROW - 30);
        ctx.events().cue("sfx.satchel_throw", aim.x(), aim.y());
    }
}
