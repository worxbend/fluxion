package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Flood;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Debris;
import io.worxbend.lodeember.core.phys.Terrain;

/**
 * The Mother Furnace: game-design.md 8.2. Three phases by health; hot plates shrug most damage off until water or cryo
 * cracks them, or until she has to vent.
 */
final class MotherFurnace extends Enemy {
    private static final float HOT = 0.35f;
    private static final float CRACKED = 1.5f;
    private static final float QUENCH = 8;
    private static final float LAST_QUENCH = 10;
    private static final float QUENCH_IMMUNE = 12;
    private static final int QUENCH_CELLS = 200;
    /** Hits of the cryo lance, ten a second, that make three seconds. */
    private static final int COLD_HITS = 30;
    private static final float VENT_EVERY = 22;
    private static final float VENT = 7;
    private static final float LOB_EVERY = 4;
    private static final float LOB_SPEED = 260;
    private static final float LOB_GRAVITY = 0.7f;
    private static final float STOMP_EVERY = 9;
    private static final float BROOD_EVERY = 15;
    private static final int BROOD = 6;
    private static final float BELLOWS_EVERY = 11;
    private static final float INHALE = 2;
    private static final float CONE = 1;
    private static final int CONE_LENGTH = 120;
    private static final float CHARGE_EVERY = 7;
    private static final float CHARGE_WARNING = 0.6f;
    private static final float CHARGE = 1.5f;
    private static final float CHARGE_SPEED = 200;
    private static final int LAVA_RISE = 60;
    private static final int DEATH_TICKS = 90;
    private static final float ALONE = 400;
    /** Shares of her health at which a phase ends. What is broken stays broken: she never heals above one. */
    private static final float[] BORDERS = {1, 0.65f, 0.3f};
    private static final float RECOVERY = 0.002f;
    /** Breaking a phase stops her, and pays at once. */
    private static final float STUNNED = 1.2f;
    private static final int PRIZE_GLIMMER = 25;
    private static final int PRIZE_HEAL = 40;
    /** Contact: seconds between two hits, and after the second, so that nobody at a wall is hit three times in 3 s. */
    private static final float BITE = 1.2f;
    private static final float SECOND_BITE = 1.85f;
    private static final int BITES = 2;
    /** Bites this far apart have nothing to do with each other. */
    private static final float FORGET = 4;
    private static final float RETREAT = 1.5f;
    private static final float RETREAT_SPEED = 80;
    private static final float RETREAT_EVERY = 6;

    /** 18 damage and 40 cells of lava. */
    private static final Projectiles.Spec SLAG = new Projectiles.Spec("shot.slag", LOB_GRAVITY, 4, 360, 18, Damage.Kind.FIRE,
            Status.BURNING, 1.5f, false, 0, 0, 0, Mat.LAVA, 40);
    /** What a stomp shakes off the ceiling. */
    private static final Projectiles.Spec RUBBLE = new Projectiles.Spec("shot.slag", 0.8f, 3, 300, 12, Damage.Kind.CRUSH, 0, 0,
            false, 0, 0, 0, Mat.GRAVEL, 12);

    private enum Act { WALK, LOB, STOMP, INHALE, CONE, WARN, CHARGE }

    private final Place arena;
    private final Debris debris;
    private Act act = Act.WALK;
    private float timer;
    private float lob = 2.5f;
    private float stomp = 6;
    private float brood = 3;
    private float bellows = 5;
    private float charge = 4;
    private float quenched;
    private float quenchImmune;
    /** 1 cracks her. */
    private float cold;
    private float sinceVent;
    private float vent;
    private float lava;
    private int raised;
    private int dir = -1;
    private boolean landed;
    private int phase = 1;
    private int dying;
    private int frozenTurn;
    private float stunned;
    private int bites;
    private float sinceBite;
    private float retreat;
    private float retreatWait;

