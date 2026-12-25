package io.worxbend.lodeember.core.enemy;

/** Something on legs that stays on the floor, falls and jumps. */
abstract class Walker extends Enemy {
    private static final float GRIP = 9;

    Walker(Swarm swarm, int id, EnemyDef def, String anim, float health, float power) {
        super(swarm, id, def, anim, health, power);
    }

    /** Follows the path to the player, or simply his direction if there is none. True while on a path. */
    final boolean stalk(float speed, int jump) {
        boolean path = route(mode(), 3);
        if (!path) {
            wayX = ctx.player().body().centerX();
            wayY = ctx.player().body().centerY();
        }
        head(wayX, wayY, speed, jump, path);
        return path;
    }

    /** One tick towards a point, jumping what is in the way. */
    final void head(float x, float y, float speed, int jump, boolean path) {
        if (swim(x, y, speed)) {
            return;
        }
        float dx = x - body.centerX();
        int dir = Math.abs(dx) < 2 ? 0 : dx < 0 ? -1 : 1;
        if (path && wayDown && body.onGround && Math.abs(dx) < 8) {
            dir = overEdge(dir);
        }
        walk(dir, speed);
        if (!body.onGround || effects.speed() == 0) {
            return;
        }
        boolean blocked = dir < 0 ? body.hitLeft : dir > 0 && body.hitRight;
        boolean ditch = dir != 0 && !(path && wayDown) && y < body.footY() + 4 && noFloor(dir);
        if (path && wayUp && wayRise > 0) {
            jump(Math.min(jump, wayRise + 10), dir * speed);
        } else if (blocked || ditch) {
            jump(Math.min(jump, blocked ? Math.max(18, wayRise + 10) : 14), dir * speed);
        }
    }

    final void walk(int dir, float speed) {
        float goal = dir * speed * effects.speed();
        body.vx += Math.clamp(goal - body.vx, -GRIP, GRIP);
        fall();
    }

    final void jump(float height, float vx) {
        body.vy = -(float) Math.sqrt(2 * GRAVITY * height);
        body.vx = vx * effects.speed();
        body.onGround = false;
    }

    /** The way leads down right here, but one side still rests on the edge: off it goes on the other side. */
    private int overEdge(int dir) {
        int half = body.w / 2;
        boolean left = !ctx.terrain().isFree((int) body.x, (int) body.footY(), half, 1);
        boolean right = !ctx.terrain().isFree((int) body.x + half, (int) body.footY(), half, 1);
        return left == right ? dir : left ? 1 : -1;
    }

    private boolean noFloor(int dir) {
        int x = (int) (dir > 0 ? body.x + body.w + 2 : body.x - 6);
        return ctx.terrain().isFree(x, (int) body.footY(), 4, 12);
    }
}
