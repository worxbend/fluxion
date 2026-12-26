package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Projectiles;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.combat.Foes;
import io.worxbend.lodeember.core.combat.Kindle;
import io.worxbend.lodeember.core.combat.Lightning;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** What one shot of each weapon does, to enemies and to the ground. Numbers of the weapons are in {@link Weapons}. */
final class Firing {
    /** How far in front of the body's centre a shot begins. */
    private static final float MUZZLE = 9;
    private static final float SCATTER = 0.2f;
    private static final int GUST_REACH = 62;
    private static final int GUST_CELLS = 170;
    private static final float SCATTER_KICK = 60;
    private static final float MORTAR_KICK = 40;
    /** Share of normal gravity on a mortar shell. */
    private static final float SHELL_WEIGHT = 0.6f;
    private static final float GRAVITY = 520;
    private static final int FREEZE_RADIUS = 5;
    private static final int CHAIN_JUMPS = 3;
    private static final float CHAIN_RADIUS = 70;
    private static final float CHAIN_FADE = 0.7f;
    private static final int GLASS_CELLS = 10;
    // Overclocks: one card per weapon that changes what it does.
    private static final int CONDUCTIVE_JUMPS = 6;
    /** Shrapnel: loose cells blown away that make one more pellet, and how many pellets at most. */
    private static final int CELLS_PER_PELLET = 20;
    private static final int MORE_PELLETS = 6;
    private static final int CLUSTER = 3;
    private static final float CLUSTER_ANGLE = 0.12f;
    private static final float CLUSTER_RADIUS = 11;
    private static final float CLUSTER_DAMAGE = 0.45f;

    private final RunContext ctx;
    private final Body body;
    private final Lightning lightning;
    private final Rng rng;
    private final Terrain.Hit hit = new Terrain.Hit();
    private float damage;

    Firing(RunContext ctx, Body body, Lightning lightning) {
        this.ctx = ctx;
        this.body = body;
        this.lightning = lightning;
        rng = ctx.rng("weapons");
    }

    /** @param fury extra factor on the damage */
    void shoot(WeaponDef gun, Aim aim, float fury) {
        damage = gun.damage() * ctx.stats().get(Stat.WEAPON_DAMAGE) * fury;
        switch (gun.id()) {
            case "wpn.rivet_gun" -> rivet(gun, aim);
            case "wpn.scattergun" -> scatter(gun, aim);
            case "wpn.mortar" -> shell(gun, aim);
            case "wpn.flamer" -> flame(gun, aim);
            case "wpn.cryo_lance" -> freeze(gun, aim);
            case "wpn.arc_coil" -> arc(gun, aim);
            default -> throw new IllegalStateException("No firing rule for " + gun.id());
        }
    }

    // Shots

    private void rivet(WeaponDef gun, Aim aim) {
        launch("shot.rivet", gun, aim, rng.range(-0.015f, 0.015f), true);
        ctx.events().cue("sfx.rivet_shot", aim.x(), aim.y());
    }

    private void scatter(WeaponDef gun, Aim aim) {
        int blown = gust(aim);
        int pellets = gun.pellets() + (has("up.oc_scatter") ? Math.min(MORE_PELLETS, blown / CELLS_PER_PELLET) : 0);
        for (int i = 0; i < pellets; i++) {
            float even = pellets == 1 ? 0 : 2f * i / (pellets - 1) - 1;
            launch("shot.pellet", gun, aim, even * SCATTER + rng.range(-0.03f, 0.03f), false);
        }
        kick(aim, SCATTER_KICK);
        ctx.events().cue("sfx.scatter_shot", aim.x(), aim.y());
    }

    private void launch(String sprite, WeaponDef gun, Aim aim, float angle, boolean sticks) {
        float start = Foes.muzzle(ctx, aim.x(), aim.y(), aim.dx(), aim.dy(), MUZZLE);
        int life = Math.max(1, Math.round(gun.reach() / gun.speed() / RunContext.DT));
        int status = rollStatus();
        ctx.projectiles().fire(new Projectiles.Spec(sprite, 0, 1, life, damage, Damage.Kind.BULLET, status,
                seconds(status), sticks, gun.digEnergy(), 0, 0, Mat.AIR, 0), Team.FRIENDLY, TargetGroup.PLAYER,
                aim.atX(start), aim.atY(start), aim.turnedX(angle) * gun.speed(), aim.turnedY(angle) * gun.speed());
    }