    MotherFurnace(Swarm swarm, int id, EnemyDef def, float health, Place arena) {
        super(swarm, id, def, "walk", health, 1);
        this.arena = arena;
        debris = ctx.debris();
        body.stepUp = 10;
        body.stepDown = 10;
        shrugOff(Mat.LAVA, Mat.FIRE, Mat.EMBER, Mat.MOLTEN_GOLD, Mat.STEAM);
        cue("sfx.boss_roar");
    }

    @Override
    Nav.Mode mode() {
        return Nav.Mode.OPEN;
    }

    @Override
    int immune() {
        return Status.BURNING | Status.CHILLED | Status.FROZEN;
    }

    @Override
    boolean roams() {
        return false;
    }

    @Override
    boolean solidGhost() {
        return true;
    }

    @Override
    float weight() {
        return 1000;
    }

    @Override
    float teeth() {
        return 0;
    }

    @Override
    boolean dying() {
        return dying > 0;
    }

    // ---- the fight

    @Override
    void think() {
        if (dying > 0) {
            melt();
            return;
        }
        float away = distance(ctx.player().body().centerX(), ctx.player().body().centerY());
        if (away > ALONE) {
            recover();
            act = Act.WALK;
            walkTo(arena.x(), def.speed());
            return;
        }
        while (phaseByHealth() > phase) {
            phase++;
            crack();
        }
        heat();
        if (phase == 3) {
            raiseLava();
        }
        if (body.onGround || body.vy > 0) {
            crush();
        }
        stunned = Math.max(0, stunned - DT);
        sinceBite += DT;
        retreatWait = Math.max(0, retreatWait - DT);
        if (quenched > 0 || vent > 0 || stunned > 0) {
            limp();
            return;
        }
        // What she has begun she ends first.
        if (retreat > 0 && act == Act.WALK) {
            retreat -= DT;
            show("walk");
            move(-side() * RETREAT_SPEED);
            return;
        }
        count();
        switch (act) {
            case WALK -> choose();
            case LOB -> lob();
            case STOMP -> stomp();
            case INHALE -> inhale();
            case CONE -> cone();
            case WARN -> warn();
            case CHARGE -> charge();
        }
        boolean touches = gap() == 0;
        if (act != Act.CHARGE && bite == 0 && strike(0, def.damage() / 2f, Damage.Kind.MELEE, side() * 200, -120, Status.BURNING)) {
            bite = BITE;
            if (touches) {
                bitten();
            }
        }
    }

    /** Who stands with his back to the wall gets a gap to leave by. */
    private void bitten() {
        bites = sinceBite > FORGET ? 1 : bites + 1;
        sinceBite = 0;
        if (bites < BITES) {
            return;
        }
        bites = 0;
        bite = SECOND_BITE;
        if (retreatWait == 0) {
            retreatWait = RETREAT_EVERY;
            retreat = RETREAT;
        }
    }

    private int phaseByHealth() {
        return health > BORDERS[1] * maxHealth ? 1 : health > BORDERS[2] * maxHealth ? 2 : 3;
    }

    /** A phase is broken: a moment to breathe, and something for it. */
    private void crack() {
        cue("sfx.boss_roar");
        cue("vfx.steam");
        act = Act.WALK;
        retreat = 0;
        stunned = STUNNED;
        ctx.loot().drop("res.glimmer", PRIZE_GLIMMER, body.centerX(), body.centerY());
        ctx.player().heal(PRIZE_HEAL);
        ctx.events().cue("vfx.heal", ctx.player().body().centerX(), ctx.player().body().centerY());
    }

    /** Left alone, also when too far away to be simulated. */
    void recover() {
        if (dying == 0) {
            float most = maxHealth * BORDERS[Math.max(phase, phaseByHealth()) - 1];
            health = Math.min(most, health + maxHealth * RECOVERY * DT);
        }
    }

    private float side() {
        return ctx.player().body().centerX() < body.centerX() ? -1 : 1;
    }

    private void count() {
        lob -= DT;
        stomp -= DT;
        if (phase >= 2) {
            brood -= DT;
            bellows -= DT;
        }
        if (phase == 3) {
            charge -= DT;
        }
    }

