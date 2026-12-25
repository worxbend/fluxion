package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.phys.Yield;
import java.util.ArrayList;
import java.util.List;

/** Baseline shots: fly, hit the first target or wall, dig or explode there. */
public final class ProjectileSystem implements Projectiles {
    private static final int CAP = 512;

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
    }

    private final RunContext ctx;
    private final List<Shot> shots = new ArrayList<>();
    private final Terrain.Hit targetHit = new Terrain.Hit();
    private final Terrain.Hit wallHit = new Terrain.Hit();
    private final Yield dug = new Yield();

    public ProjectileSystem(RunContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void fire(Spec spec, Team team, int source, float x, float y, float vx, float vy) {
        if (shots.size() == CAP) {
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

    public void tick() {
        shots.removeIf(this::advance);
    }

    /** True when the shot is spent. */
    private boolean advance(Shot s) {
        if (s.stuck) {
            return --s.life <= 0;
        }
        s.vy += 520 * s.spec.gravity() * RunContext.DT;
        float nx = s.x + s.vx * RunContext.DT;
        float ny = s.y + s.vy * RunContext.DT;
        int target = ctx.targets().sweep(s.team, s.x, s.y, nx, ny, s.spec.radius(), targetHit);
        boolean wall = ctx.terrain().raycast(s.x, s.y, nx, ny, wallHit);
        if (target != TargetGroup.NONE && (!wall || targetHit.dist <= wallHit.dist)) {
            ctx.targets().damage(target, new Damage(s.spec.damage(), s.spec.kind(), s.source, 0, 0, s.spec.status(), s.spec.statusSeconds()));
            land(s, targetHit);
            return true;
        }
        if (wall) {
            dug.clear();
            ctx.terrain().dig(wallHit.x, wallHit.y, 3, s.spec.digEnergy(), dug);
            ctx.loot().mined(dug, io.worxbend.lodeember.core.api.Loot.Method.SHOT, wallHit.x, wallHit.y);
            if (s.spec.sticks()) {
                s.stuck = true;
                s.vx = 0;
                s.vy = 0;
                s.x = wallHit.x + wallHit.nx;
                s.y = wallHit.y + wallHit.ny;
                return false;
            }
            land(s, wallHit);
            return true;
        }
        s.x = nx;
        s.y = ny;
        return --s.life <= 0;
    }

    @Override
    public int detonate(int source) {
        int before = shots.size();
        shots.removeIf(s -> {
            boolean due = s.stuck && s.source == source && s.spec.blastRadius() > 0;
            if (due) {
                explode(s, (int) Math.floor(s.x), (int) Math.floor(s.y));
            }
            return due;
        });
        return before - shots.size();
    }

    private void land(Shot s, Terrain.Hit at) {
        ctx.events().cue("vfx.spark", at.x, at.y);
        if (s.spec.blastRadius() > 0) {
            explode(s, at.x, at.y);
        }
    }

    private void explode(Shot s, int x, int y) {
        ctx.blast(new Blast(x, y, s.spec.blastRadius(), s.spec.blastPower(), s.spec.damage(), s.source, true));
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
