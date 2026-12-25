package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.Foes;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.Arrays;

/** What turrets, smelters and bore rigs do each tick, by game-design.md 12.2. */
final class Machines {
    static final int TURRET_REACH = 130;
    static final float TURRET_DAMAGE = 7;
    static final float TURRET_RATE = 4;
    private static final float TURRET_TURN = 9;
    private static final float TURRET_SPEED = 520;
    /** From the middle to just outside the corner of the housing. */
    private static final int TURRET_MUZZLE = 10;
    private static final int LOOK_EVERY = 6;

    static final float SMELTER_SECONDS = 45;
    static final int SMELTER_RADIUS = 40;
    private static final int SMELTER_INTENSITY = 60;

    static final int RIG_REACH = 30;
    static final float RIG_RATE = 40;
    static final int RIG_CELLS = 40 * Resources.CELLS_PER_UNIT;
    private static final int SOAK_EVERY = 60;
    private static final int WET = 127;
    private static final int NOISE_EVERY = 300;

    private final RunContext ctx;
    /** Offsets within a rig's reach, nearest first: distance squared, dy + 64, dx + 64. */
    private final int[] disc;

    Machines(RunContext ctx) {
        this.ctx = ctx;
        int n = 0;
        int[] all = new int[(2 * RIG_REACH + 1) * (2 * RIG_REACH + 1)];
        for (int dy = -RIG_REACH; dy <= RIG_REACH; dy++) {
            for (int dx = -RIG_REACH; dx <= RIG_REACH; dx++) {
                int d2 = dx * dx + dy * dy;
                if (d2 <= RIG_REACH * RIG_REACH) {
                    all[n++] = d2 << 16 | dy + 64 << 8 | dx + 64;
                }
            }
        }
        disc = Arrays.copyOf(all, n);
        Arrays.sort(disc);
    }

    void tick(Built b) {
        switch (b.def.id()) {
            case "str.turret" -> turret(b, 1);
            case "str.rampart_turret" -> turret(b, ctx.stats().get(Stat.RAMPART_TURRET_DAMAGE));
            case "str.smelter" -> smelter(b);
            case "str.bore_rig" -> rig(b);
            case "str.relay_gate" -> b.state = "work";
            default -> b.state = "idle";
        }
    }

    private void turret(Built b, float power) {
        float dt = RunContext.DT;
        b.cooldown = Math.max(-dt, b.cooldown - dt);
        if ((b.age + b.id) % LOOK_EVERY == 0) {
            b.target = choose(b);
        }
        EnemyView prey = b.target == 0 ? null : living(b.target);
        if (prey == null) {
            b.state = "idle";
            return;
        }
        b.state = "work";
        float dx = prey.body().centerX() - b.box.centerX();
        float dy = prey.body().centerY() - b.box.centerY();
        float goal = (float) StrictMath.atan2(dy, dx);
        float off = goal - b.aim;
        off -= (float) (2 * Math.PI) * Math.round(off / (float) (2 * Math.PI));
        b.aim += Math.clamp(off, -TURRET_TURN * dt, TURRET_TURN * dt);
        if (Math.abs(off) > 0.2f || b.cooldown > 1e-4f) {
            return;
        }
        b.cooldown += 1 / (TURRET_RATE * ctx.stats().get(Stat.STRUCTURE_SPEED));
        float ax = (float) StrictMath.cos(goal);
        float ay = (float) StrictMath.sin(goal);
        int life = Math.round(TURRET_REACH / TURRET_SPEED / dt);
        float start = Foes.muzzle(ctx, b.box.centerX(), b.box.centerY(), ax, ay, TURRET_MUZZLE);
        ctx.projectiles().fire(new Projectiles.Spec("shot.turret", 0, 1, life, TURRET_DAMAGE * power, Damage.Kind.BULLET, 0,
                0, true, 0, 0, 0, Mat.AIR, 0), Team.FRIENDLY, b.id, b.box.centerX() + ax * start, b.box.centerY() + ay * start, ax * TURRET_SPEED,
                ay * TURRET_SPEED);
        ctx.events().cue("sfx.turret_shot", b.box.centerX(), b.box.centerY());
    }

