package io.worxbend.lodeember.core.enemy;

/** Something that clings to floors, walls and ceilings alike. */
abstract class Climber extends Enemy {
    /** px between body and rock at which the legs still reach. */
    private static final int GRIP = 6;
    /** Seconds it keeps going without a hold, enough to get round a corner. */
    private static final float SWING = 0.22f;

    /** Points further away than this are where the player is, not a step on a path. */
    private static final float FAR = 40;
    private static final float SCALE = 2;

    /** Where up is: away from the surface it is on. */
    private int nx;
    private int ny = -1;
    private int hold = GRIP + 1;
    private float swinging;
    private int bump;
    private float scaling;
    private boolean scaleUp;

    Climber(Swarm swarm, int id, EnemyDef def, String anim, float health, float power) {
        super(swarm, id, def, anim, health, power);
    }

    /** Moves along the surface towards a point. */
    final void crawl(float x, float y, float speed) {
        feel();
        speed *= effects.speed();
        float dx = x - body.centerX();
        float dy = y - body.centerY();
        float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
        dx /= d;
        dy /= d;
        boolean holds = hold <= GRIP;
        swinging = holds ? 0 : swinging + DT;
        if (swinging > SWING) {
            nx = 0;
            ny = -1;
            body.vx += Math.clamp(dx * speed - body.vx, -10, 10);
            fall();
            return;
        }
        float away = dx * nx + dy * ny;
        boolean wall = holds && nx != 0 && away < 0;
        scaling = wall ? Math.max(0, scaling - DT) : 0;
        if (wall && (Math.abs(y - body.centerY()) > 3 || d > FAR)) {
            // Into the wall: up or down it at full speed. With no near point to go to it stays with its choice for a
            // while, or it would turn round halfway over the top.
            if (scaling == 0 || d <= FAR) {
                scaleUp = dy < 0.3f;
                scaling = SCALE;
            }
            dx = 0;
            dy = d <= FAR ? Math.signum(dy) : scaleUp ? -1 : 1;
        } else if (!holds || Math.abs(away) > 0.75f) {
            body.vx = dx * speed;
            body.vy = dy * speed;
            body.onGround &= dy >= 0;
            return;
        }
        int along = -ny * dx + nx * dy >= 0 ? 1 : -1;
        int tx = -ny * along;
        int ty = nx * along;
        if (barred(tx, ty)) {
            bump = 3;
        }
        if (bump > 0) {
            // Up and over whatever is in the way.
            bump--;
            body.vx = nx * speed;
            body.vy = ny * speed;
            body.onGround = false;
        } else {
            float press = hold > 1 ? 50 : ny < 0 ? 20 : 0;
            body.vx = tx * speed - nx * press;
            body.vy = ty * speed - ny * press;
        }
    }

    /** Steps on a floor are the terrain's business, all others are climbed. */
    private boolean barred(int dx, int dy) {
        int x = (int) Math.floor(body.x) + dx;
        int y = (int) Math.floor(body.y) + dy;
        if (ctx.terrain().isFree(x, y, body.w, body.h)) {
            return false;
        }
        if (dy == 0 && ny < 0 && body.onGround) {
            for (int up = 1; up <= body.stepUp; up++) {
                if (ctx.terrain().isFree(x, y - up, body.w, body.h)) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Finds the nearest surface, staying with the current one unless another is clearly closer. */
    private void feel() {
        int x = (int) Math.floor(body.x);
        int y = (int) Math.floor(body.y);
        int floor = reach(x, y + body.h, body.w, 1, 0, 1);
        int left = reach(x - 1, y, 1, body.h, -1, 0);
        int right = reach(x + body.w, y, 1, body.h, 1, 0);
        int ceiling = reach(x, y - 1, body.w, 1, 0, -1);
        int now = ny < 0 ? floor : nx > 0 ? left : nx < 0 ? right : ceiling;
        int best = Math.min(Math.min(floor, ceiling), Math.min(left, right));
        if (now > best + 1 || now > GRIP) {
            hold = best;
            nx = best == floor || best != left && best != right ? 0 : best == left ? 1 : -1;
            ny = best == floor || best > GRIP ? -1 : nx != 0 ? 0 : 1;
        } else {
            hold = now;
        }
    }

    private int reach(int x, int y, int w, int h, int dx, int dy) {
        for (int d = 0; d < GRIP; d++) {
            if (!ctx.terrain().isFree(x + dx * d, y + dy * d, w, h)) {
                return d + 1;
            }
        }
        return GRIP + 1;
    }

    final void letGo() {
        nx = 0;
        ny = -1;
        swinging = SWING;
    }

    final boolean holding() {
        return hold <= GRIP;
    }

    @Override
    public final int upX() {
        return nx;
    }

    @Override
    public final int upY() {
        return ny;
    }

    @Override
    public boolean facingLeft() {
        // On a wall or ceiling the picture is turned, so the way it looks turns with it.
        float along = -ny * body.vx + nx * body.vy;
        return Math.abs(along) > 4 ? along < 0 : ctx.player().body().centerX() < body.centerX() != ny > 0;
    }
}
