package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.phys.Yield;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/**
 * Every shot in flight. A shot flies until it meets a target or rock, and then digs, explodes, spills or sticks as its
 * {@link Projectiles.Spec} says.
 */
public final class ProjectileSystem implements Projectiles {
    private static final int CAP = 512;
    private static final float GRAVITY = 520;
    /** How long a spent rivet stays in the rock. */
    private static final int STUCK_TICKS = 240;
    private static final int DIG_RADIUS = 3;
    /** Live Rivets: how long one stays charged, how often it strikes, how far and how hard. */
    private static final int CHARGE_TICKS = 180;
    private static final int STRIKE_EVERY = 30;
    private static final float STRIKE_RADIUS = 28;
    private static final float STRIKE_DAMAGE = 8;
    private static final int CHARGED = 12;

    private static final class Shot {
        Spec spec;
        Team team;
        int source;
        float x;
        float y;
        float vx;
        float vy;
        int life;
        boolean stuck;
        /** The cell a stuck shot holds on to. */
        int holdX;
        int holdY;
        /** Ticks a stuck rivet stays live. */
        int charge;
        boolean spent;
    }

    private final RunContext ctx;
    private final Rng rng;
    private final Icicles icicles;
    private final Lightning lightning;
    private final List<Shot> shots = new ArrayList<>();
    private final Terrain.Hit targetHit = new Terrain.Hit();
    private final Terrain.Hit wallHit = new Terrain.Hit();
    private final Yield dug = new Yield();

    public ProjectileSystem(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("projectiles");
        icicles = new Icicles(ctx);
        lightning = new Lightning(ctx);
        ctx.events().on(GameEvent.Exploded.class, e -> icicles.shake(e.x(), e.y(), e.radius()));
    }

    @Override
    public void fire(Spec spec, Team team, int source, float x, float y, float vx, float vy) {
        if (shots.size() >= CAP && !dropOldRivet()) {
            return;
        }
        Shot s = new Shot();
        s.spec = spec;
        s.team = team;
        s.source = source;
        s.x = x;
        s.y = y;
        s.vx = vx;
        s.vy = vy;
        s.life = spec.lifeTicks();
        shots.add(s);
    }

    /** A rivet in a wall is only decoration, so it makes room for a live shot. Marked, not removed: a tick may be running. */
    private boolean dropOldRivet() {
        for (Shot s : shots) {
            if (s.stuck && !s.spent && s.spec.blastRadius() == 0) {
                s.spent = true;
                return shots.size() < CAP + 64;
            }
        }
        return false;
    }

    public void tick() {
        // By index and only up to here: a hit may loose an icicle, which joins the list and flies next tick.
        int n = shots.size();
        for (int i = 0; i < n; i++) {
            Shot s = shots.get(i);
            s.spent |= s.stuck ? hold(s) : advance(s);
        }
        shots.removeIf(s -> s.spent);
    }

    /** A stuck shot waits. When the rock it holds is gone a charge falls on, and a rivet is lost. */
    private boolean hold(Shot s) {
        if (!Materials.blocks(ctx.world().mat(s.holdX, s.holdY))) {
            s.stuck = false;
            return s.spec.blastRadius() == 0;
        }
        if (s.charge > 0 && --s.charge % STRIKE_EVERY == 0) {
            shock(s);
        }
        return --s.life <= 0;
    }

    /** A live rivet reaches for the nearest enemy it can see. */
    private void shock(Shot s) {
        for (EnemyView e : Foes.near(ctx, s.x, s.y, STRIKE_RADIUS)) {
            if (Foes.sees(ctx, s.x, s.y, e.body())) {
                lightning.bolt(s.x, s.y, e.body().centerX(), e.body().centerY());
                ctx.events().emit(new GameEvent.Cue("sfx.arc_zap", s.x, s.y, 0.4f));
                ctx.targets().damage(e.id(), Damage.of(STRIKE_DAMAGE, Damage.Kind.ARC, s.source));
                return;
            }
        }
        // Something to see, so that the player knows where the trap lies.
        ctx.events().cue("vfx.spark", s.x, s.y);
    }

    /** The oldest makes way: shots are in the order they were fired. */
    private void charge(Shot s) {
        s.charge = CHARGE_TICKS;
        int live = 0;
        for (Shot o : shots) {
            live += o.charge > 0 ? 1 : 0;
        }
        for (int i = 0; live > CHARGED; i++) {
            if (shots.get(i).charge > 0) {
                shots.get(i).charge = 0;
                live--;
            }
        }
    }

    /** True when the shot is spent. */
    private boolean advance(Shot s) {
        s.vy += GRAVITY * s.spec.gravity() * RunContext.DT;
        float nx = s.x + s.vx * RunContext.DT;
        float ny = s.y + s.vy * RunContext.DT;
        int target = ctx.targets().sweep(s.team, s.x, s.y, nx, ny, s.spec.radius(), targetHit);
        boolean wall = ctx.terrain().raycast(s.x, s.y, nx, ny, wallHit);
        // A structure is rock and target at once; the target counts.
        float slack = wall && wallHit.mat == Mat.BUILT_METAL ? 2 : 0;
        if (target != TargetGroup.NONE && (!wall || targetHit.dist <= wallHit.dist + slack)) {
            strike(s, target);
            return true;
        }
        if (wall) {
            return meetRock(s);
        }
        s.x = nx;
        s.y = ny;
        if (--s.life <= 0) {
            if (s.spec.blastRadius() > 0 && !s.spec.sticks()) {
                explode(s, (int) Math.floor(s.x), (int) Math.floor(s.y));
            }
            return true;
        }
        return false;
    }