    private void choose() {
        Body prey = ctx.player().body();
        float dx = prey.centerX() - body.centerX();
        dir = dx < 0 ? -1 : 1;
        if (brood <= 0) {
            brood = BROOD_EVERY;
            brood();
        }
        if (charge <= 0 && phase == 3) {
            charge = CHARGE_EVERY;
            begin(Act.WARN, CHARGE_WARNING);
            cue("sfx.boss_roar");
        } else if (bellows <= 0 && Math.abs(dx) < CONE_LENGTH + 60) {
            bellows = BELLOWS_EVERY;
            begin(Act.INHALE, INHALE);
            cue("sfx.boss_inhale");
        } else if (stomp <= 0) {
            stomp = STOMP_EVERY;
            begin(Act.STOMP, 0.5f);
        } else if (lob <= 0) {
            lob = LOB_EVERY;
            begin(Act.LOB, 0.5f);
        } else {
            walkTo(prey.centerX(), Math.abs(dx) < 50 ? 0 : def.speed());
        }
    }

    private void begin(Act next, float seconds) {
        act = next;
        timer = seconds;
        landed = false;
    }

    private boolean over() {
        timer -= DT;
        if (timer <= 0) {
            act = Act.WALK;
            return true;
        }
        return false;
    }

    private void walkTo(float x, float speed) {
        float dx = x - body.centerX();
        int to = Math.abs(dx) < 4 ? 0 : dx < 0 ? -1 : 1;
        show("walk");
        move(to * speed);
        if (to < 0 ? body.hitLeft : to > 0 && body.hitRight) {
            // A pillar in her way holds for a moment only.
            melt(to);
            dig(to, 0, 6, 20, 90);
        }
        if (to == 0 || speed == 0) {
            rest();
        } else if ((ctx.tick() + id) % 48 == 0) {
            cue("sfx.boss_step");
        }
    }

    /** Quenched lava is obsidian, which nobody bites through: her heat makes basalt of it, or a splinter would hold her for ever. */
    private void melt(int to) {
        int x0 = to < 0 ? (int) Math.floor(body.x) - 2 : (int) Math.floor(body.x) + body.w;
        for (int y = (int) Math.floor(body.y); y <= (int) Math.floor(body.footY()); y++) {
            for (int x = x0; x < x0 + 3; x++) {
                if (ctx.world().mat(x, y) == Mat.OBSIDIAN) {
                    ctx.world().put(x, y, Mat.BASALT);
                }
            }
        }
    }

    /** She keeps to her arena. Liquids do not carry her. */
    private void move(float vx) {
        int edge = arena.w() / 2 - body.w / 2 - 4;
        float x = body.centerX();
        if (x < arena.x() - edge && vx < 0 || x > arena.x() + edge && vx > 0) {
            vx = 0;
        }
        body.vx += Math.clamp(vx - body.vx, -14, 14);
        body.vy = Math.min(body.vy + GRAVITY * DT, MAX_FALL);
    }

    private void lob() {
        show("lob");
        move(0);
        if (!landed && timer < 0.28f) {
            landed = true;
            cue("sfx.boss_lob");
            Body prey = ctx.player().body();
            for (int i = -1; i <= 1; i++) {
                float[] v = Spitter.lob(prey.centerX() + prey.vx * 0.4f + i * 38 - body.centerX(), prey.centerY() - body.y,
                        LOB_SPEED, GRAVITY * LOB_GRAVITY);
                ctx.projectiles().fire(SLAG, Team.HOSTILE, id, body.centerX(), body.y - 4, v[0], v[1]);
            }
        }
        over();
    }

    private void stomp() {
        show("stomp");
        move(0);
        if (!landed && timer < 0.2f) {
            landed = true;
            cue("sfx.boss_step");
            cue("vfx.dust");
            strike(body.x - 40, body.footY() - 26, body.x + body.w + 40, body.footY() + 6, 15, Damage.Kind.MELEE,
                    side() * 140, -140, 0);
            shakeCeiling(phase == 1 ? 4 : 6);
        }
        over();
    }

