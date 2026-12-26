package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.StatusSet;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.phys.Yield;

/**
 * What all enemies share: health, effects, knockback, cave-ins, getting out of rubble and burrowing when stuck. How one
 * moves and attacks is in {@link #think}.
 */
abstract class Enemy implements EnemyView {
    static final float DT = RunContext.DT;
    static final float GRAVITY = 520;
    static final float MAX_FALL = 280;
    /** Below this much progress in this time an enemy counts as stuck. */
    private static final float PROGRESS = 16;
    private static final float PATIENCE = 6;
    private static final float DIG_IN = 0.8f;
    private static final float DIG_OUT = 0.5f;
    private static final int CAVE_IN = 30;
    private static final float CAVE_IN_DAMAGE = 20;

    final Swarm swarm;
    final RunContext ctx;
    final int id;
    final EnemyDef def;
    final Body body;
    final StatusSet effects = new StatusSet(true);
    /** Damage factor of the tier it appeared in. */
    final float power;
    float maxHealth;
    float health;
    /** Points the director gets back if it is lost on the way. */
    int paid;
    /** Dead or removed; the swarm forgets it at the next chance. */
    boolean gone;
    boolean slain;
    /** Gone without being killed: its price goes back to the director. */
    boolean left;
    /** Set in {@link #think} while it does something useful on the spot. */
    boolean busy;
    float bite;

    private final Jaws jaws;
    private final float[] point = new float[2];
    private String anim;
    private int animTick;
    private float stagger;
    private float crushed;
    private float dotHurt;
    private float dotWait;
    private float digging;
    private float rising;
    private int failures;
    private float patience = PATIENCE;
    private boolean onPath;
    private float anchorX;
    private float anchorY;
    private float wedged;
    private float still;
    private float stillX;
    private float stillY;
    private float startX;
    private float startY;
    private float startGoal;
    private int startPath;
    private long touchImmuneLo;
    private long touchImmuneHi;

    /** Where {@link #route} says to go, and what is on the way. */
    float wayX;
    float wayY;
    /** px to climb in the next few steps. */
    float wayRise;
    /** The way goes up now. */
    boolean wayUp;
    boolean wayDown;

    Enemy(Swarm swarm, int id, EnemyDef def, String firstAnim, float health, float power) {
        this.swarm = swarm;
        this.ctx = swarm.ctx;
        this.id = id;
        this.def = def;
        this.power = power;
        this.maxHealth = health;
        this.health = health;
        anim = firstAnim;
        body = new Body(def.w(), def.h());
        jaws = new Jaws(ctx);
    }

    // ---- what a type decides

    /** Sets the speed of the body for this tick, attacks included. */
    abstract void think();

    /** The way it finds paths. */
    abstract Nav.Mode mode();

    /** Status bits it shrugs off. */
    int immune() {
        return 0;
    }

    /** Factor on damage taken. */
    float toll(Damage.Kind kind, int source) {
        return 1;
    }

    void onHurt(Damage d) {}

    void onDeath() {}

    /** Removed without a fight. */
    void onLost() {}

    /** Large ones are not thrown about. */
    float weight() {
        return 1;
    }

    /** The hardest rock, in E, it scrapes away where it does not quite fit through. */
    float teeth() {
        return 6;
    }

    /** May the swarm move it when it makes no progress, and drop it when it is far away? */
    boolean roams() {
        return true;
    }

    /** Does it come out of the ground again after {@link #goUnder}? */
    boolean comesBack() {
        return true;
    }

    /** What decides its future and is neither seen nor hashed otherwise. */
    int hiddenState() {
        return 0;
    }

    boolean solidGhost() {
        return false;
    }

    /** Materials whose touch does nothing. */
    final void shrugOff(int... mats) {
        for (int m : mats) {
            if (m < 64) {
                touchImmuneLo |= 1L << m;
            } else {
                touchImmuneHi |= 1L << m - 64;
            }
        }
    }

    // ---- the tick

    final void tick() {
        animTick++;
        bite = Math.max(0, bite - DT);
        stagger = Math.max(0, stagger - DT);
        crushed = Math.max(0, crushed - DT);
        if (digging > 0 || rising > 0) {
            burrow();
        } else if (effects.has(Status.FROZEN)) {
            if (body.onGround) {
                body.vx = 0;
            }
            fall();
            step();
        } else if (stagger > 0) {
            fall();
            step();
        } else {
            busy = false;
            onPath = false;
            think();
            squeeze();
            step();
            watchProgress();
        }
        suffer();
        if (!gone && (ctx.tick() + id) % 4 == 0) {
            freeItself();
        }
    }

