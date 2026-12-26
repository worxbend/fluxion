package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.Kindle;
import io.worxbend.lodeember.core.combat.StatusSet;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;

/** Health, air, effects, the rock shield and revives, by game-design.md 2.2 and 2.3. */
final class Vitals {
    static final float HIT_PAUSE = 0.75f;
    static final float DROWN = 8;
    /** Out of trouble for this long, the player gets back on their feet: up to this share of health, this much a second. */
    static final float SECOND_WIND_AFTER = 4;
    static final float SECOND_WIND_SHARE = 0.5f;
    static final float SECOND_WIND = 4;
    static final int CAVE_IN_CELLS = 30;
    static final float CAVE_IN = 20;
    static final int CELLS_PER_BARRIER = 200;
    static final int MAX_BARRIER = 25;
    /** Burning or corroding on after leaving the flames or the acid hurts a player less than it hurts an enemy. */
    private static final float AFTERBURN = 0.6f;
    private static final float ACID_SHARE = 0.4f;
    /** Touching lava, flames or embers: enough to jump out again and remember it. */
    private static final float HEAT_SHARE = 0.6f;
    /** A fire on the player burns down: after this many seconds without a break it only does {@link #EMBERS} of its damage. */
    private static final float BURNS_DOWN = 3;
    private static final float EMBERS = 0.4f;
    private static final float LEAST_FIRE = 0.2f;
    /** Chance per tick to light something touched. Higher, and the player keeps relighting themself. */
    private static final float SPREAD = 0.05f;
    /** Oil doubles how fast others burn, and makes it half as bad again for the player. */
    private static final float OIL_RELIEF = 0.75f;
    /** No single blast takes more than this share of full health: bad luck may hurt, but it needs a second mistake to kill. */
    private static final float WORST_BLAST = 0.3f;
    private static final float AIR_REFILL = 1.5f;
    private static final float EMBER_HEART_FLOOR = 15;
    private static final float REVIVE_HEALTH = 0.4f;
    private static final float REVIVE_GRACE = 2;
    private static final float REPORT_EVERY = 0.5f;
    private static final float BLAST_PUSH = 160;
    private static final int REARM_TICKS = 15;

    private final RunContext ctx;
    private final Body body;
    private final Rng rng;
    final StatusSet effects = new StatusSet(false);
    float health;
    float barrier;
    /** Seconds in which hits do nothing. */
    float shield;
    /** Ticks since the last hit, for the hurt pose. */
    int sinceHit = 1000;
    private float air;
    /** Seconds the player has been burning without a break. */
    private float alight;
    /** Seconds since anything hurt. */
    private float unhurt;
    /** Seconds after a revive in which nothing hurts at all. */
    private float grace;
    private int revived;
    private int barrierCells;
    private int calmTicks = REARM_TICKS;
    /** Damage from materials and effects not reported yet, by kind. */
    private final float[] unreported = new float[Damage.Kind.values().length];
    private float sinceReport;

    Vitals(RunContext ctx, Body body) {
        this.ctx = ctx;
        this.body = body;
        rng = ctx.rng("vitals");
        health = ctx.stats().get(Stat.MAX_HEALTH);
        air = ctx.stats().get(Stat.AIR_SECONDS);
    }

    boolean dead() {
        return health <= 0;
    }

    float air01() {
        return Math.clamp(air / ctx.stats().get(Stat.AIR_SECONDS), 0, 1);
    }

    void tick(float dt) {
        shield = Math.max(0, shield - dt);
        grace = Math.max(0, grace - dt);
        sinceHit++;
        health = Math.min(health, ctx.stats().get(Stat.MAX_HEALTH));
        if (body.touches(Mat.WATER) && ctx.layout().tierAt((int) body.centerX(), (int) body.centerY()) == 3) {
            effects.apply(Status.CHILLED);
        }
        secondWind(dt);
        materials(dt);
        breathe(dt);
        caveIn();
        spreadFire();
        report(dt);
    }

    private void secondWind(float dt) {
        unhurt += dt;
        float goal = SECOND_WIND_SHARE * ctx.stats().get(Stat.MAX_HEALTH);
        if (unhurt >= SECOND_WIND_AFTER && health < goal && !dead()) {
            health = Math.min(goal, health + SECOND_WIND * dt);
        }
    }

    private void materials(float dt) {
        effects.tick(body, dt);
        float fireTaken = fireTaken();
        int mat = effects.contactMat();
        boolean hot = Materials.is(mat, Materials.HOT);
        if (mat != Mat.STEAM || ctx.stats().rank("up.iron_lungs") == 0) {
            wear(effects.contactDamage() * (hot ? fireTaken * HEAT_SHARE : 1), Damage.Kind.FIRE);
        }
        wear(effects.acidDamage() * ACID_SHARE, Damage.Kind.ACID);
        float burn = effects.burnDamage() * AFTERBURN * (effects.has(Status.OILED) ? OIL_RELIEF : 1) * fireTaken * (alight > BURNS_DOWN ? EMBERS : 1);
        alight = effects.has(Status.BURNING) ? alight + dt : 0;
        if (ctx.stats().rank("up.ember_heart") > 0) {
            burn = Math.min(burn, barrier + Math.max(0, health - EMBER_HEART_FLOOR));
        }
        wear(burn, Damage.Kind.FIRE);
    }

    /** Heat protection from the base and from cards adds up, but nobody becomes fireproof. */
    private float fireTaken() {
        return Math.max(LEAST_FIRE, ctx.stats().get(Stat.FIRE_TAKEN));
    }