    private void shakeCeiling(int spots) {
        Body prey = ctx.player().body();
        for (int i = 0; i < spots; i++) {
            float x = i == 0 ? prey.centerX() : arena.x() + swarm.rng.range(-arena.w() / 2f + 20, arena.w() / 2f - 20);
            if (!ctx.terrain().raycast(x, arena.y() - arena.h() / 2f, x, arena.y() - arena.h() - 20f, swarm.hit)) {
                continue;
            }
            Terrain.Hit at = swarm.hit;
            int mat = at.mat;
            if (Nav.hard(mat)) {
                continue;
            }
            // The cells really come loose, so ice from a reservoir falls as ice.
            int x0 = at.x;
            int y0 = at.y;
            for (int y = y0; y > y0 - 6; y--) {
                for (int c = -3; c <= 3; c++) {
                    if (Materials.KIND[ctx.world().mat(x0 + c, y)] == Kind.SOLID && !isOre(ctx.world().mat(x0 + c, y))) {
                        debris.eject(x0 + c, y, swarm.rng.range(-12, 12), swarm.rng.range(0, 40));
                    }
                }
            }
            ctx.projectiles().fire(RUBBLE, Team.HOSTILE, id, x0, y0 + 3, 0, 10);
        }
    }

    private void brood() {
        for (int i = 0; i < BROOD; i++) {
            int x = (int) body.centerX() + (i % 2 == 0 ? -1 : 1) * (body.w / 2 + 8 + i * 6);
            int tick = swarm.spawn("enm.cindertick", x, (int) body.footY() - 4);
            if (tick == TargetGroup.NONE) {
                swarm.spawn("enm.cindertick", (int) body.centerX() + (i - 3) * 10, (int) body.y - 6);
            }
        }
    }

    /** Draws gas, powder and the player towards the mouth. */
    private void inhale() {
        show("inhale");
        move(0);
        float mx = mouthX();
        float my = body.centerY() + 4;
        CellWorld world = ctx.world();
        for (int i = 0; i < 60; i++) {
            int x = (int) (mx + dir * swarm.rng.range(2, CONE_LENGTH));
            int y = (int) (my + swarm.rng.range(-40, 30));
            Kind k = Materials.KIND[world.mat(x, y)];
            if (k == Kind.GAS || k == Kind.POWDER) {
                float dx = mx - x;
                float dy = my - y;
                float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
                debris.eject(x, y, dx / d * 170, dy / d * 170 - 30);
            }
        }
        Body prey = ctx.player().body();
        float dx = prey.centerX() - mx;
        if (dx * dir > 0 && Math.abs(dx) < CONE_LENGTH && Math.abs(prey.centerY() - my) < 60) {
            prey.vx -= dir * 9;
        }
        if (over()) {
            begin(Act.CONE, CONE);
            cue("sfx.boss_cone");
        }
    }

    private float mouthX() {
        return body.centerX() + dir * (body.w / 2f - 2);
    }

    private void cone() {
        show("cone");
        move(0);
        float x = mouthX();
        float y = body.centerY() + 4;
        float length = ctx.terrain().raycast(x, y, x + dir * CONE_LENGTH, y + 6, swarm.hit) ? swarm.hit.dist : CONE_LENGTH;
        ctx.events().emit(new GameEvent.Beam("vfx.flame_cone", x, y, x + dir * length, y + 6));
        for (int at = 20; at < length; at += 34) {
            ctx.heat(new HeatZone((int) (x + dir * at), (int) y + 2, 8 + at / 6, 30, false));
        }
        for (int i = 0; i < 5; i++) {
            float at = swarm.rng.range(4, Math.max(5, length));
            put(Mat.FIRE, (int) (x + dir * at), (int) (y + swarm.rng.range(-1, 1) * (4 + at / 7)));
        }
        Body prey = ctx.player().body();
        float far = (prey.centerX() - x) * dir;
        if (!landed && far > -8 && far < length && Math.abs(prey.centerY() - y) < 10 + far / 6 + prey.h / 2f) {
            landed = true;
            ctx.targets().damage(TargetGroup.PLAYER, new Damage(def.damage(), Damage.Kind.FIRE, id, dir * 120, -40, Status.BURNING, 0));
        }
        over();
    }

