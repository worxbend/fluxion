package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/**
 * Debris in fixed arrays. When they are full a spark makes room for a material pixel; failing that, a pixel stays in the
 * grid or is dropped, except ore and molten gold, which go straight into the grid instead.
 */
public final class FlyingDebris implements Debris {
    static final int CAP = 4096;
    private static final float GRAVITY = 520;
    private static final float MAX_FALL = 420;
    /** How far a pixel looks for a free cell when it lands. */
    private static final int LANDING = 3;
    /** The same for ore, which must not get lost. */
    private static final int ORE_LANDING = 48;

    private final CellWorld world;
    private final float[] x = new float[CAP];
    private final float[] y = new float[CAP];
    private final float[] vx = new float[CAP];
    private final float[] vy = new float[CAP];
    private final int[] cell = new int[CAP];
    private final int[] rgba = new int[CAP];
    private final int[] life = new int[CAP];
    private int count;
    private int sparks;
    /** Where the search for a spark to replace goes on. */
    private int cursor;
    private int shade;

    public FlyingDebris(CellWorld world) {
        this.world = world;
    }

    private static boolean precious(int c) {
        int m = Cell.mat(c);
        return m == Mat.MOLTEN_GOLD || Materials.is(m, Materials.ORE);
    }

    /** Rock comes off as rubble: a stone pixel stuck to the floor somewhere else would look like a mistake. */
    @Override
    public void eject(int cx, int cy, float speedX, float speedY) {
        int c = world.get(cx, cy);
        int m = Cell.mat(c);
        if (m == Mat.AIR || Materials.is(m, Materials.INDESTRUCTIBLE) || !makeRoom()) {
            return;
        }
        world.set(cx, cy, 0);
        boolean fades = Materials.KIND[m] == Kind.GAS || Materials.KIND[m] == Kind.FIRE;
        int flying = Materials.RUBBLE[m] != Mat.AIR ? CellWorld.fresh(Materials.RUBBLE[m], Cell.shade(c))
                : fades ? c : c & ~Cell.AUX_MASK;
        add(flying, 0, cx + 0.5f, cy + 0.5f, speedX, speedY, Integer.MAX_VALUE);
    }

    @Override
    public void spray(int packed, float px, float py, float speedX, float speedY) {
        int fresh = CellWorld.fresh(Cell.mat(packed), Cell.shade(packed) == 0 ? shade += 7 : Cell.shade(packed));
        int c = Cell.withAux(fresh, Cell.aux(packed) == 0 ? Cell.aux(fresh) : Cell.aux(packed)) | packed & Cell.BURNING;
        c = Cell.withTimer(c, Cell.timer(packed) == 0 ? Cell.timer(fresh) : Cell.timer(packed));
        if (Cell.mat(c) == Mat.AIR) {
            return;
        }
        if (makeRoom()) {
            add(c, 0, px, py, speedX, speedY, Integer.MAX_VALUE);
        } else if (precious(c)) {
            settle((int) Math.floor(px), (int) Math.floor(py), c);
        }
    }

    @Override
    public void spark(int color, float px, float py, float speedX, float speedY, int lifeTicks) {
        if (count < CAP) {
            add(0, color, px, py, speedX, speedY, lifeTicks);
        }
    }

    private boolean makeRoom() {
        if (count < CAP) {
            return true;
        }
        if (sparks == 0) {
            return false;
        }
        while (cell[cursor = (cursor + 1) % CAP] != 0) {
            // There is one somewhere.
        }
        remove(cursor);
        return true;
    }

    private void add(int c, int color, float px, float py, float speedX, float speedY, int ticks) {
        cell[count] = c;
        rgba[count] = color;
        x[count] = px;
        y[count] = py;
        vx[count] = speedX;
        vy[count] = speedY;
        life[count++] = ticks;
        sparks += c == 0 ? 1 : 0;
    }

    @Override
    public void tick(float dt) {
        for (int i = count - 1; i >= 0; i--) {
            vy[i] = Math.min(vy[i] + GRAVITY * dt, MAX_FALL);
            if (--life[i] <= 0) {
                remove(i);
            } else if (!fly(i, vx[i] * dt, vy[i] * dt)) {
                if (cell[i] != 0) {
                    settle((int) Math.floor(x[i]), (int) Math.floor(y[i]), cell[i]);
                }
                remove(i);
            }
        }
    }

    /** Moves in steps of at most one px, so nothing flies through a thin wall. False if something is in the way. */
    private boolean fly(int i, float dx, float dy) {
        int steps = 1 + (int) Math.max(Math.abs(dx), Math.abs(dy));
        for (int s = 0; s < steps; s++) {
            float nx = x[i] + dx / steps;
            float ny = y[i] + dy / steps;
            Kind hit = Materials.KIND[world.mat((int) Math.floor(nx), (int) Math.floor(ny))];
            if (hit != Kind.EMPTY && hit != Kind.GAS && hit != Kind.FIRE) {
                return false;
            }
            x[i] = nx;
            y[i] = ny;
        }
        return true;
    }

    private void settle(int cx, int cy, int c) {
        if (!settle(cx, cy, c, LANDING, false) && precious(c) && !settle(cx, cy, c, ORE_LANDING, false)) {
            settle(cx, cy, c, ORE_LANDING, true);
        }
    }

    /**
     * Writes the cell here or into the nearest open cell, looking upwards first.
     *
     * @param buried takes the place of worthless rock if need be
     */
    private boolean settle(int cx, int cy, int c, int reach, boolean buried) {
        for (int r = 0; r <= reach; r++) {
            for (int up = r; up >= -r; up--) {
                int side = r - Math.abs(up);
                if (place(cx - side, cy - up, c, buried) || place(cx + side, cy - up, c, buried)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean place(int cx, int cy, int c, boolean buried) {
        if (!world.inside(cx, cy)) {
            return false;
        }
        int there = world.get(cx, cy);
        int m = Cell.mat(there);
        Kind k = Materials.KIND[m];
        // Gas gives way to anything but gas, or a leak of methane would eat itself.
        boolean open = k == Kind.EMPTY || k == Kind.FIRE || k == Kind.GAS && Materials.KIND[Cell.mat(c)] != Kind.GAS
                || buried && !precious(there) && m != Mat.BUILT_METAL && !Materials.is(m, Materials.INDESTRUCTIBLE);
        if (open) {
            world.set(cx, cy, c);
        }
        return open;
    }

    private void remove(int i) {
        sparks -= cell[i] == 0 ? 1 : 0;
        int last = --count;
        x[i] = x[last];
        y[i] = y[last];
        vx[i] = vx[last];
        vy[i] = vy[last];
        cell[i] = cell[last];
        rgba[i] = rgba[last];
        life[i] = life[last];
    }

    @Override
    public int count() {
        return count;
    }

    @Override
    public float x(int i) {
        return x[i];
    }

    @Override
    public float y(int i) {
        return y[i];
    }

    @Override
    public int cell(int i) {
        return cell[i];
    }

    @Override
    public int rgba(int i) {
        return rgba[i];
    }
}
