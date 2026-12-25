package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.StatusSet;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;

/** Walking, jumping, the jetpack and getting unstuck, by game-design.md 2.1. */
final class Motion {
    static final float GRAVITY = 520;
    static final float MAX_FALL = 280;
    static final float JUMP = 165;
    static final float THRUST = 860;
    static final float MAX_RISE = 125;
    private static final float GROUND_ACCEL = 900;
    private static final float GROUND_DECEL = 1100;
    private static final float SLIPPERY = 0.25f;
    static final float COYOTE = 0.10f;
    static final float BUFFER = 0.10f;
    private static final float REGEN_DELAY = 0.25f;
    private static final float REGEN_GROUND = 1.6f;
    private static final float REGEN_AIR = 0.35f;
    /** Share of the box in liquid from which the liquid rules apply. */
    private static final float SWIMS = 0.35f;
    /** How fast a liquid brakes a body that falls into it, px/s2. */
    private static final float DRAG = 1500;
    private static final int UNSTUCK_REACH = 12;
    /** Steps closer together than this sound like a stumble. */
    private static final int STEP_TICKS = 15;

    private final RunContext ctx;
    private final Body body;
    float fuel;
    boolean thrusting;
    /** Downward speed at the moment of landing, 0 in every other tick. */
    float landed;
    private boolean jumpHeld;
    /** Rising from a jump that can still be cut short. */
    private boolean jumping;
    /** The tank ran dry with the key held: it takes a new press to start again. */
    private boolean dry;
    private float sinceGround;
    private float sincePress = 1;
    private float sinceThrust = 1;
    /** The last press fired the jet, so it only counts as a jump as well while the key is still down. */
    private boolean pressUsed;
    private int walked;
    private float freeX;
    private float freeY;

    Motion(RunContext ctx, Body body) {
        this.ctx = ctx;
        this.body = body;
        fuel = ctx.stats().get(Stat.JET_FUEL);
    }

    /** Forgets speed and place, after a teleport. */
    void settle() {
        freeX = body.x;
        freeY = body.y;
        body.onGround = false;
        jumping = false;
        thrusting = false;
        sinceGround = 1;
        sincePress = 1;
    }

    void tick(PlayerInput in, StatusSet effects, float dt) {
        boolean swims = body.submerged > SWIMS;
        float slow = (swims ? 0.6f : 1) * effects.speed();
        walk(in, slow, dt);
        rise(in, swims, effects.has(Status.CHILLED), dt);
        body.dropThrough = in.is(PlayerInput.DOWN);
        boolean flying = !body.onGround;
        float falling = body.vy;
        ctx.terrain().move(body, dt);
        landed = flying && body.onGround ? Math.max(0, falling) : 0;
        if (landed > 60) {
            ctx.events().cue("sfx.land", body.centerX(), body.footY());
        }
        escapeRock();
        footsteps();
    }

    private void walk(PlayerInput in, float slow, float dt) {
        int dir = (in.is(PlayerInput.RIGHT) ? 1 : 0) - (in.is(PlayerInput.LEFT) ? 1 : 0);
        float goal = dir * ctx.stats().get(Stat.WALK_SPEED) * slow;
        float rate;
        if (!body.onGround) {
            rate = ctx.stats().get(Stat.AIR_ACCEL);
        } else if (dir != 0) {
            rate = GROUND_ACCEL;
        } else {
            rate = GROUND_DECEL * (Materials.is(body.groundMat, Materials.SLIPPERY) ? SLIPPERY : 1);
        }
        body.vx += Math.clamp(goal - body.vx, -rate * dt, rate * dt);
    }