    private void step() {
        float x = body.x;
        float y = body.y;
        ctx.terrain().move(body, DT);
        if (swarm.closed(body.centerX(), body.footY())) {
            boolean was = swarm.closed(x + body.w / 2f, y + body.h);
            float away = Math.signum(x + body.w / 2f - ctx.layout().baseX());
            if (!was) {
                body.x = x;
                body.y = y;
                body.vx = away * 20;
            } else if ((body.x - x) * away <= 0) {
                // Caught inside: out it goes.
                body.vx = away * 90;
            }
        }
    }

    final void fall() {
        boolean floats = body.submerged > 0.35f;
        body.vy = Math.min(body.vy + (floats ? GRAVITY * 0.35f : GRAVITY) * DT, floats ? 60 : MAX_FALL);
    }

    private void suffer() {
        body.touchLo &= ~touchImmuneLo;
        body.touchHi &= ~touchImmuneHi;
        float amount = effects.tick(body, DT);
        dropImmune();
        if (effects.has(Status.BURNING)) {
            spreadFire();
        }
        if (body.fallingCells >= CAVE_IN && crushed == 0) {
            crushed = 1;
            hurt(Damage.of(CAVE_IN_DAMAGE, Damage.Kind.CRUSH, TargetGroup.NONE));
            stagger = weight() < 100 ? Math.max(stagger, 0.4f) : stagger;
        }
        dotWait = Math.max(0, dotWait - DT);
        if (amount > 0 && !gone) {
            amount *= toll(effects.has(Status.CORRODED) ? Damage.Kind.ACID : Damage.Kind.FIRE, TargetGroup.NONE)
                    * (effects.has(Status.FROZEN) ? 1.5f : 1);
            health -= amount;
            dotHurt += amount;
        }
        if (dotHurt > 0 && dotWait == 0 || dotHurt > 0 && health <= 0) {
            ctx.events().emit(new GameEvent.EnemyHurt(id, dotHurt, body.centerX(), body.centerY()));
            dotHurt = 0;
            dotWait = 0.5f;
        }
        if (health <= 0 && !gone && !dying()) {
            die();
        }
    }

    private void dropImmune() {
        for (int bits = effects.bits() & immune(); bits != 0; bits &= bits - 1) {
            effects.end(bits & -bits);
        }
    }

    /** A burning body lights what burns easily. */
    private void spreadFire() {
        boolean fuel = body.touches(Mat.MOSS) || body.touches(Mat.ROOT) || body.touches(Mat.COAL) || body.touches(Mat.OIL)
                || body.touches(Mat.METHANE);
        if (fuel && swarm.rng.chance(0.15f)) {
            put(Mat.FIRE, (int) body.x + swarm.rng.between(-1, body.w), (int) body.y + swarm.rng.between(-1, body.h));
        }
    }

    /** Places a cell where there is air. */
    final boolean put(int mat, int x, int y) {
        if (ctx.world().get(x, y) != 0) {
            return false;
        }
        ctx.world().put(x, y, mat);
        return true;
    }

    // ---- damage

    final void hurt(Damage d) {
        if (gone || dying()) {
            return;
        }
        effects.apply(d.status() & ~immune(), d.statusSeconds());
        float amount = d.amount() * toll(d.kind(), d.source()) * (effects.has(Status.FROZEN) ? 1.5f : 1)
                * (d.kind() == Damage.Kind.ARC && effects.has(Status.WET) ? 1.5f : 1);
        health -= amount;
        if (amount > 0) {
            ctx.events().emit(new GameEvent.EnemyHurt(id, amount, body.centerX(), body.centerY()));
        }
        push(d.pushX(), d.pushY());
        onHurt(d);
        if (health <= 0 && !gone && !dying()) {
            die();
        } else if (amount >= 5) {
            bleed(1);
        }
    }

    final void push(float x, float y) {
        x /= weight();
        y /= weight();
        if (Math.abs(x) + Math.abs(y) < 20) {
            return;
        }
        body.vx += x;
        body.vy += y;
        body.onGround &= y >= 0;
        stagger = Math.max(stagger, 0.15f);
    }

    /** True while a death scene plays. */
    boolean dying() {
        return false;
    }

    void die() {
        kill();
        bleed(6 + def.w() * def.h() / 60);
        ctx.events().cue("vfx.gore", body.centerX(), body.centerY());
    }

    final void kill() {
        health = 0;
        gone = true;
        slain = true;
        ctx.events().emit(new GameEvent.EnemyKilled(def.id(), def.cost(), body.centerX(), body.centerY()));
        onDeath();
    }

    /** Too far away or without a way back. */
    final void lose() {
        gone = true;
        left = true;
        onLost();
    }