    /** The blast of air in front of the scattergun: loose powder and liquid fly away, nearest first. Returns how much. */
    private int gust(Aim aim) {
        CellWorld world = ctx.world();
        int[] found = new int[(2 * GUST_REACH + 1) * (2 * GUST_REACH + 1)];
        int n = 0;
        int left = (int) Math.floor(aim.x()) - GUST_REACH;
        int top = (int) Math.floor(aim.y()) - GUST_REACH;
        for (int ry = 0; ry <= 2 * GUST_REACH; ry++) {
            for (int rx = 0; rx <= 2 * GUST_REACH; rx++) {
                Kind kind = Materials.KIND[world.mat(left + rx, top + ry)];
                if (kind != Kind.POWDER && kind != Kind.LIQUID) {
                    continue;
                }
                float dx = left + rx + 0.5f - aim.x();
                float dy = top + ry + 0.5f - aim.y();
                float along = dx * aim.dx() + dy * aim.dy();
                float aside = Math.abs(dx * aim.dy() - dy * aim.dx());
                if (along >= 3 && along <= GUST_REACH && aside <= 4 + along * 0.4f) {
                    found[n++] = (int) along << 16 | ry << 8 | rx;
                }
            }
        }
        Arrays.sort(found, 0, n);
        int blown = 0;
        for (int i = 0; i < n && blown < GUST_CELLS; i++) {
            int x = left + (found[i] & 0xFF);
            int y = top + (found[i] >>> 8 & 0xFF);
            if (sheltered(aim, x, y)) {
                continue;
            }
            float speed = 280 - 2.5f * (found[i] >>> 16);
            // Always up as well: a shot into the ground splashes, it does not push the ground deeper.
            float lift = rng.range(120, 260) + Math.max(0, -aim.dy()) * speed;
            ctx.debris().eject(x, y, aim.dx() * speed * 0.7f + rng.range(-60, 60), -lift);
            blown++;
        }
        return blown;
    }

    private boolean has(String card) {
        return ctx.stats().rank(card) > 0;
    }

    /** True if rock stands between the hands and a cell. Unlike a ray for shots, this passes through loose powder. */
    private boolean sheltered(Aim aim, int x, int y) {
        float dx = x + 0.5f - aim.x();
        float dy = y + 0.5f - aim.y();
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        for (int i = 1; i < steps; i++) {
            int m = ctx.world().mat((int) Math.floor(aim.x() + dx * i / steps), (int) Math.floor(aim.y() + dy * i / steps));
            if (Materials.KIND[m] == Kind.SOLID && !Materials.is(m, Materials.ONE_WAY)) {
                return true;
            }
        }
        return false;
    }

    private void kick(Aim aim, float speed) {
        body.vx -= aim.dx() * speed;
        body.vy -= aim.dy() * speed;
    }

    private void shell(WeaponDef gun, Aim aim) {
        float[] v = lob(aim.targetX() - aim.atX(MUZZLE), aim.targetY() - aim.atY(MUZZLE), gun.speed(), aim);
        float start = Foes.muzzle(ctx, aim.x(), aim.y(), aim.dx(), aim.dy(), MUZZLE);
        boolean cluster = has("up.oc_mortar");
        int radius = Math.round((cluster ? CLUSTER_RADIUS : gun.blastRadius()) * ctx.stats().get(Stat.BLAST_RADIUS));
        int shells = cluster ? CLUSTER : 1;
        for (int i = 0; i < shells; i++) {
            float turn = (i - (shells - 1) / 2f) * CLUSTER_ANGLE;
            float cos = (float) StrictMath.cos(turn);
            float sin = (float) StrictMath.sin(turn);
            int status = rollStatus();
            ctx.projectiles().fire(new Projectiles.Spec("shot.shell", SHELL_WEIGHT, 2, 240, damage * (cluster ? CLUSTER_DAMAGE : 1),
                    Damage.Kind.BLAST, status, seconds(status), false, 0, radius, gun.digEnergy(), Mat.AIR, 0), Team.FRIENDLY,
                    TargetGroup.PLAYER, aim.atX(start), aim.atY(start), v[0] * cos - v[1] * sin, v[0] * sin + v[1] * cos);
        }
        kick(aim, MORTAR_KICK);
        ctx.events().cue("sfx.mortar_shot", aim.x(), aim.y());
    }