    private void rise(PlayerInput in, boolean swims, boolean chilled, float dt) {
        boolean jump = in.is(PlayerInput.JUMP);
        boolean pressed = jump && !jumpHeld;
        jumpHeld = jump;
        dry &= jump;
        sincePress = pressed ? 0 : sincePress + dt;
        pressUsed &= !pressed;
        sinceGround = body.onGround ? 0 : sinceGround + dt;
        float gravity = swims ? GRAVITY * 0.35f : GRAVITY;
        float limit = swims ? 0.6f : 1;
        boolean wasThrusting = thrusting;
        thrusting = false;
        if (sincePress <= BUFFER && sinceGround <= COYOTE && (jump || !pressUsed)) {
            // Half a tick of gravity ahead, so that the arc is as high as the formula says at any tick rate.
            body.vy = -JUMP * limit - gravity * dt / 2;
            body.onGround = false;
            jumping = true;
            sincePress = 1;
            sinceGround = 1;
            ctx.events().cue("sfx.jump", body.centerX(), body.footY());
        } else if (jump && !dry && !body.onGround && fuel > 0 && (pressed || wasThrusting || body.vy >= 0)) {
            thrusting = true;
            pressUsed = true;
            jumping = false;
            burn(gravity, limit, dt);
        }
        if (jumping && !jump) {
            body.vy *= 0.5f;
        }
        jumping &= jump && body.vy < 0;
        if (thrusting) {
            sinceThrust = 0;
            return;
        }
        if (!body.onGround) {
            fall(gravity, MAX_FALL * limit, dt);
        }
        sinceThrust += dt;
        if (sinceThrust > REGEN_DELAY) {
            float refill = (body.onGround ? REGEN_GROUND : REGEN_AIR) * (chilled ? 0.5f : 1);
            fuel = Math.min(ctx.stats().get(Stat.JET_FUEL), fuel + refill * dt);
        }
    }

    /** Thrust and gravity in one step, so that the top speed is the one in the design. Never brakes a faster rise. */
    private void burn(float gravity, float limit, float dt) {
        body.vy = Math.max(body.vy - (THRUST - gravity) * dt, Math.min(body.vy + gravity * dt, -MAX_RISE * limit));
        fuel -= dt;
        // A last sliver would only make a hiccup.
        if (fuel < dt / 2) {
            fuel = 0;
            dry = true;
            ctx.events().cue("sfx.jet_empty", body.centerX(), body.centerY());
        }
    }

    private void fall(float gravity, float top, float dt) {
        float speed = body.vy + gravity * dt;
        body.vy = speed <= top ? speed : Math.max(top, Math.min(speed, body.vy - DRAG * dt));
    }

    /**
     * Rock that appeared around the body (lava that set, water that froze) moves it to the nearest free spot. If there is
     * none, the rock gives way; if it cannot, the body goes back to where it last was free.
     */
    private void escapeRock() {
        int x = (int) Math.floor(body.x);
        int y = (int) Math.floor(body.y);
        if (!inRock(x, y)) {
            freeX = body.x;
            freeY = body.y;
            return;
        }
        long place = ctx.terrain().nearestFree(x, y, body.w, body.h, UNSTUCK_REACH);
        if (place != Terrain.NOWHERE) {
            body.x = Terrain.unpackX(place);
            body.y = Terrain.unpackY(place);
        } else if (!clear(x, y)) {
            body.x = freeX;
            body.y = freeY;
            body.vx = 0;
            body.vy = 0;
        }
    }

    private boolean inRock(int left, int top) {
        for (int y = top; y < top + body.h; y++) {
            for (int x = left; x < left + body.w; x++) {
                if (rock(ctx.world().mat(x, y))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean rock(int mat) {
        return Materials.KIND[mat] == Kind.SOLID && !Materials.is(mat, Materials.ONE_WAY);
    }

    /** False if something in the box may not be removed. */
    private boolean clear(int left, int top) {
        boolean all = true;
        for (int y = top; y < top + body.h; y++) {
            for (int x = left; x < left + body.w; x++) {
                int mat = Cell.mat(ctx.world().get(x, y));
                if (mat == Mat.BUILT_METAL || Materials.is(mat, Materials.INDESTRUCTIBLE)) {
                    all = false;
                } else if (rock(mat)) {
                    ctx.world().set(x, y, 0);
                }
            }
        }
        return all;
    }

    private void footsteps() {
        walked = body.onGround && Math.abs(body.vx) > 20 ? walked + 1 : STEP_TICKS - 4;
        if (walked >= STEP_TICKS) {
            walked = 0;
            ctx.events().cue("sfx.step", body.centerX(), body.footY());
        }
    }
}