    void bleed(int cells) {
        for (int i = 0; i < cells; i++) {
            ctx.debris().spray(Mat.ICHOR, body.centerX(), body.centerY(), swarm.rng.range(-70, 70), swarm.rng.range(-130, 10));
        }
    }

    /** Hit by flying liquid or flames. */
    void splash(int cell) {
        int m = Cell.mat(cell);
        if (m < 64 && (touchImmuneLo >>> m & 1) != 0) {
            return;
        }
        int bits = switch (m) {
            case Mat.WATER -> Status.WET;
            case Mat.CRYO -> Status.CHILLED;
            case Mat.ACID -> Status.CORRODED;
            case Mat.LAVA, Mat.MOLTEN_GOLD, Mat.FIRE -> Status.BURNING;
            case Mat.OIL -> Cell.burning(cell) ? Status.OILED | Status.BURNING : Status.OILED;
            default -> 0;
        };
        effects.apply(bits & ~immune());
    }

    // ---- not getting stuck

    /** Out of sand that came down on it, or of rock that a liquid turned into. */
    private void freeItself() {
        if (solidGhost()) {
            return;
        }
        int x = (int) Math.floor(body.x);
        int y = (int) Math.floor(body.y);
        Terrain t = ctx.terrain();
        if (t.isFree(x, y, body.w, body.h)) {
            return;
        }
        long place = t.nearestFree(x, y, body.w, body.h, 5);
        if (place != Terrain.NOWHERE) {
            body.x = Terrain.unpackX(place);
            body.y = Terrain.unpackY(place);
            return;
        }
        Yield out = new Yield();
        float energy = 6;
        boolean held = false;
        for (int yy = y; yy < y + body.h; yy++) {
            for (int xx = x; xx < x + body.w; xx++) {
                int c = ctx.world().get(xx, yy);
                if (Nav.blocked(c)) {
                    int m = Cell.mat(c);
                    held |= Nav.hard(m);
                    if (energy > 0 && !Nav.hard(m)) {
                        energy = t.dig(xx, yy, 0, energy, out);
                    }
                }
            }
        }
        ctx.loot().wasted(out);
        if (held && digging == 0 && rising == 0) {
            goUnder();
        }
    }

    /** Paths are planned in steps of 8 px, so now and then a corner sticks out too far. */
    private void squeeze() {
        if (Math.abs(body.centerX() - anchorX) + Math.abs(body.centerY() - anchorY) > 6 || busy || !onPath) {
            anchorX = body.centerX();
            anchorY = body.centerY();
            wedged = 0;
            return;
        }
        wedged += DT;
        if (wedged > 0.6f && teeth() > 0 && effects.speed() > 0) {
            float dx = wayX - body.centerX();
            float dy = wayY - body.centerY();
            dig(Math.abs(dx) < 2 ? 0 : (int) Math.signum(dx), Math.abs(dy) < 3 ? 0 : (int) Math.signum(dy), 1, teeth(),
                    10 * (body.w + body.h) * DT);
        }
    }

    private void watchProgress() {
        if (!roams()) {
            return;
        }
        // Right below someone who hovers there is nothing better to do than wait.
        busy |= Math.abs(ctx.player().body().centerX() - body.centerX()) < 20 && arrived(mode());
        if (busy || swarm.preySafe()) {
            patience = PATIENCE;
            still = 0;
            mark();
            return;
        }
        // The player coming closer is no progress of its own.
        if (Math.abs(body.centerX() - stillX) + Math.abs(body.centerY() - stillY) > 12) {
            stillX = body.centerX();
            stillY = body.centerY();
            still = 0;
        }
        still += DT;
        if (still > PATIENCE) {
            still = 0;
            goUnder();
            return;
        }
        if (patience == PATIENCE) {
            mark();
        }
        patience -= DT;
        if (patience > 0) {
            return;
        }
        patience = PATIENCE;
        float gain = startGoal - goalDistance();
        int path = pathLength();
        if (path != Nav.NONE && startPath != Nav.NONE) {
            gain = Math.max(gain, (startPath - path) * (float) Nav.NODE);
        }
        // Someone who runs after the player in plain sight is not stuck, only slower.
        Body prey = ctx.player().body();
        boolean seen = Math.abs(prey.centerX() - body.centerX()) < 250 && Math.abs(prey.centerY() - body.centerY()) < 145;
        boolean chasing = seen && Math.abs(body.centerX() - startX) + Math.abs(body.centerY() - startY) > 48;
        if (gain < PROGRESS && !chasing) {
            goUnder();
        }
    }

