package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.Player;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.combat.StatusSet;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.phys.Yield;
import java.util.ArrayList;
import java.util.List;

/**
 * Baseline player: walk, jump, jetpack, drill and a plain rivet shot.
 *
 * <p>Still to do (player workstream): coyote time and jump buffer, air, fire resistance, revives, magazines and the
 * other weapons and tools.
 */
public final class Prospector implements Player {
    private static final float GRAVITY = 520;
    private static final float MAX_FALL = 280;
    private static final float JUMP = 165;
    private static final float THRUST = 860;
    private static final float MAX_RISE = 125;
    private static final float GROUND_ACCEL = 900;
    private static final float GROUND_DECEL = 1100;
    private static final int DRILL_REACH = 28;
    /** Where the bit starts to bite, the edge of the body. */
    private static final int DRILL_START = 4;
    private static final Projectiles.Spec RIVET = new Projectiles.Spec("shot.rivet", 0, 1, 30, 9, Damage.Kind.BULLET, 0,
            0, false, 4, 0, 0, Mat.AIR, 0);

    private final RunContext ctx;
    private final Body body = new Body(8, 16);
    private final Yield dug = new Yield();
    private final StatusSet effects = new StatusSet(false);
    private final String[] weapons = {"wpn.rivet_gun", null};
    private String utility;
    private int slot;
    private float health;
    private float fuel;
    private float sinceThrust;
    private float shield;
    private float cooldown;
    private float aimX;
    private float aimY;
    private boolean jumpHeld;
    private boolean thrusting;
    private boolean drilling;
    private String anim = "idle";
    private int animTick;

    public Prospector(RunContext ctx) {
        this.ctx = ctx;
        health = ctx.stats().get(Stat.MAX_HEALTH);
        fuel = ctx.stats().get(Stat.JET_FUEL);
    }

    @Override
    public void tick(PlayerInput in) {
        if (dead()) {
            return;
        }
        float dt = RunContext.DT;
        shield = Math.max(0, shield - dt);
        cooldown = Math.max(0, cooldown - dt);
        aimX = in.aimX();
        aimY = in.aimY();
        walk(in, dt);
        fly(in, dt);
        body.dropThrough = in.is(PlayerInput.DOWN);
        ctx.terrain().move(body, dt);
        suffer(effects.tick(body, dt));
        useHands(in, dt);
        animate();
    }

    private void walk(PlayerInput in, float dt) {
        int dir = (in.is(PlayerInput.RIGHT) ? 1 : 0) - (in.is(PlayerInput.LEFT) ? 1 : 0);
        float top = ctx.stats().get(Stat.WALK_SPEED) * (body.submerged > 0.35f ? 0.6f : 1) * effects.speed();
        float goal = dir * top;
        float rate = !body.onGround ? ctx.stats().get(Stat.AIR_ACCEL) : dir == 0 ? GROUND_DECEL : GROUND_ACCEL;
        float change = rate * dt;
        body.vx += Math.clamp(goal - body.vx, -change, change);
    }

    private void fly(PlayerInput in, float dt) {
        boolean jump = in.is(PlayerInput.JUMP);
        boolean pressed = jump && !jumpHeld;
        float gravity = body.submerged > 0.35f ? GRAVITY * 0.35f : GRAVITY;
        thrusting = false;
        if (pressed && body.onGround) {
            body.vy = -JUMP;
            body.onGround = false;
            ctx.events().cue("sfx.jump", body.centerX(), body.footY());
        } else if (jump && !body.onGround && fuel > 0 && (pressed || body.vy >= 0 || sinceThrust < 0.1f)) {
            thrusting = true;
            sinceThrust = 0;
            fuel = Math.max(0, fuel - dt);
            body.vy = Math.max(body.vy - THRUST * dt, Math.min(body.vy, -MAX_RISE));
        } else if (!jump && jumpHeld && body.vy < 0 && sinceThrust > 0.1f) {
            body.vy *= 0.5f;
        }
        if (!thrusting) {
            sinceThrust += dt;
            if (sinceThrust > 0.25f) {
                float refill = body.onGround ? 1.6f : 0.35f;
                fuel = Math.min(ctx.stats().get(Stat.JET_FUEL), fuel + refill * dt);
            }
        }
        if (!body.onGround) {
            body.vy = Math.min(body.vy + gravity * dt, MAX_FALL);
        }
        jumpHeld = jump;
    }

