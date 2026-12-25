package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;

/** Comes through the rock, shakes the ground and lunges. Quartz, obsidian and built metal stop it. */
final class Borer extends Climber {
    private static final float IN_ROCK = 30;
    private static final float AIM_RANGE = 46;
    private static final float TELEGRAPH = 0.7f;
    private static final float LUNGE_SPEED = 260;
    private static final float LUNGE = 0.32f;
    private static final float HARDEST = 6;

    private enum Act { TRAVEL, SHAKE, LUNGE, RECOVER }

    private Act act = Act.TRAVEL;
    private float timer;
    private float dx;
    private float dy;
    private boolean landed;
    private float sinceGravel;

    Borer(Swarm swarm, int id, EnemyDef def, float health, float power) {
        super(swarm, id, def, "crawl", health, power);
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.BORE;
    }

    @Override
    void think() {
        timer = Math.max(0, timer - DT);
        switch (act) {
            case TRAVEL -> travel();
            case SHAKE -> shake();
            case LUNGE -> lunge();
            case RECOVER -> {
                busy = true;
                show("crawl");
                rest();
                body.vx *= 0.8f;
                fall();
                if (timer == 0) {
                    act = Act.TRAVEL;
                }
            }
        }
    }

    private void travel() {
        Body prey = ctx.player().body();
        boolean path = route(Nav.Mode.BORE, 5);
        if (path) {
            // Rock is no obstacle, so look past what a ray would stop at.
            ahead();
        } else {
            wayX = prey.centerX();
            wayY = prey.centerY();
        }
        if (!swarm.preySafe() && gap() < AIM_RANGE && clearOfHardRock()) {
            act = Act.SHAKE;
            timer = TELEGRAPH;
            cue("sfx.borer_rumble");
            return;
        }
        if (swim(wayX, wayY, def.speed())) {
            show("crawl");
            return;
        }
        float tx = wayX - body.centerX();
        float ty = wayY - body.centerY();
        int sx = Math.abs(tx) < 2 ? 0 : tx < 0 ? -1 : 1;
        int sy = Math.abs(ty) < 2 ? 0 : ty < 0 ? -1 : 1;
        Jaws.Way way = Jaws.Way.OPEN;
        if (effects.speed() > 0 && blockedTowards(sx, sy)) {
            way = dig(sx, sy, 2, HARDEST, 40);
        }
        if (way == Jaws.Way.DIGGING) {
            show("drill");
            float d = Math.max(1, (float) Math.sqrt(tx * tx + ty * ty));
            body.vx = tx / d * IN_ROCK * effects.speed();
            body.vy = ty / d * IN_ROCK * effects.speed();
            body.onGround = false;
            leaveGravel();
        } else {
            show("crawl");
            crawl(wayX, wayY, def.speed());
            busy = atStructure(3);
            if (busy && bite == 0 && strike(3, def.damage() / 2f, Damage.Kind.MELEE, 0, 0, 0)) {
                bite = 0.8f;
            }
        }
    }

    /** The point a few nodes on, through rock if need be. */
    private void ahead() {
        Nav.Field f = swarm.nav.field(Nav.Mode.BORE);
        Body prey = ctx.player().body();
        int n = f.at(body.centerX(), body.centerY());
        if (!f.reaches(n)) {
            return;
        }
        int at = n;
        for (int k = 0; k < 4; k++) {
            int next = f.next(at, prey.centerX(), prey.centerY());
            if (next < 0) {
                break;
            }
            at = next;
        }
        if (at != n) {
            wayX = f.centerX(at);
            wayY = f.centerY(at);
        }
    }

    /** Only rock that really is in the way gets drilled; a slope is walked. */
    private boolean blockedTowards(int sx, int sy) {
        int x = (int) Math.floor(body.x);
        int y = (int) Math.floor(body.y);
        boolean side = sx != 0;
        if (side) {
            for (int up = 0; up <= (body.onGround ? body.stepUp : 0) && side; up++) {
                side = !ctx.terrain().isFree(x + sx, y - up, body.w, body.h);
            }
        }
        return side || sy != 0 && Math.abs(wayY - body.centerY()) > 5 && !ctx.terrain().isFree(x, y + sy, body.w, body.h);
    }

    private void leaveGravel() {
        sinceGravel += dug();
        while (sinceGravel >= 14) {
            sinceGravel -= 14;
            int x = (int) (body.centerX() - Math.signum(body.vx) * (body.w / 2f + 2)) + swarm.rng.between(-1, 1);
            put(Mat.GRAVEL, x, (int) (body.centerY() - Math.signum(body.vy) * (body.h / 2f + 1)) + swarm.rng.between(-2, 4));
        }
    }

    /** It feels the player through rock, but does not throw itself at what would stop it. */
    private boolean clearOfHardRock() {
        Body prey = ctx.player().body();
        float x = body.centerX();
        float y = body.centerY();
        for (int i = 1; i < 12; i++) {
            float t = i / 12f;
            int m = ctx.world().mat((int) (x + (prey.centerX() - x) * t), (int) (y + (prey.centerY() - y) * t));
            if (Nav.hard(m)) {
                return false;
            }
        }
        return true;
    }

    private void shake() {
        busy = true;
        show("telegraph");
        Body prey = ctx.player().body();
        dx = prey.centerX() - body.centerX();
        dy = prey.centerY() - body.centerY();
        float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
        dx /= d;
        dy /= d;
        body.vx = 0;
        body.vy = holding() ? 0 : body.vy;
        if (!holding()) {
            fall();
        }
        // The ground between it and the player trembles.
        float at = swarm.rng.range(6, Math.max(8, d - 6));
        int x = (int) (body.centerX() + dx * at) + swarm.rng.between(-5, 5);
        int y = (int) (body.centerY() + dy * at) + swarm.rng.between(-5, 5);
        if (Nav.blocked(ctx.world().get(x, y))) {
            ctx.debris().spark(0xa08468ff, x, y, swarm.rng.range(-25, 25), swarm.rng.range(-60, -10), 16);
        }
        if (timer == 0) {
            act = Act.LUNGE;
            timer = LUNGE;
            landed = false;
            body.onGround = false;
            letGo();
            cue("sfx.borer_lunge");
        }
    }

    private void lunge() {
        busy = true;
        show("lunge");
        int sx = Math.abs(dx) < 0.3f ? 0 : dx < 0 ? -1 : 1;
        int sy = Math.abs(dy) < 0.3f ? 0 : dy < 0 ? -1 : 1;
        Jaws.Way way = dig(sx, sy, 6, HARDEST, 400);
        body.vx = dx * LUNGE_SPEED * effects.speed();
        body.vy = dy * LUNGE_SPEED * effects.speed();
        if (!landed && strike(1, def.damage(), Damage.Kind.MELEE, dx * 110, -60, 0)) {
            landed = true;
        }
        if (way == Jaws.Way.SHUT) {
            // Hit something harder than its head.
            cue("sfx.hit_rock");
            cue("vfx.dust");
            body.vx = -dx * 40;
            body.vy = -dy * 40;
            act = Act.RECOVER;
            timer = 1.6f;
        } else if (timer == 0) {
            act = Act.RECOVER;
            timer = landed ? 1.2f : 0.9f;
        }
    }
}