    private static float muzzleX(Built b, float ax) {
        return b.box.centerX() + ax * TURRET_MUZZLE;
    }

    private static float muzzleY(Built b, float ay) {
        return b.box.centerY() + ay * TURRET_MUZZLE;
    }

    /** The nearest enemy in reach that the muzzle can see, or 0. */
    private int choose(Built b) {
        for (EnemyView e : Foes.near(ctx, b.box.centerX(), b.box.centerY(), TURRET_REACH)) {
            float dx = e.body().centerX() - b.box.centerX();
            float dy = e.body().centerY() - b.box.centerY();
            float d = Math.max(1, (float) Math.sqrt(dx * dx + dy * dy));
            if (d <= TURRET_MUZZLE || Foes.sees(ctx, muzzleX(b, dx / d), muzzleY(b, dy / d), e.body())) {
                return e.id();
            }
        }
        return 0;
    }

    private EnemyView living(int id) {
        for (EnemyView e : ctx.swarm().living()) {
            if (e.id() == id) {
                return e;
            }
        }
        return null;
    }

    private void smelter(Built b) {
        if (b.fuel <= 0) {
            b.state = "idle";
            return;
        }
        b.state = "work";
        b.fuel = Math.max(0, b.fuel - RunContext.DT);
        int intensity = Math.round(SMELTER_INTENSITY * ctx.stats().get(Stat.STRUCTURE_SPEED));
        ctx.heat(new HeatZone((int) b.box.centerX(), (int) b.box.centerY(), SMELTER_RADIUS, intensity, false));
    }

    private void rig(Built b) {
        if (b.age % SOAK_EVERY == 0) {
            soak(b);
            b.target = 0;
        }
        b.state = "idle";
        if (b.stored < RIG_CELLS && b.target < disc.length) {
            b.carry += RIG_RATE * ctx.stats().get(Stat.STRUCTURE_SPEED) * RunContext.DT;
            while (b.carry >= 1 && b.stored < RIG_CELLS && mineOne(b)) {
                b.carry -= 1;
            }
            b.carry = Math.min(b.carry, 1);
            b.state = b.target < disc.length ? "work" : "idle";
        }
        if (b.state.equals("work") && b.age % NOISE_EVERY == 0) {
            ctx.director().noise(1);
        }
        float reach = ctx.stats().get(Stat.PICKUP_RADIUS);
        if (b.stored >= Resources.CELLS_PER_UNIT && !ctx.player().dead()
                && Foes.distance(b.box, ctx.player().body().centerX(), ctx.player().body().centerY()) <= reach) {
            unload(b);
        }
    }

    private boolean mineOne(Built b) {
        for (; b.target < disc.length; b.target++) {
            int x = (int) b.box.centerX() + (disc[b.target] & 0xFF) - 64;
            int y = (int) b.box.centerY() + (disc[b.target] >>> 8 & 0xFF) - 64;
            int mat = ctx.world().mat(x, y);
            if (Materials.is(mat, Materials.ORE)) {
                ctx.world().set(x, y, 0);
                // The rig quenches what it digs, so ember comes out whole.
                b.store.cells[mat == Mat.EMBER ? Mat.EMBER_QUENCHED : mat]++;
                b.stored++;
                return true;
            }
        }
        return false;
    }

    /** Keeps blastspar in reach wet, so that neither the bit nor a spark sets it off. */
    private void soak(Built b) {
        for (int o : disc) {
            int x = (int) b.box.centerX() + (o & 0xFF) - 64;
            int y = (int) b.box.centerY() + (o >>> 8 & 0xFF) - 64;
            int c = ctx.world().get(x, y);
            if (Cell.mat(c) == Mat.BLASTSPAR && Cell.timer(c) <= WET) {
                ctx.world().set(x, y, Cell.withTimer(c, WET));
            }
        }
    }

    void unload(Built b) {
        ctx.loot().mined(b.store, Loot.Method.RIG, b.box.centerX(), b.box.y - 2);
        b.store.clear();
        b.stored = 0;
    }
}
