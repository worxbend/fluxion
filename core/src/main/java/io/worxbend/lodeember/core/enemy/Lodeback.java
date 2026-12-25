package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Yield;

/** An elite that would rather eat ore than fight. It carries all it ate, so hunt it early or let it do the mining. */
final class Lodeback extends Walker {
    private static final float NOTICE = 60;
    private static final float APPETITE = 60;
    private static final int REACH = 26;
    private static final float MAX_GAIN = 200;
    private static final int BONUS = 10;
    private static final float CHARGE_SPEED = 175;
    private static final float CHARGE = 1.2f;
    private static final float WINDUP = 0.5f;

    private final Yield eaten = new Yield();
    private final int tier;
    /** Set when it guards a place, which it then stays close to. */
    private int homeX = -1;
    private boolean angry;
    private float calm;
    private int load;
    private float hunger;
    private float windup;
    private float charge;
    private float chargeWait;
    private float stunned;
    private int dir = 1;
    private boolean landed;
    private float wander;
    private float burrowing;
    private int targetX;
    private int targetY;
    private boolean target;

    Lodeback(Swarm swarm, int id, EnemyDef def, float health, float power, int tier) {
        super(swarm, id, def, "walk", health, power);
        this.tier = tier;
        body.stepUp = 8;
        body.stepDown = 6;
    }

    void guard(int x) {
        homeX = x;
    }

    @Override
    Nav.Mode mode() {
        return widest();
    }

    @Override
    boolean roams() {
        return angry;
    }

    @Override
    float weight() {
        return 6;
    }

    @Override
    void think() {
        chargeWait = Math.max(0, chargeWait - DT);
        stunned = Math.max(0, stunned - DT);
        float d = distance(ctx.player().body().centerX(), ctx.player().body().centerY());
        if (!angry && d < NOTICE && sees()) {
            provoke();
        } else if (angry) {
            calm = d > 300 || swarm.preySafe() ? calm + DT : 0;
            angry = calm < 8;
        }
        if (stunned > 0) {
            busy = true;
            show("walk");
            rest();
            walk(0, 0);
        } else if (charge > 0) {
            rush();
        } else if (angry) {
            hunt();
        } else {
            graze();
        }
    }

    private void provoke() {
        if (!angry) {
            cue("sfx.lodeback_charge");
        }
        angry = true;
        calm = 0;
    }

    // ---- fighting

    private void hunt() {
        Body prey = ctx.player().body();
        float dx = prey.centerX() - body.centerX();
        if (windup > 0) {
            busy = true;
            windup -= DT;
            show("charge");
            walk(0, 0);
            if (windup <= 0) {
                charge = CHARGE;
                landed = false;
            }
            return;
        }
        boolean level = Math.abs(prey.footY() - body.footY()) < 30;
        if (chargeWait == 0 && body.onGround && level && Math.abs(dx) < 150 && effects.speed() > 0 && sees()) {
            windup = WINDUP;
            chargeWait = 3.5f;
            dir = dx < 0 ? -1 : 1;
            cue("sfx.lodeback_charge");
            return;
        }
        show("walk");
        boolean path = stalk(def.speed(), 20);
        breakThrough(path);
        busy = gap() < 4 || atStructure(3);
        if (bite == 0 && strike(2, def.damage() / 3f, Damage.Kind.MELEE, Math.signum(dx) * 90, -40, 0)) {
            bite = 1;
        }
        if (Math.abs(body.vx) < 4) {
            rest();
        }
    }

    private void rush() {
        busy = true;
        charge -= DT;
        show("charge");
        body.vx = dir * CHARGE_SPEED * effects.speed();
        fall();
        if (!landed && strike(2, def.damage(), Damage.Kind.MELEE, dir * 220, -120, 0)) {
            landed = true;
            charge = Math.min(charge, 0.15f);
        }
        if (dir < 0 ? body.hitLeft : body.hitRight) {
            // Into the wall: it cracks, and so does the charge.
            dig(dir, 0, 5, 6, 260);
            charge = 0;
            stunned = 1.1f;
            cue("sfx.collapse");
            cue("vfx.dust");
        }
    }

    /** Too big for many tunnels, so it widens them. */
    private void breakThrough(boolean path) {
        int side = body.hitLeft ? -1 : body.hitRight ? 1 : 0;
        if (side != 0 && !(path && wayUp)) {
            dig(side, 0, 2, 6, 260 * DT);
        }
    }

    // ---- eating