    private void strike(Shot s, int target) {
        Spec spec = s.spec;
        ctx.events().cue("vfx.spark", targetHit.x, targetHit.y);
        // An explosive hurts through its blast, which reaches this target in full.
        if (spec.blastRadius() == 0) {
            float speed = Math.max(1, (float) Math.sqrt(s.vx * s.vx + s.vy * s.vy));
            float push = Math.min(80, spec.damage() * 4) / speed;
            ctx.targets().damage(target, new Damage(spec.damage(), spec.kind(), s.source, s.vx * push, s.vy * push,
                    spec.status(), spec.statusSeconds()));
        }
        land(s, targetHit.x + 0.5f, targetHit.y + 0.5f, targetHit.x, targetHit.y);
    }

    private boolean meetRock(Shot s) {
        int x = wallHit.x;
        int y = wallHit.y;
        int mat = wallHit.mat;
        ctx.events().cue("vfx.spark", x, y);
        boolean ownMetal = mat == Mat.BUILT_METAL && s.team == Team.FRIENDLY;
        // Before digging, which could remove the very cell that was hit.
        boolean fell = mat == Mat.ICE && icicles.hit(x, y);
        if (s.spec.digEnergy() > 0 && !ownMetal && !fell) {
            dug.clear();
            ctx.terrain().dig(x, y, DIG_RADIUS, s.spec.digEnergy(), dug);
            ctx.loot().mined(dug, Loot.Method.SHOT, x + wallHit.nx, y + wallHit.ny);
        }
        if (s.spec.kind() == Damage.Kind.BULLET) {
            ctx.events().cue("sfx.hit_rock", x, y);
            Kindle.gas(ctx.world(), x + wallHit.nx, y + wallHit.ny, 3);
        }
        if (s.spec.sticks()) {
            s.stuck = true;
            s.vx = 0;
            s.vy = 0;
            s.x = x + wallHit.nx + 0.5f;
            s.y = y + wallHit.ny + 0.5f;
            // The shot may have dug out the very cell it hit; then it sits in that hole.
            s.holdX = x;
            s.holdY = y;
            for (int deeper = 0; deeper < DIG_RADIUS && !Materials.blocks(ctx.world().mat(s.holdX, s.holdY)); deeper++) {
                s.holdX -= wallHit.nx;
                s.holdY -= wallHit.ny;
            }
            if (s.spec.blastRadius() > 0) {
                ctx.events().cue("sfx.satchel_stick", x, y);
            } else {
                s.life = STUCK_TICKS;
                if (s.source == TargetGroup.PLAYER && ctx.stats().rank("up.oc_rivet") > 0) {
                    charge(s);
                }
            }
            return false;
        }
        land(s, x + wallHit.nx + 0.5f, y + wallHit.ny + 0.5f, x, y);
        return true;
    }

    @Override
    public int detonate(int source) {
        int n = 0;
        for (Shot s : shots) {
            if (s.stuck && !s.spent && s.source == source && s.spec.blastRadius() > 0) {
                explode(s, (int) Math.floor(s.x), (int) Math.floor(s.y));
                s.spent = true;
                n++;
            }
        }
        shots.removeIf(s -> s.spent);
        return n;
    }

    /** @param openX a point in the open beside the impact, where a spill can start */
    private void land(Shot s, float openX, float openY, int x, int y) {
        for (int i = 0; i < s.spec.spillCells(); i++) {
            ctx.debris().spray(s.spec.spillMat(), openX, openY, rng.range(-90, 90), rng.range(-130, 10));
        }
        if (s.spec.spillCells() > 0 && Materials.KIND[s.spec.spillMat()] == Kind.POWDER) {
            ctx.events().cue("sfx.shatter", x, y);
        }
        if (s.spec.blastRadius() > 0) {
            explode(s, x, y);
        }
    }

    private void explode(Shot s, int x, int y) {
        Blast b = new Blast(x, y, s.spec.blastRadius(), s.spec.blastPower(), s.spec.damage(), s.source, true);
        if (s.spec.status() != 0) {
            // A blast has no effects of its own, so they go ahead of it.
            Damage mark = new Damage(0, s.spec.kind(), s.source, 0, 0, s.spec.status(), s.spec.statusSeconds());
            for (EnemyView e : Foes.near(ctx, x, y, b.radius())) {
                ctx.targets().damage(e.id(), mark);
            }
        }
        ctx.blast(b);
    }

    /** What the public view does not show but decides the future. */
    public int hiddenState() {
        int h = 1;
        for (Shot s : shots) {
            h = h * 31 + s.charge;
        }
        return h;
    }

    @Override
    public int count() {
        return shots.size();
    }

    @Override
    public Spec spec(int i) {
        return shots.get(i).spec;
    }

    @Override
    public Team team(int i) {
        return shots.get(i).team;
    }

    @Override
    public float x(int i) {
        return shots.get(i).x;
    }

    @Override
    public float y(int i) {
        return shots.get(i).y;
    }

    @Override
    public float vx(int i) {
        return shots.get(i).vx;
    }

    @Override
    public float vy(int i) {
        return shots.get(i).vy;
    }
}
