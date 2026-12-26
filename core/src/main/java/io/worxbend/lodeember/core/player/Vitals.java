package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.Kindle;
import io.worxbend.lodeember.core.combat.StatusSet;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.util.Rng;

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
    /** Damage from materials and effects not reported yet, by cause: a material touched, {@link #ABLAZE}, or one breathed. */
    private final float[] unreported = new float[2 * Mat.MAX + 1];
    private static final int ABLAZE = Mat.MAX;
    private static final int BREATHED = Mat.MAX + 1;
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
            wear(effects.contactDamage() * (hot ? fireTaken * HEAT_SHARE : 1), mat);
        }
        wear(effects.acidDamage() * ACID_SHARE, Mat.ACID);
        float burn = effects.burnDamage() * AFTERBURN * (effects.has(Status.OILED) ? OIL_RELIEF : 1) * fireTaken * (alight > BURNS_DOWN ? EMBERS : 1);
        alight = effects.has(Status.BURNING) ? alight + dt : 0;
        if (ctx.stats().rank("up.ember_heart") > 0) {
            burn = Math.min(burn, barrier + Math.max(0, health - EMBER_HEART_FLOOR));
        }
        wear(burn, ABLAZE);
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
            wear(DROWN * dt, BREATHED + head);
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
    private void wear(float amount, int cause) {
        if (amount > 0 && grace == 0 && !dead()) {
            float less = amount * ctx.damageTaken();
            unreported[cause] += Math.min(less, barrier + health);
            lose(less);
        }
    }

    private void report(float dt) {
        sinceReport += dt;
        if (sinceReport >= REPORT_EVERY && reportAll()) {
            sinceReport = 0;
        }
    }

    /** One event for each cause, the worst last, so that a death is put down to it. False if there was nothing to tell. */
    private boolean reportAll() {
        boolean any = false;
        for (int worst = least(); worst >= 0; worst = least()) {
            float amount = unreported[worst];
            unreported[worst] = 0;
            any = true;
            if (worst == ABLAZE) {
                ctx.events().emit(new GameEvent.PlayerHurt(amount, Damage.Kind.FIRE, "fx.burning", Float.NaN, Float.NaN));
            } else if (worst >= BREATHED) {
                ctx.events().emit(new GameEvent.PlayerHurt(amount, Damage.Kind.DROWNING, Materials.id(worst - BREATHED), Float.NaN, Float.NaN));
            } else {
                touched(worst, amount);
            }
        }
        return any;
    }

    private int least() {
        int at = -1;
        for (int i = 0; i < unreported.length; i++) {
            at = unreported[i] > 0 && (at < 0 || unreported[i] < unreported[at]) ? i : at;
        }
        return at;
    }

    /** Points to the middle of the cells of that material around the body, if they are still there. */
    private void touched(int mat, float amount) {
        float x = 0;
        float y = 0;
        int n = 0;
        int left = (int) Math.floor(body.x);
        int top = (int) Math.floor(body.y);
        for (int yy = top - 2; yy < top + body.h + 2; yy++) {
            for (int xx = left - 2; xx < left + body.w + 2; xx++) {
                if (ctx.world().mat(xx, yy) == mat) {
                    x += xx + 0.5f;
                    y += yy + 0.5f;
                    n++;
                }
            }
        }
        ctx.events().emit(new GameEvent.PlayerHurt(amount, mat == Mat.ACID ? Damage.Kind.ACID : Damage.Kind.FIRE, Materials.id(mat),
                n == 0 ? Float.NaN : x / n, n == 0 ? Float.NaN : y / n));
    }

    void hit(Damage d) {
        EnemyView enemy = null;
        for (EnemyView e : ctx.swarm().living()) {
            enemy = e.id() == d.source() ? e : enemy;
        }
        if (enemy != null) {
            hit(d, enemy.body().centerX(), enemy.body().centerY());
        } else if (d.kind() != Damage.Kind.BLAST && Math.abs(d.pushX()) + Math.abs(d.pushY()) > 1) {
            // A shot whose maker is gone: it pushes away from where it came.
            float far = 40 / (float) Math.sqrt(d.pushX() * d.pushX() + d.pushY() * d.pushY());
            hit(d, body.centerX() - d.pushX() * far, body.centerY() - d.pushY() * far);
        } else if (d.kind() == Damage.Kind.CRUSH) {
            hit(d, body.centerX(), body.y - 20);
        } else {
            hit(d, Float.NaN, Float.NaN);
        }
    }

    /** Whoever a source id belongs to, by its lasting name. */
    private String nameOf(Damage d) {
        int source = d.source();
        if (source == TargetGroup.PLAYER) {
            return "self";
        }
        if (source >= TargetGroup.FIRST_ENEMY) {
            return ctx.swarm().typeOf(source);
        }
        if (source >= TargetGroup.FIRST_STRUCTURE) {
            for (StructureView s : ctx.structures()) {
                if (s.id() == source) {
                    return s.type();
                }
            }
            return null;
        }
        return source < 0 ? Materials.id(-source) : d.kind() == Damage.Kind.CRUSH ? "cave_in" : null;
    }

    private void hit(Damage d, float fromX, float fromY) {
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
                * (d.kind() == Damage.Kind.FIRE ? fireTaken() : 1) * ctx.damageTaken();
        if (amount <= 0) {
            return;
        }
        shield = HIT_PAUSE;
        sinceHit = 0;
        if (amount >= barrier + health) {
            reportAll();
        }
        ctx.events().emit(new GameEvent.PlayerHurt(Math.min(amount, barrier + health), d.kind(), nameOf(d), fromX, fromY));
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
        hit(new Damage(Math.min(worst, b.damage() * share * own), Damage.Kind.BLAST, b.source(), dx * push, dy * push, 0, 0), b.x(), b.y());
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
            reportAll();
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
