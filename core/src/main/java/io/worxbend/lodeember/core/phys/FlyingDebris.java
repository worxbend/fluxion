package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;

/** Baseline debris in fixed arrays. Full means the new pixel is put back or dropped. */
public final class FlyingDebris implements Debris {
    private static final int CAP = 4096;
    private static final float GRAVITY = 520;

    private final CellWorld world;
    private final float[] x = new float[CAP];
    private final float[] y = new float[CAP];
    private final float[] vx = new float[CAP];
    private final float[] vy = new float[CAP];
    private final int[] cell = new int[CAP];
    private final int[] rgba = new int[CAP];
    private final int[] life = new int[CAP];
    private int count;

    public FlyingDebris(CellWorld world) {
        this.world = world;
    }

    @Override
    public void eject(int cx, int cy, float speedX, float speedY) {
        int c = world.get(cx, cy);
        int m = c & Cell.MAT_MASK;
        if (count == CAP || m == Mat.AIR || Materials.is(m, Materials.INDESTRUCTIBLE)) {
            return;
        }
        world.set(cx, cy, 0);
        add(c & ~Cell.AUX_MASK, 0, cx + 0.5f, cy + 0.5f, speedX, speedY, Integer.MAX_VALUE);
    }

    @Override
    public void spray(int packed, float px, float py, float speedX, float speedY) {
        add(CellWorld.fresh(Cell.mat(packed), count) | packed & ~Cell.MAT_MASK, 0, px, py, speedX, speedY, Integer.MAX_VALUE);
    }

    @Override
    public void spark(int color, float px, float py, float speedX, float speedY, int lifeTicks) {
        add(0, color, px, py, speedX, speedY, lifeTicks);
    }

    private void add(int c, int color, float px, float py, float speedX, float speedY, int ticks) {
        if (count == CAP) {
            return;
        }
        cell[count] = c;
        rgba[count] = color;
        x[count] = px;
        y[count] = py;
        vx[count] = speedX;
        vy[count] = speedY;
        life[count++] = ticks;
    }

    @Override
    public void tick(float dt) {
        for (int i = count - 1; i >= 0; i--) {
            vy[i] += GRAVITY * dt;
            float nx = x[i] + vx[i] * dt;
            float ny = y[i] + vy[i] * dt;
            Kind hit = Materials.KIND[world.mat((int) Math.floor(nx), (int) Math.floor(ny))];
            if (hit == Kind.EMPTY || hit == Kind.GAS || hit == Kind.FIRE) {
                x[i] = nx;
                y[i] = ny;
                if (--life[i] <= 0) {
                    remove(i);
                }
                continue;
            }
            if (cell[i] != 0) {
                settle((int) Math.floor(x[i]), (int) Math.floor(y[i]), cell[i]);
            }
            remove(i);
        }
    }

    /** Writes the cell here or in the first open cell above. */
    private void settle(int cx, int cy, int c) {
        for (int up = 0; up <= 3; up++) {
            if (world.mat(cx, cy - up) == Mat.AIR) {
                world.set(cx, cy - up, c);
                return;
            }
        }
    }

    private void remove(int i) {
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