    private void warn() {
        show("charge");
        move(-dir * 12);
        if (over()) {
            begin(Act.CHARGE, CHARGE);
        }
    }

    private void charge() {
        show("charge");
        move(dir * CHARGE_SPEED);
        // Pillars do not stop her.
        melt(dir);
        dig(dir, 0, 6, 20, 6000);
        if (!landed && strike(2, def.damage(), Damage.Kind.MELEE, dir * 260, -160, 0)) {
            landed = true;
        }
        boolean wall = dir < 0 ? body.hitLeft || body.centerX() < arena.x() - arena.w() / 2f + 44
                : body.hitRight || body.centerX() > arena.x() + arena.w() / 2f - 44;
        if (wall && timer < CHARGE - 0.3f) {
            cue("sfx.collapse");
            shakeCeiling(5);
            timer = 0;
        }
        over();
    }

    // ---- heat and cold

    private void heat() {
        quenchImmune = Math.max(0, quenchImmune - DT);
        if (quenched > 0) {
            quenched = Math.max(0, quenched - DT);
            if (quenched == 0) {
                quenchImmune = QUENCH_IMMUNE;
                cue("sfx.boss_roar");
            }
            return;
        }
        sinceVent += DT;
        if (vent > 0) {
            vent = Math.max(0, vent - DT);
        } else if (sinceVent >= VENT_EVERY && act == Act.WALK) {
            sinceVent = 0;
            vent = VENT;
            cue("sfx.boss_inhale");
            cue("vfx.steam");
        }
        // What is left lying at her feet stays there and counts once she can be quenched again.
        if (quenchImmune == 0) {
            cold += drink() / (float) QUENCH_CELLS;
            if (cold >= 1) {
                quench();
            }
        }
    }

    /** Water that reaches the plates turns to steam. Flying drops pass through the box in about 15 ticks. */
    private float drink() {
        float cells = 0;
        CellWorld world = ctx.world();
        int x0 = (int) Math.floor(body.x) - 1;
        int y0 = (int) Math.floor(body.y) - 1;
        for (int y = y0; y <= y0 + body.h + 1; y++) {
            for (int x = x0; x <= x0 + body.w + 1; x++) {
                int m = world.mat(x, y);
                if (m == Mat.WATER || m == Mat.CRYO) {
                    cells++;
                    if (swarm.rng.chance(0.25f)) {
                        world.put(x, y, Mat.STEAM);
                    } else {
                        world.set(x, y, 0);
                    }
                }
            }
        }
        for (int i = 0; i < debris.count(); i++) {
            int m = Cell.mat(debris.cell(i));
            if ((m == Mat.WATER || m == Mat.CRYO || m == Mat.ICE) && debris.x(i) >= body.x && debris.x(i) < body.x + body.w
                    && debris.y(i) >= body.y && debris.y(i) < body.footY()) {
                cells += 1 / 15f;
            }
        }
        return cells;
    }

    private void quench() {
        cold = 0;
        quenched = phase == 3 ? LAST_QUENCH : QUENCH;
        vent = 0;
        act = Act.WALK;
        cue("sfx.boss_quench");
        cue("vfx.steam");
        for (int i = 0; i < 40; i++) {
            put(Mat.STEAM, (int) body.x + swarm.rng.below(body.w), (int) body.y - swarm.rng.below(10));
        }
    }

    /** Cracked or venting: she only stands and steams, or drags herself along. */
    private void limp() {
        show("walk");
        boolean cracked = quenched > 0;
        float slow = cracked && quenched < 5 ? def.speed() * 0.4f : 0;
        move(slow == 0 ? 0 : side() * slow);
        if (slow == 0 || frozenTurn++ % 3 != 0) {
            rest();
        }
        if (ctx.tick() % 3 == 0) {
            put(Mat.STEAM, (int) body.x + swarm.rng.below(body.w), (int) body.y - 2);
        }
    }

