package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Player;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.combat.Lightning;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import java.util.List;

/**
 * The player. Joins the parts and owns the order they act in: movement, then what the surroundings do to the body, then
 * the hands. Each part keeps its own rules.
 */
public final class Prospector implements Player {
    private static final int HURT_TICKS = 8;
    private static final int LAND_TICKS = 8;
    /** Softer landings than this go unnoticed. */
    private static final float HARD_LANDING = 140;

    private final RunContext ctx;
    private final Body body = new Body(8, 16);
    private final Motion motion;
    private final Vitals vitals;
    private final Arsenal arsenal;
    private final Drill drill;
    private final Satchel satchel;
    private final Siphon siphon;
    private final Perks perks;
    private String utility;
    private float aimX;
    private float aimY;
    private boolean utilityHeld;
    private boolean drilling;
    /** Animation asked for by {@link #pose} for this tick. */
    private String pose;
    private int sinceLanding = LAND_TICKS;
    private String anim = "idle";
    private int animTick;

    public Prospector(RunContext ctx) {
        this.ctx = ctx;
        Lightning lightning = new Lightning(ctx);
        motion = new Motion(ctx, body);
        vitals = new Vitals(ctx, body);
        arsenal = new Arsenal(ctx, new Firing(ctx, body, lightning));
        drill = new Drill(ctx, body, vitals.effects::apply);
        satchel = new Satchel(ctx);
        siphon = new Siphon(ctx);
        perks = new Perks(ctx, body, lightning);
    }

    @Override
    public void tick(PlayerInput in) {
        float dt = RunContext.DT;
        drilling = false;
        if (dead()) {
            animate();
            return;
        }
        aimX = in.aimX();
        aimY = in.aimY();
        // A pose holds feet and tools. Shooting stays possible: cranking a gate draws a crowd.
        PlayerInput moves = pose == null ? in : new PlayerInput(0, aimX, aimY);
        motion.tick(moves, vitals.effects, dt);
        sinceLanding = motion.landed > HARD_LANDING ? 0 : sinceLanding + 1;
        vitals.tick(dt);
        if (!dead()) {
            useHands(in, moves, dt);
            perks.tick(motion.thrusting, dt);
        }
        animate();
        pose = null;
    }

    private void useHands(PlayerInput in, PlayerInput moves, float dt) {
        Aim aim = Aim.of(body, aimX, aimY);
        drilling = moves.is(PlayerInput.DRILL);
        if (drilling) {
            vitals.dug(drill.work(aim, dt));
        } else {
            drill.rest(dt);
        }
        arsenal.tick(in, aim, !drilling, vitals.fury(), dt);
        satchel.tick(dt);
        boolean utilityKey = moves.is(PlayerInput.UTILITY);
        if (utilityKey && !utilityHeld && "tool.satchel".equals(utility)) {
            satchel.press(aim);
        }
        if (utilityKey && "tool.siphon".equals(utility)) {
            siphon.hold(aim, dt);
        } else {
            siphon.release();
        }
        utilityHeld = utilityKey;
    }

    private void animate() {
        String next = dead() ? "die"
                : pose != null ? pose
                : vitals.sinceHit < HURT_TICKS ? "hurt"
                : drilling ? "drill"
                : motion.thrusting ? "fly"
                : !body.onGround ? body.vy < 0 ? "jump" : "fall"
                : Math.abs(body.vx) > 8 ? "run"
                : sinceLanding < LAND_TICKS ? "land" : "idle";
        if (next.equals(anim)) {
            animTick++;
        } else {
            anim = next;
            animTick = 0;
        }
    }

    @Override
    public void heal(float amount) {
        vitals.heal(amount);
    }

    @Override
    public void teleport(int x, int footY) {
        long place = ctx.terrain().nearestFree(x - body.w / 2, footY - body.h, body.w, body.h, 48);
        body.placeFeet(x, footY);
        if (place != Terrain.NOWHERE) {
            body.x = Terrain.unpackX(place);
            body.y = Terrain.unpackY(place);
        }
        motion.settle();
    }

    @Override
    public void shield(float seconds) {
        vitals.shield = Math.max(vitals.shield, seconds);
    }

    @Override
    public void pose(String held) {
        pose = held;
    }

    @Override
    public void equip(int place, String itemId) {
        if (place == 2) {
            utility = itemId == null ? null : Tools.ALL.get(itemId).id();
        } else {
            arsenal.equip(place, itemId);
        }
    }

    @Override
    public void selectWeapon(int place) {
        arsenal.select(place);
    }

    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        return attacker != Team.FRIENDLY && !dead()
                && Sweep.box(body, x0, y0, x1, y1, radius, out) ? PLAYER : NONE;
    }

    @Override
    public void damage(int target, Damage d) {
        if (target == PLAYER) {
            vitals.hit(d);
        }
    }

    @Override
    public void blast(Blast b) {
        vitals.blast(b);
    }

    @Override
    public Body body() {
        return body;
    }

    @Override
    public float health() {
        return vitals.health;
    }

    @Override
    public float maxHealth() {
        return ctx.stats().get(Stat.MAX_HEALTH);
    }

    @Override
    public float air() {
        return vitals.air01();
    }

    @Override
    public float fuel() {
        return motion.fuel / ctx.stats().get(Stat.JET_FUEL);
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
        return vitals.effects.bits();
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
        return arsenal.views();
    }

    @Override
    public int weaponSlot() {
        return arsenal.hand();
    }

    @Override
    public String utility() {
        return utility;
    }

    @Override
    public int utilityAmount() {
        return "tool.satchel".equals(utility) ? satchel.charges() : "tool.siphon".equals(utility) ? siphon.held() : 0;
    }

    @Override
    public int utilityMat() {
        return "tool.siphon".equals(utility) ? siphon.mat() : Mat.AIR;
    }

    @Override
    public float barrier() {
        return vitals.barrier;
    }

    @Override
    public boolean drilling() {
        return drilling;
    }

    @Override
    public float drillHeat() {
        return drill.heat01();
    }

    @Override
    public boolean dead() {
        return vitals.dead();
    }
}