    private void graze() {
        if (body.submerged > 0.35f) {
            show("walk");
            swim(body.centerX() + dir * 40, body.centerY() - 30, def.speed());
            return;
        }
        if ((ctx.tick() + id) % 12 == 0 || target && !oreAt(targetX, targetY)) {
            target = findOre();
        }
        if (target) {
            busy = true;
            show("eat");
            walk(0, 0);
            if ((ctx.tick() + id) % 30 == 0) {
                cue("sfx.lodeback_eat");
            }
            hunger += APPETITE * DT;
            while (hunger >= 1 && target) {
                hunger--;
                eat(targetX, targetY);
                target = findNext();
            }
            return;
        }
        hunger = 0;
        show("walk");
        if (homeX >= 0) {
            pace(homeX);
            return;
        }
        if (route(Nav.Mode.ORE, 2)) {
            head(wayX, wayY, def.speed(), 20, true);
            breakThrough(true);
            return;
        }
        pace(-1);
    }

    /** Up and down, near its post if it has one. */
    private void pace(int post) {
        wander -= DT;
        boolean wall = body.hitLeft || body.hitRight;
        if (wall && burrowing > 0) {
            burrowing -= DT;
            dig(dir, 0, 2, 6, 700 * DT);
        } else if (wall || wander <= 0) {
            dir = body.hitLeft ? 1 : body.hitRight ? -1 : swarm.rng.chance(0.5f) ? 1 : -1;
            wander = swarm.rng.range(2, 6);
            // Now and then it makes itself a way instead of turning back.
            burrowing = post < 0 && swarm.rng.chance(0.4f) ? 5 : 0;
        }
        if (post >= 0 && Math.abs(body.centerX() - post) > 30) {
            dir = body.centerX() < post ? 1 : -1;
        }
        walk(dir, def.speed() * 0.6f);
    }

    private boolean oreAt(int x, int y) {
        return isOre(ctx.world().mat(x, y));
    }

    /** The nearest ore it can get its teeth into, looked for in rings. */
    private boolean findOre() {
        int cx = (int) body.centerX();
        int cy = (int) body.centerY();
        int best = Integer.MAX_VALUE;
        for (int y = cy - body.h / 2 - REACH; y <= cy + body.h / 2 + REACH; y += 2) {
            for (int x = cx - body.w / 2 - REACH; x <= cx + body.w / 2 + REACH; x += 2) {
                int d = (x - cx) * (x - cx) + (y - cy) * (y - cy);
                if (d < best && oreAt(x, y)) {
                    best = d;
                    targetX = x;
                    targetY = y;
                }
            }
        }
        return best != Integer.MAX_VALUE;
    }

    /** Goes on next to the last bite. */
    private boolean findNext() {
        for (int r = 1; r <= 3; r++) {
            for (int y = -r; y <= r; y++) {
                for (int x = -r; x <= r; x++) {
                    if (oreAt(targetX + x, targetY + y)) {
                        targetX += x;
                        targetY += y;
                        return true;
                    }
                }
            }
        }
        return findOre();
    }

    private void eat(int x, int y) {
        int m = Cell.mat(ctx.world().get(x, y));
        if (!isOre(m)) {
            return;
        }
        ctx.world().set(x, y, 0);
        eaten.cells[m]++;
        load++;
        if (load % 4 == 0 && load / 4 <= MAX_GAIN) {
            health++;
            maxHealth++;
        }
    }

    @Override
    void onHurt(Damage d) {
        if (d.source() == io.worxbend.lodeember.core.api.TargetGroup.PLAYER) {
            provoke();
        }
    }

    @Override
    void onDeath() {
        cue("sfx.lodeback_die");
        float x = body.centerX();
        float y = body.centerY();
        for (int m = 0; m < eaten.cells.length; m++) {
            ResourceDef r = eaten.cells[m] == 0 ? null : Resources.ofOre(m);
            if (r != null && eaten.cells[m] >= Resources.CELLS_PER_UNIT) {
                ctx.loot().drop(r.id(), eaten.cells[m] / Resources.CELLS_PER_UNIT, x, y);
            }
        }
        ctx.loot().drop(localOre(), BONUS, x, y);
    }

    @Override
    void onLost() {
        ctx.loot().wasted(eaten);
    }

    /** One of the ores of the layer it lives in, the common ones more often. */
    private String localOre() {
        BiomeDef biome = Biomes.BY_TIER.get(tier);
        int all = biome.veins().stream().mapToInt(BiomeDef.Vein::count).sum();
        int pick = swarm.rng.below(all);
        for (BiomeDef.Vein v : biome.veins()) {
            pick -= v.count();
            if (pick < 0) {
                return Resources.ofOre(v.mat()).id();
            }
        }
        return Resources.ofOre(Mat.IRON).id();
    }

    int load() {
        return load;
    }

    @Override
    public int variant() {
        return load < 100 ? 0 : load < 400 ? 1 : 2;
    }

    @Override
    public boolean facingLeft() {
        return charge > 0 || windup > 0 ? dir < 0 : super.facingLeft();
    }
}