    /** The flat arc that comes down on the aim point, or the widest one towards it if that is out of range. */
    private static float[] lob(float dx, float dy, float speed, Aim aim) {
        float g = GRAVITY * SHELL_WEIGHT;
        float ax = Math.abs(dx);
        if (ax < 4) {
            return new float[] {aim.dx() * speed, aim.dy() * speed};
        }
        float v2 = speed * speed;
        float under = v2 * v2 - g * (g * ax * ax - 2 * dy * v2);
        float slope = under < 0 ? v2 / (g * ax) : (v2 - (float) Math.sqrt(under)) / (g * ax);
        float across = speed / (float) Math.sqrt(1 + slope * slope);
        return new float[] {Math.signum(dx) * across, -slope * across};
    }

    // Streams

    private void flame(WeaponDef gun, Aim aim) {
        float reach = reachOf(aim, gun.reach());
        for (EnemyView e : Foes.cone(ctx, aim.x(), aim.y(), aim.dx(), aim.dy(), reach, 3, 0.18f)) {
            ctx.targets().damage(e.id(), new Damage(damage, Damage.Kind.FIRE, TargetGroup.PLAYER, 0, 0, Status.BURNING, 0));
        }
        if (reach > MUZZLE + 2) {
            for (int i = 0; i < 4; i++) {
                float angle = rng.range(-0.14f, 0.14f);
                float speed = rng.range(210, 300);
                ctx.debris().spray(Mat.OIL | Cell.BURNING, aim.atX(MUZZLE), aim.atY(MUZZLE), aim.turnedX(angle) * speed,
                        aim.turnedY(angle) * speed - 30);
            }
        }
        int ex = (int) Math.floor(aim.atX(reach));
        int ey = (int) Math.floor(aim.atY(reach));
        Kindle.at(ctx.world(), ex, ey, 2, 3);
        ctx.heat(new HeatZone(ex, ey, 9, 60, false));
        ctx.events().emit(new GameEvent.Beam("vfx.flame", aim.atX(MUZZLE), aim.atY(MUZZLE), aim.atX(reach), aim.atY(reach)));
    }

    /** Stops at the first liquid, so that its surface freezes into a bridge. */
    private void freeze(WeaponDef gun, Aim aim) {
        CellWorld world = ctx.world();
        float reach = MUZZLE + 3;
        while (reach < gun.reach()) {
            int m = world.mat((int) Math.floor(aim.atX(reach)), (int) Math.floor(aim.atY(reach)));
            Kind k = Materials.KIND[m];
            if (k == Kind.LIQUID && m != Mat.CRYO || Materials.blocks(m) && !Materials.is(m, Materials.ONE_WAY)) {
                break;
            }
            reach++;
        }
        reach = Math.min(reach, gun.reach());
        for (EnemyView e : Foes.cone(ctx, aim.x(), aim.y(), aim.dx(), aim.dy(), reach + 4, 4, 0.04f)) {
            // No roll for fire here: it would undo the chill.
            ctx.targets().damage(e.id(), new Damage(damage, Damage.Kind.COLD, TargetGroup.PLAYER, 0, 0, Status.CHILLED, 0));
        }
        int ex = (int) Math.floor(aim.atX(reach));
        int ey = (int) Math.floor(aim.atY(reach));
        if (Frost.at(world, ex, ey, FREEZE_RADIUS, body) > 12) {
            ctx.events().cue("sfx.freeze", ex, ey);
        }
        if (reach > MUZZLE + 6) {
            for (int i = 0; i < 2; i++) {
                ctx.debris().spray(Mat.CRYO, aim.atX(reach - 3), aim.atY(reach - 3), aim.dx() * 30 + rng.range(-50, 50),
                        aim.dy() * 30 + rng.range(-60, 20));
            }
        }
        // Held back near the body: a zone spares nobody, and would freeze a swimmer in.
        if (reach > MUZZLE + 14) {
            ctx.heat(new HeatZone(ex, ey, 10, 60, true));
        }
        ctx.events().emit(new GameEvent.Beam("vfx.cryo", aim.atX(MUZZLE), aim.atY(MUZZLE), aim.atX(reach), aim.atY(reach)));
    }