    private void mark() {
        startX = body.centerX();
        startY = body.centerY();
        startGoal = goalDistance();
        startPath = pathLength();
    }

    private float goalDistance() {
        return distance(ctx.player().body().centerX(), ctx.player().body().centerY());
    }

    private int pathLength() {
        Nav.Field f = swarm.nav.field(mode());
        int n = f.at(body.centerX(), body.centerY());
        return n < 0 ? Nav.NONE : f.dist[n];
    }

    final void goUnder() {
        digging = DIG_IN;
        body.vx = 0;
        ctx.events().cue("sfx.burrow", body.centerX(), body.footY());
    }

    /** Already coming out of the ground. */
    final void emerge() {
        rising = DIG_OUT;
        ctx.events().cue("sfx.burrow", body.centerX(), body.footY());
    }

    final boolean goingUnder() {
        return digging > 0;
    }

    final boolean underway() {
        return digging > 0 || rising > 0;
    }

    private void burrow() {
        body.vx = 0;
        if (!body.onGround && digging == 0) {
            body.vy = 0;
        }
        if (animTick % 4 == 0) {
            ctx.debris().spark(0x8a705cff, body.centerX() + swarm.rng.range(-body.w / 2f, body.w / 2f), body.footY() - 1,
                    swarm.rng.range(-40, 40), swarm.rng.range(-90, -30), 24);
        }
        if (rising > 0) {
            rising = Math.max(0, rising - DT);
            patience = PATIENCE;
            return;
        }
        digging = Math.max(0, digging - DT);
        if (digging > 0) {
            return;
        }
        if (!comesBack()) {
            lose();
            return;
        }
        Burrows.Spot spot = swarm.burrows.find(def, mode());
        if (spot != null) {
            failures = 0;
            body.placeFeet(spot.x(), spot.footY());
            body.onGround = false;
            emerge();
        } else if (++failures >= 2) {
            lose();
        }
        patience = PATIENCE;
    }

    // ---- finding the way

    /** Looks a few nodes down the path and fills in {@link #wayX} and the rest. False if there is no path. */
    final boolean route(Nav.Mode how, int look) {
        Nav.Field f = swarm.nav.field(how);
        float cx = body.centerX();
        float cy = body.centerY();
        wayRise = 0;
        wayUp = false;
        wayDown = false;
        int n = f.at(cx, cy);
        if (n < 0) {
            return false;
        }
        Body prey = ctx.player().body();
        float goalX = prey.centerX();
        float goalY = prey.centerY();
        int way = n;
        boolean lost = !f.reaches(n);
        if (lost) {
            way = f.near(n);
            if (way < 0) {
                return false;
            }
        }
        int at = way;
        boolean straight = true;
        int heading = 0;
        for (int k = 0; k < 6; k++) {
            int next = f.next(at, goalX, goalY);
            if (next < 0) {
                break;
            }
            int rise = next / Nav.W - way / Nav.W;
            if (k < 2) {
                wayUp |= next == at - Nav.W;
                wayDown |= next == at + Nav.W;
            }
            wayRise = Math.max(wayRise, -rise * Nav.NODE);
            heading = k == 0 ? next - at : heading;
            // Those who cling must not cut corners through the air.
            boolean turns = how == Nav.Mode.CLIMB && next - at != heading;
            at = next;
            straight = straight && k < look && !lost && !turns
                    && (k == 0 || !ctx.terrain().raycast(cx, cy, f.centerX(next), f.centerY(next), swarm.hit));
            if (straight) {
                way = next;
            }
        }
        if (f.via[way] == 0 && f.dist[way] == 0 && how != Nav.Mode.ORE) {
            wayX = goalX;
            wayY = goalY;
        } else if (swarm.nav.opening(f, way, point)) {
            wayX = point[0];
            wayY = point[1];
        } else {
            wayX = f.centerX(way);
            wayY = f.centerY(way);
        }
        onPath = true;
        return true;
    }

    /** At the goal of its path, which may be a structure or boiler instead of the player. */
    final boolean arrived(Nav.Mode how) {
        Nav.Field f = swarm.nav.field(how);
        int n = f.at(body.centerX(), body.centerY());
        return f.reaches(n) && f.via[n] == 0;
    }

    /** Large bodies take narrow ways too when there is no wide one, and break what they do not fit through. */
    final Nav.Mode widest() {
        Nav.Field f = swarm.nav.field(Nav.Mode.HEAVY);
        int n = f.at(body.centerX(), body.centerY());
        return n < 0 || f.reaches(n) || f.near(n) >= 0 ? Nav.Mode.HEAVY : Nav.Mode.WALK;
    }