    private void useHands(PlayerInput in, float dt) {
        float cx = body.centerX();
        float cy = body.centerY();
        float dx = aimX - cx;
        float dy = aimY - cy;
        float d = Math.max(0.01f, (float) Math.sqrt(dx * dx + dy * dy));
        drilling = in.is(PlayerInput.DRILL);
        if (drilling) {
            dug.clear();
            int radius = Math.round(ctx.stats().get(Stat.DRILL_RADIUS));
            // Aimed level, the hole ends at the feet, so the way ahead stays level and high enough to walk through.
            float fromY = body.footY() - radius;
            float end = Math.min(d, DRILL_REACH);
            float energy = ctx.stats().get(Stat.DRILL_POWER) * dt;
            int x = 0;
            int y = 0;
            // Sweeps outwards, so a near wall is opened before anything behind it.
            for (float at = Math.min(DRILL_START, end); energy > 0; at += 2) {
                x = (int) Math.floor(cx + dx / d * Math.min(at, end));
                y = (int) Math.floor(fromY + dy / d * Math.min(at, end));
                energy = ctx.terrain().dig(x, y, radius, energy, dug);
                if (at >= end) {
                    break;
                }
            }
            for (int m = 0; m < dug.cells.length; m++) {
                if (dug.cells[m] > 0) {
                    ctx.events().emit(new GameEvent.Dug(m, dug.cells[m], x, y));
                }
            }
            ctx.loot().mined(dug, Loot.Method.DRILLED, x, y);
        }
        if (in.is(PlayerInput.FIRE) && !drilling && cooldown == 0) {
            cooldown = 1 / (6 * ctx.stats().get(Stat.FIRE_RATE));
            ctx.projectiles().fire(RIVET, Team.FRIENDLY, PLAYER, cx + dx / d * 8, cy + dy / d * 8, dx / d * 520, dy / d * 520);
            ctx.events().cue("sfx.rivet_shot", cx, cy);
        }
    }

    private void animate() {
        String next = drilling ? "drill"
                : thrusting ? "fly"
                : !body.onGround ? body.vy < 0 ? "jump" : "fall"
                : Math.abs(body.vx) > 8 ? "run" : "idle";
        if (next.equals(anim)) {
            animTick++;
        } else {
            anim = next;
            animTick = 0;
        }
    }

    @Override
    public void heal(float amount) {
        if (!dead()) {
            health = Math.min(maxHealth(), health + amount);
        }
    }

    @Override
    public void teleport(int x, int footY) {
        long place = ctx.terrain().nearestFree(x - body.w / 2, footY - body.h, body.w, body.h, 48);
        body.placeFeet(x, footY);
        if (place != Terrain.NOWHERE) {
            body.x = Terrain.unpackX(place);
            body.y = Terrain.unpackY(place);
        }
    }

    @Override
    public void shield(float seconds) {
        shield = Math.max(shield, seconds);
    }

    @Override
    public void pose(String held) {
        // Baseline: not shown yet.
    }

    @Override
    public void equip(int place, String itemId) {
        if (place == 2) {
            utility = itemId == null ? null : Tools.ALL.get(itemId).id();
        } else {
            weapons[place] = itemId == null ? null : Weapons.ALL.get(itemId).id();
        }
    }

    @Override
    public void selectWeapon(int place) {
        if (weapons[place] != null) {
            slot = place;
        }
    }

    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        return attacker != Team.FRIENDLY && !dead()
                && Sweep.box(body, x0, y0, x1, y1, radius, out) ? PLAYER : NONE;
    }

    @Override
    public void damage(int target, Damage d) {
        if (target != PLAYER || dead() || shield > 0) {
            return;
        }
        effects.apply(d.status(), d.statusSeconds());
        body.vx += d.pushX();
        body.vy += d.pushY();
        shield = 0.5f;
        ctx.events().emit(new GameEvent.PlayerHurt(d.amount(), d.kind()));
        suffer(d.amount());
    }

    private void suffer(float amount) {
        if (amount > 0 && !dead()) {
            health = Math.max(0, health - amount);
            if (dead()) {
                ctx.events().emit(new GameEvent.PlayerDied());
            }
        }
    }

    @Override
    public void blast(Blast b) {
        float share = Sweep.blastShare(body, b);
        if (share > 0) {
            float own = b.source() == PLAYER ? ctx.stats().get(Stat.SELF_BLAST) : 1;
            damage(PLAYER, Damage.of(b.damage() * share * own, Damage.Kind.BLAST, b.source()));
        }
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public float health() {
        return health;
    }

    @Override
    public float maxHealth() {
        return ctx.stats().get(Stat.MAX_HEALTH);
    }

    @Override
    public float air() {
        return 1;
    }

    @Override
    public float fuel() {
        return fuel / ctx.stats().get(Stat.JET_FUEL);
    }

    @Override
    public float aimX() {
        return aimX;
    }

    @Override
    public float aimY() {
        return aimY;
    }

    @Override
    public int status() {
        return effects.bits();
    }

    @Override
    public String anim() {
        return anim;
    }

    @Override
    public int animTick() {
        return animTick;
    }

    @Override
    public boolean facingLeft() {
        return aimX < body.centerX();
    }

    @Override
    public List<WeaponView> weapons() {
        List<WeaponView> views = new ArrayList<>();
        for (String id : weapons) {
            views.add(id == null ? null : new WeaponView(id, Weapons.ALL.get(id).magazine(), Weapons.ALL.get(id).magazine(), 0));
        }
        return views;
    }

    @Override
    public int weaponSlot() {
        return slot;
    }

    @Override
    public String utility() {
        return utility;
    }

    @Override
    public int utilityAmount() {
        return 0;
    }

    @Override
    public boolean drilling() {
        return drilling;
    }

    @Override
    public boolean dead() {
        return health <= 0;
    }
}