    private float reachOf(Aim aim, float reach) {
        return ctx.terrain().raycast(aim.x(), aim.y(), aim.atX(reach), aim.atY(reach), hit) ? Math.max(1, hit.dist) : reach;
    }

    // Electricity

    /** Finds an enemy near the line of aim, else strikes what is there: water, metal and iron carry it on. */
    private void arc(WeaponDef gun, Aim aim) {
        ctx.events().cue("sfx.arc_zap", aim.x(), aim.y());
        float amount = damage * (((ctx.player().status() & Status.WET) != 0) ? 1.5f : 1);
        Set<Integer> struck = Lightning.nobody();
        List<EnemyView> ahead = Foes.cone(ctx, aim.x(), aim.y(), aim.dx(), aim.dy(), gun.reach(), 6, 0.35f);
        if (!ahead.isEmpty()) {
            EnemyView first = ahead.getFirst();
            float x = first.body().centerX();
            float y = first.body().centerY();
            struck.add(first.id());
            lightning.bolt(aim.atX(MUZZLE), aim.atY(MUZZLE), x, y);
            int status = rollStatus();
            ctx.targets().damage(first.id(), new Damage(amount, Damage.Kind.ARC, TargetGroup.PLAYER, 0, 0, status, seconds(status)));
            boolean conductive = has("up.oc_arc");
            lightning.chain(x, y, conductive ? CONDUCTIVE_JUMPS : CHAIN_JUMPS, CHAIN_RADIUS, amount, CHAIN_FADE, conductive,
                    TargetGroup.PLAYER, struck);
            int foot = (int) Math.floor(first.body().footY());
            if (lightning.electrify((int) Math.floor(x), foot, amount, TargetGroup.PLAYER, struck) == 0) {
                lightning.electrify((int) Math.floor(x), (int) Math.floor(y), amount, TargetGroup.PLAYER, struck);
            }
            return;
        }
        float reach = MUZZLE;
        int x = 0;
        int y = 0;
        int mat = Mat.AIR;
        for (; reach <= gun.reach(); reach++) {
            x = (int) Math.floor(aim.atX(reach));
            y = (int) Math.floor(aim.atY(reach));
            mat = ctx.world().mat(x, y);
            if (Materials.is(mat, Materials.CONDUCTS) || Materials.blocks(mat) && !Materials.is(mat, Materials.ONE_WAY)) {
                break;
            }
        }
        reach = Math.min(reach, gun.reach());
        lightning.bolt(aim.atX(MUZZLE), aim.atY(MUZZLE), aim.atX(reach), aim.atY(reach));
        lightning.electrify(x, y, amount, TargetGroup.PLAYER, struck);
        scorch(aim, x, y, mat);
    }

    /** The mark a bolt leaves: water boils, sand melts to glass, fuel catches fire. */
    private void scorch(Aim aim, int x, int y, int mat) {
        CellWorld world = ctx.world();
        if (mat == Mat.WATER) {
            for (int i = 0; i < 6; i++) {
                int xx = x + rng.between(-2, 2);
                int yy = y + rng.between(-1, 2);
                if (world.mat(xx, yy) == Mat.WATER) {
                    world.put(xx, yy, Mat.STEAM);
                }
            }
        } else if (mat == Mat.SAND) {
            float px = x + 0.5f;
            float py = y + 0.5f;
            for (int i = 0; i < GLASS_CELLS; i++) {
                if (world.mat((int) Math.floor(px), (int) Math.floor(py)) == Mat.SAND) {
                    world.put((int) Math.floor(px), (int) Math.floor(py), Mat.QUARTZ);
                }
                px += aim.dx() + rng.range(-0.8f, 0.8f);
                py += aim.dy() + rng.range(-0.8f, 0.8f);
            }
        } else {
            Kindle.at(world, x, y, 1, 3);
        }
    }

    // Level-up effects on every hit

    /** One effect at most: they undo each other. */
    private int rollStatus() {
        if (rng.chance(ctx.stats().get(Stat.IGNITE_CHANCE))) {
            return Status.BURNING;
        }
        return rng.chance(ctx.stats().get(Stat.CHILL_CHANCE)) ? Status.CHILLED : 0;
    }

    private static float seconds(int status) {
        return status == Status.CHILLED ? 1 : 0;
    }
}