    /** Swims towards a point. False if there is not enough liquid for that. */
    final boolean swim(float x, float y, float speed) {
        if (body.submerged <= 0.35f) {
            return false;
        }
        float dx = x - body.centerX();
        float dy = y - body.centerY();
        float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
        float s = speed * 0.6f * effects.speed();
        body.vx += Math.clamp(dx / d * s - body.vx, -10, 10);
        body.vy += Math.clamp(dy / d * s - body.vy, -10, 10);
        if ((body.hitLeft || body.hitRight) && body.submerged < 0.9f) {
            body.vy = -120;
        }
        return true;
    }

    final Jaws.Way dig(int dx, int dy, int reach, float hardest, float power) {
        return jaws.open(body, dx, dy, reach, hardest, power, false);
    }

    final Jaws.Way digBasalt(int dx, int dy, int reach, float power) {
        return jaws.open(body, dx, dy, reach, 6, power, true);
    }

    final int dug() {
        return jaws.removed;
    }

    // ---- the prey

    final float distance(float x, float y) {
        float dx = x - body.centerX();
        float dy = y - body.centerY();
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    /** px of air between the two boxes, 0 when they touch. */
    final float gap() {
        Body p = ctx.player().body();
        float dx = Math.max(0, Math.max(p.x - body.x - body.w, body.x - p.x - p.w));
        float dy = Math.max(0, Math.max(p.y - body.y - body.h, body.y - p.y - p.h));
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    final boolean sees() {
        Body p = ctx.player().body();
        return !swarm.preySafe()
                && !ctx.terrain().raycast(body.centerX(), body.centerY(), p.centerX(), p.centerY(), swarm.hit);
    }

    /** Hits the player and every structure in reach of the body. True if something was hit. */
    final boolean strike(int margin, float damage, Damage.Kind kind, float pushX, float pushY, int status) {
        return strike(body.x - margin, body.y - margin, body.x + body.w + margin, body.y + body.h + margin, damage, kind,
                pushX, pushY, status);
    }

    final boolean strike(float x0, float y0, float x1, float y1, float damage, Damage.Kind kind, float pushX, float pushY,
            int status) {
        boolean any = false;
        Body p = ctx.player().body();
        if (p.x < x1 && p.x + p.w > x0 && p.y < y1 && p.y + p.h > y0 && !ctx.player().dead() && !swarm.preySafe()) {
            ctx.targets().damage(TargetGroup.PLAYER, new Damage(damage * power, kind, id, pushX, pushY, status, 0));
            any = true;
        }
        for (StructureView s : swarm.structures()) {
            if (swarm.blocksWay(s) && s.x() < x1 && s.x() + Swarm.width(s) > x0 && s.y() < y1 && s.y() + Swarm.height(s) > y0) {
                ctx.targets().damage(s.id(), new Damage(damage * power, kind, id, 0, 0, status, 0));
                any = true;
            }
        }
        return any;
    }

    /** Is there a structure in its way or within a few px? */
    final boolean atStructure(int margin) {
        for (StructureView s : swarm.structures()) {
            if (swarm.blocksWay(s) && s.x() < body.x + body.w + margin && s.x() + Swarm.width(s) > body.x - margin
                    && s.y() < body.y + body.h + margin && s.y() + Swarm.height(s) > body.y - margin) {
                return true;
            }
        }
        return false;
    }

    final void show(String name) {
        if (!name.equals(anim)) {
            anim = name;
            animTick = 0;
        }
    }

    /** Legs stand still when the body does. */
    final void rest() {
        animTick--;
    }

    final void cue(String name) {
        ctx.events().cue(name, body.centerX(), body.centerY());
    }

    static boolean waterIsNear(Body b) {
        return b.touches(Mat.WATER) || b.touches(Mat.CRYO);
    }

    static boolean isOre(int mat) {
        return Materials.is(mat, Materials.ORE);
    }

    // ---- EnemyView

    @Override
    public final int id() {
        return id;
    }

    @Override
    public final String type() {
        return def.id();
    }

    @Override
    public final Body body() {
        return body;
    }

    @Override
    public final float health01() {
        return Math.clamp(health / maxHealth, 0, 1);
    }

    @Override
    public final int status() {
        return effects.bits();
    }

    @Override
    public final String anim() {
        return anim;
    }

    @Override
    public final int animTick() {
        return animTick;
    }

    @Override
    public boolean facingLeft() {
        return Math.abs(body.vx) > 4 ? body.vx < 0 : ctx.player().body().centerX() < body.centerX();
    }

    @Override
    public int upX() {
        return 0;
    }

    @Override
    public int upY() {
        return -1;
    }
}