    private void breathe(float dt) {
        float full = ctx.stats().get(Stat.AIR_SECONDS);
        int head = ctx.world().mat((int) Math.floor(body.centerX()), (int) Math.floor(body.y) + 2);
        boolean filtered = head == Mat.SMOKE && ctx.stats().rank("up.iron_lungs") > 0;
        if (!Materials.is(head, Materials.CHOKES) || filtered) {
            air = Math.min(full, Math.max(0, air) + full / AIR_REFILL * dt);
            return;
        }
        // Runs below zero to count the seconds between two gasps.
        boolean gasp = air > 0 && air <= dt || air <= -1;
        air = air <= -1 ? 0 : air - dt;
        if (air <= 0) {
            wear(DROWN * dt, Damage.Kind.DROWNING);
        }
        if (gasp) {
            ctx.events().cue("sfx.drown_tick", body.centerX(), body.y);
        }
    }

    /** One hit per collapse: the pour has to stop before it can hurt again. */
    private void caveIn() {
        if (body.fallingCells < CAVE_IN_CELLS) {
            calmTicks++;
            return;
        }
        if (calmTicks >= REARM_TICKS) {
            hit(Damage.of(CAVE_IN, Damage.Kind.CRUSH, TargetGroup.NONE));
        }
        calmTicks = 0;
    }

    /** A burning body lights what it brushes against. */
    private void spreadFire() {
        if (effects.has(Status.BURNING) && rng.chance(SPREAD)) {
            int x = (int) body.x + rng.between(-1, body.w);
            int y = (int) body.y + rng.between(-1, body.h);
            Kindle.at(ctx.world(), x, y, 1, 1);
        }
    }

    /** Damage that ignores the pause between hits. */
    private void wear(float amount, Damage.Kind kind) {
        if (amount > 0 && grace == 0 && !dead()) {
            unreported[kind.ordinal()] += amount;
            lose(amount);
        }
    }

    private void report(float dt) {
        sinceReport += dt;
        if (sinceReport < REPORT_EVERY) {
            return;
        }
        float sum = 0;
        int most = 0;
        for (int i = 0; i < unreported.length; i++) {
            sum += unreported[i];
            most = unreported[i] > unreported[most] ? i : most;
        }
        if (sum > 0) {
            ctx.events().emit(new GameEvent.PlayerHurt(sum, Damage.Kind.values()[most]));
            Arrays.fill(unreported, 0);
            sinceReport = 0;
        }
    }

    void hit(Damage d) {
        // A chill without a blow, as from a cold burst, is no hit: it asks for no pause and is not stopped by one.
        if (d.amount() <= 0 && !dead() && grace == 0) {
            effects.apply(d.status(), d.statusSeconds());
        }
        if (dead() || shield > 0 || d.amount() <= 0) {
            return;
        }
        effects.apply(d.status(), d.statusSeconds());
        body.vx += d.pushX();
        body.vy += d.pushY();
        if (d.pushY() < 0) {
            body.onGround = false;
        }
        float amount = d.amount() * effects.taken(d.kind())
                * (d.kind() == Damage.Kind.FIRE ? fireTaken() : 1);
        if (amount <= 0) {
            return;
        }
        shield = HIT_PAUSE;
        sinceHit = 0;
        ctx.events().emit(new GameEvent.PlayerHurt(amount, d.kind()));
        lose(amount);
    }

    void blast(Blast b) {
        float share = Sweep.blastShare(body, b);
        if (share <= 0) {
            return;
        }
        float own = b.source() == TargetGroup.PLAYER ? ctx.stats().get(Stat.SELF_BLAST) : 1;
        float dx = body.centerX() - b.x();
        float dy = body.centerY() - b.y();
        float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
        float push = BLAST_PUSH * share / d;
        float worst = WORST_BLAST * ctx.stats().get(Stat.MAX_HEALTH);
        hit(new Damage(Math.min(worst, b.damage() * share * own), Damage.Kind.BLAST, b.source(), dx * push, dy * push, 0, 0));
    }

    private void lose(float amount) {
        unhurt = 0;
        float held = Math.min(barrier, amount);
        barrier -= held;
        health = Math.max(0, health - (amount - held));
        if (!dead()) {
            return;
        }
        if (revived < Math.round(ctx.stats().get(Stat.REVIVES))) {
            revive();
        } else {
            ctx.events().cue("sfx.death", body.centerX(), body.centerY());
            ctx.events().emit(new GameEvent.PlayerDied());
        }
    }

    private void revive() {
        revived++;
        health = REVIVE_HEALTH * ctx.stats().get(Stat.MAX_HEALTH);
        air = ctx.stats().get(Stat.AIR_SECONDS);
        effects.end(Status.BURNING);
        effects.end(Status.OILED);
        effects.end(Status.CORRODED);
        grace = REVIVE_GRACE;
        shield = Math.max(shield, REVIVE_GRACE);
        ctx.swarm().repel((int) body.centerX(), (int) body.centerY(), 60);
        ctx.events().cue("sfx.revive", body.centerX(), body.centerY());
        ctx.events().cue("vfx.revive", body.centerX(), body.centerY());
    }

    /** Rock dug with the drill builds up the rock shield. */
    void dug(int cells) {
        if (ctx.stats().rank("up.rock_shield") == 0) {
            return;
        }
        barrierCells += cells;
        barrier = Math.min(MAX_BARRIER, barrier + barrierCells / CELLS_PER_BARRIER);
        barrierCells %= CELLS_PER_BARRIER;
    }

    void heal(float amount) {
        if (!dead()) {
            health = Math.min(ctx.stats().get(Stat.MAX_HEALTH), health + amount);
        }
    }

    /** Factor on the player's weapon damage from effects. */
    float fury() {
        return effects.has(Status.BURNING) && ctx.stats().rank("up.ember_heart") > 0 ? 1.4f : 1;
    }
}