    @Override
    void onHurt(Damage d) {
        if (d.kind() == Damage.Kind.COLD && quenched == 0 && quenchImmune == 0) {
            cold += 1f / COLD_HITS;
            if (cold >= 1) {
                quench();
            }
        }
    }

    @Override
    float toll(Damage.Kind kind, int source) {
        return source == id ? 0 : quenched > 0 || vent > 0 || stunned > 0 ? CRACKED : HOT;
    }

    // ---- her arena

    /** Loose stuff and thin ledges give way under her. */
    private void crush() {
        if (body.hitLeft && body.vx <= 0 || body.hitRight && body.vx >= 0) {
            int to = body.hitLeft ? -1 : 1;
            // She leans on pillars until they give, which takes her about five seconds.
            boolean leans = act == Act.WALK && quenched == 0 && vent == 0;
            dig(to, 0, 2, leans ? 6 : 1, leans ? 10 : 200);
        }
    }

    private void raiseLava() {
        if (raised >= LAVA_RISE) {
            return;
        }
        lava += DT;
        if (lava >= 1) {
            lava--;
            raised++;
            int x0 = arena.x() - arena.w() / 2;
            Flood.area(ctx.world(), x0, arena.y() - raised, x0 + arena.w(), arena.y() - raised + 1, Mat.LAVA);
        }
    }

    // ---- the end

    @Override
    void die() {
        health = 0;
        dying = 1;
        act = Act.WALK;
        cue("sfx.boss_die");
    }

    /** Turns to basalt from the legs up, then leaves the heart on top. */
    private void melt() {
        show("die");
        move(0);
        busy = true;
        dying++;
        if (dying % 6 == 0) {
            cue("vfx.steam");
        }
        if (dying < DEATH_TICKS) {
            return;
        }
        int left = (int) Math.floor(body.x);
        int foot = (int) Math.floor(body.footY());
        Body p = ctx.player().body();
        int height = body.h * 2 / 3;
        for (int y = foot - height; y < foot; y++) {
            // A slumped heap, narrower towards the top.
            int inset = 4 + (foot - y) * 16 / height;
            for (int x = left + inset; x < left + body.w - inset; x++) {
                boolean player = x >= p.x - 1 && x <= p.x + p.w && y >= p.y - 1 && y <= p.footY();
                if (!player && Materials.KIND[ctx.world().mat(x, y)] != Kind.SOLID) {
                    ctx.world().put(x, y, Mat.BASALT);
                }
            }
        }
        float x = body.centerX();
        float top = foot - height - 4f;
        ctx.loot().drop("res.heartstone", 1, x, top);
        ctx.loot().drop("res.ember", 40, x, top);
        kill();
    }

    @Override
    void bleed(int cells) {
        // Slag, not blood.
        for (int i = 0; i < cells; i++) {
            debris.spark(quenched > 0 ? 0x9fd6f4ff : 0xffa040ff, body.centerX() + swarm.rng.range(-24, 24), body.centerY(),
                    swarm.rng.range(-90, 90), swarm.rng.range(-140, 0), 26);
        }
    }

    boolean inArena(Body b) {
        return Math.abs(b.centerX() - arena.x()) <= arena.w() / 2f && b.footY() <= arena.y() + 8 && b.footY() >= arena.y() - arena.h();
    }

    int phase() {
        return phase;
    }

    @Override
    public int variant() {
        return quenched > 0 ? 1 : vent > 0 || stunned > 0 ? 2 : 0;
    }

    @Override
    int hiddenState() {
        int h = phase * 31 + bites;
        for (float f : new float[] {stunned, sinceBite, retreat, retreatWait, bite}) {
            h = h * 31 + Float.floatToIntBits(f);
        }
        return h;
    }

    @Override
    public boolean facingLeft() {
        return dir < 0;
    }
}
