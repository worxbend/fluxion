package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Enemies;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.combat.Sweep;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Baseline swarm: every enemy is a walker that heads for the player and bites on contact.
 *
 * <p>Still to do (enemy workstream): one behaviour per type, the flow field, status effects, scaling and the boss.
 */
public final class Swarm implements Enemies {
    private static final int LIMIT = 60;

    private final RunContext ctx;
    private final List<Walker> living = new ArrayList<>();
    private int nextId = FIRST_ENEMY;

    public Swarm(RunContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void tick() {
        Body prey = ctx.player().body();
        for (Walker e : living) {
            Body b = e.body;
            b.vx = Math.signum(prey.centerX() - b.centerX()) * e.def.speed();
            if (b.onGround && (b.hitLeft || b.hitRight)) {
                b.vy = -150;
                b.onGround = false;
            }
            b.vy = Math.min(b.vy + 520 * RunContext.DT, 280);
            ctx.terrain().move(b, RunContext.DT);
            e.age++;
            e.bite = Math.max(0, e.bite - RunContext.DT);
            boolean touching = Math.abs(prey.centerX() - b.centerX()) < (prey.w + b.w) / 2f
                    && Math.abs(prey.centerY() - b.centerY()) < (prey.h + b.h) / 2f;
            if (touching && e.bite == 0) {
                e.bite = 0.8f;
                ctx.player().damage(PLAYER, Damage.of(e.def.damage(), Damage.Kind.MELEE, e.id));
            }
        }
    }

    @Override
    public int spawn(String type, int x, int footY) {
        EnemyDef def = EnemyTypes.ALL.get(type);
        if (living.size() >= LIMIT || !ctx.terrain().isFree(x - def.w() / 2, footY - def.h(), def.w(), def.h())) {
            return NONE;
        }
        Walker e = new Walker(nextId++, def);
        e.body.placeFeet(x, footY);
        living.add(e);
        return e.id;
    }

    @Override
    public List<? extends EnemyView> living() {
        return Collections.unmodifiableList(living);
    }

    @Override
    public void repel(int x, int y, int radius) {
        for (Walker e : living) {
            if (dist2(e.body, x, y) < (float) radius * radius) {
                e.body.vx = e.body.centerX() < x ? -240 : 240;
                e.body.vy = -120;
            }
        }
    }

    private static float dist2(Body b, float x, float y) {
        float dx = b.centerX() - x;
        float dy = b.centerY() - y;
        return dx * dx + dy * dy;
    }

    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        if (attacker == Team.HOSTILE) {
            return NONE;
        }
        Terrain.Hit hit = new Terrain.Hit();
        int found = NONE;
        for (Walker e : living) {
            if (Sweep.box(e.body, x0, y0, x1, y1, radius, hit) && (found == NONE || hit.dist < out.dist)) {
                found = e.id;
                out.x = hit.x;
                out.y = hit.y;
                out.dist = hit.dist;
            }
        }
        return found;
    }

    @Override
    public void damage(int target, Damage d) {
        for (int i = 0; i < living.size(); i++) {
            Walker e = living.get(i);
            if (e.id == target) {
                hurt(e, d);
                if (e.health <= 0) {
                    living.remove(i);
                }
                return;
            }
        }
    }

    @Override
    public void blast(Blast b) {
        for (Walker e : living) {
            float share = Sweep.blastShare(e.body, b);
            if (share > 0) {
                hurt(e, Damage.of(b.damage() * share, Damage.Kind.BLAST, b.source()));
            }
        }
        living.removeIf(e -> e.health <= 0);
    }

    private void hurt(Walker e, Damage d) {
        e.health -= d.amount();
        float x = e.body.centerX();
        float y = e.body.centerY();
        ctx.events().emit(new GameEvent.EnemyHurt(e.id, d.amount(), x, y));
        if (e.health <= 0) {
            ctx.events().emit(new GameEvent.EnemyKilled(e.def.id(), e.def.cost(), x, y));
        }
    }

    private static final class Walker implements EnemyView {
        final int id;
        final EnemyDef def;
        final Body body;
        float health;
        float bite;
        int age;

        Walker(int id, EnemyDef def) {
            this.id = id;
            this.def = def;
            body = new Body(def.w(), def.h());
            health = def.health();
        }

        @Override
        public int id() {
            return id;
        }

        @Override
        public String type() {
            return def.id();
        }

        @Override
        public Body body() {
            return body;
        }

        @Override
        public float health01() {
            return Math.max(0, health / def.health());
        }

        @Override
        public int status() {
            return 0;
        }

        @Override
        public String anim() {
            return "run";
        }

        @Override
        public int animTick() {
            return age;
        }

        @Override
        public boolean facingLeft() {
            return body.vx < 0;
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
}
