package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.util.Rng;

/**
 * What an explosion does to the grid. Rays run outwards from its centre; each cell on the way breaks if the blast is
 * still stronger there than the cell, and what holds stops the ray, so hard things cast shadows.
 *
 * <p>The strength at a distance is the design's: {@code power} at the centre, 20% of it at the edge. On top of that a ray
 * loses a little to every cell it breaks, so thick rock shelters somewhat too.
 */
final class Crater {
    static final int MAX_RADIUS = 64;
    /** Cells one blast may throw. */
    static final int MAX_THROWN = 400;
    /** Share of a broken cell's cost that the ray has less afterwards. */
    private static final float DRAG = 1 / 16f;
    private static final int SIZE = 2 * MAX_RADIUS + 1;

    private final CellWorld world;
    private final Debris debris;
    private final Rng rng;
    /** Per cell around the centre: blast number * 2, plus 1 if the cell held. */
    private final int[] seen = new int[SIZE * SIZE];
    private int number;
    private int thrown;

    Crater(CellWorld world, Debris debris, Rng rng) {
        this.world = world;
        this.debris = debris;
        this.rng = rng;
    }

    void open(Blast b, Yield out) {
        int r = Math.min(b.radius(), MAX_RADIUS);
        number++;
        thrown = 0;
        int rays = Math.max(8, (int) Math.ceil(4 * Math.PI * r));
        for (int i = 0; i < rays; i++) {
            double angle = 2 * Math.PI * i / rays;
            ray(b, r, (float) StrictMath.cos(angle), (float) StrictMath.sin(angle), out);
        }
        for (int i = 0; i < r; i++) {
            double angle = 2 * Math.PI * rng.unit();
            float speed = rng.range(80, 260);
            debris.spark(rng.chance(0.5f) ? 0xffe28aff : 0xff9a3cff, b.x() + 0.5f, b.y() + 0.5f,
                    (float) StrictMath.cos(angle) * speed, (float) StrictMath.sin(angle) * speed - 40, rng.between(8, 26));
        }
    }

    private void ray(Blast b, int r, float dirX, float dirY, Yield out) {
        float lost = 0;
        for (int d = 0; d <= r; d++) {
            int dx = (int) Math.floor(dirX * d + 0.5f);
            int dy = (int) Math.floor(dirY * d + 0.5f);
            int at = (dy + MAX_RADIUS) * SIZE + dx + MAX_RADIUS;
            if (seen[at] >> 1 == number) {
                if ((seen[at] & 1) != 0) {
                    return;
                }
                continue;
            }
            int x = b.x() + dx;
            int y = b.y() + dy;
            int c = world.get(x, y);
            float share = d / (float) Math.max(1, r);
            float strength = b.power() * (1 - 0.8f * share) - lost;
            boolean passes = hit(b, x, y, c, share, strength, dirX, dirY, out);
            seen[at] = number << 1 | (passes ? 0 : 1);
            if (!passes) {
                return;
            }
            lost += Materials.DIG_E16[Cell.mat(c)] / 16f * DRAG;
        }
    }

    /** Returns false if the cell holds and shelters what is behind it. */
    private boolean hit(Blast b, int x, int y, int c, float share, float strength, float dirX, float dirY, Yield out) {
        int m = Cell.mat(c);
        boolean rim = b.ignites() && share > 0.67f;
        return switch (Materials.KIND[m]) {
            case EMPTY -> {
                if (b.ignites() && share > 0.5f && rng.below(9) == 0) {
                    world.put(x, y, Mat.FIRE);
                } else if (rng.below(14) == 0) {
                    world.put(x, y, Mat.SMOKE);
                }
                yield true;
            }
            case GAS -> {
                // A few flames are enough: the simulation reports the gas they reach, and that makes the next explosion.
                if (m == Mat.METHANE && b.ignites() && rng.below(8) == 0) {
                    world.put(x, y, Mat.FIRE);
                }
                yield true;
            }
            case FIRE -> true;
            case LIQUID -> {
                if (Materials.FLAMMABLE[m] > 0 && b.ignites()) {
                    world.set(x, y, c | Cell.BURNING);
                }
                if (rng.chance(0.4f)) {
                    fling(x, y, share, dirX, dirY);
                }
                yield true;
            }
            case POWDER -> {
                if (rng.chance(0.4f)) {
                    fling(x, y, share, dirX, dirY);
                } else if (rng.chance(0.6f)) {
                    out.cells[m]++;
                    world.set(x, y, 0);
                }
                yield true;
            }
            case SOLID -> solid(x, y, c, m, rim, share, strength, dirX, dirY, out);
        };
    }

    private boolean solid(int x, int y, int c, int m, boolean rim, float share, float strength, float dirX, float dirY, Yield out) {
        if (Materials.is(m, Materials.INDESTRUCTIBLE)) {
            return false;
        }
        if (m == Mat.BLASTSPAR && !Cell.wet(c)) {
            // Goes off by itself a moment later, so that a chain of veins rolls through the rock.
            if (!Cell.lit(c)) {
                world.set(x, y, Cell.withTimer(c, Cell.WET_FULL + rng.between(30, 80)));
            }
            return false;
        }
        if (rim && Materials.FLAMMABLE[m] > 0 && rng.chance(0.5f)) {
            world.set(x, y, c | Cell.BURNING);
            return false;
        }
        int e16 = Math.round(strength * 16);
        if (e16 < Materials.DIG_E16[m] - Cell.aux(c)) {
            if (e16 > 0) {
                world.set(x, y, Cell.withAux(c, Cell.aux(c) + e16));
            }
            return false;
        }
        out.cells[m]++;
        int rubble = Materials.RUBBLE[m];
        if (rubble != Mat.AIR && rng.below(4) == 0) {
            world.set(x, y, CellWorld.fresh(rubble, Cell.shade(c)));
            fling(x, y, share, dirX, dirY);
        } else if (m == Mat.SANDSTONE && rng.chance(0.5f)) {
            world.set(x, y, CellWorld.fresh(Mat.SAND, Cell.shade(c)));
        } else {
            world.set(x, y, 0);
        }
        return true;
    }

    private void fling(int x, int y, float share, float dirX, float dirY) {
        if (thrown < MAX_THROWN) {
            thrown++;
            float speed = (1 - 0.6f * share) * rng.range(90, 280);
            debris.eject(x, y, dirX * speed + rng.range(-30, 30), dirY * speed - rng.range(20, 90));
        }
    }
}
