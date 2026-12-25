package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;

/**
 * Baseline contact rules: walking, steps, one-way floors, digging and plain round blasts.
 *
 * <p>Still to do (simulation workstream): pushing loose powder aside, blast rays with shadows, debris and ignition.
 */
public final class GridTerrain implements Terrain {
    private static final int MAX_RADIUS = 64;
    /** Powder falling at least this fast does not hold anything up. */
    private static final int FALLING = 4;

    private final CellWorld world;
    private final Debris debris;
    private final Rng rng;
    /** Offsets of a disc, nearest first, packed as distance squared, dy + 64, dx + 64. */
    private final int[] disc;

    public GridTerrain(CellWorld world, Debris debris, Rng rng) {
        this.world = world;
        this.debris = debris;
        this.rng = rng;
        int n = 0;
        int[] all = new int[(2 * MAX_RADIUS + 1) * (2 * MAX_RADIUS + 1)];
        for (int dy = -MAX_RADIUS; dy <= MAX_RADIUS; dy++) {
            for (int dx = -MAX_RADIUS; dx <= MAX_RADIUS; dx++) {
                int d2 = dx * dx + dy * dy;
                if (d2 <= MAX_RADIUS * MAX_RADIUS) {
                    all[n++] = d2 << 16 | dy + MAX_RADIUS << 8 | dx + MAX_RADIUS;
                }
            }
        }
        disc = Arrays.copyOf(all, n);
        Arrays.sort(disc);
    }

    private static boolean blocks(int cell) {
        int m = cell & Cell.MAT_MASK;
        return switch (Materials.KIND[m]) {
            case SOLID -> !Materials.is(m, Materials.ONE_WAY);
            case POWDER -> Cell.aux(cell) < FALLING;
            default -> false;
        };
    }

    @Override
    public boolean isFree(int x, int y, int w, int h) {
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                if (blocks(world.get(xx, yy))) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public void move(Body b, float dt) {
        b.hitLeft = b.hitRight = b.hitCeiling = false;
        boolean wasGrounded = b.onGround;
        moveSideways(b, b.vx * dt, wasGrounded);
        moveVertically(b, b.vy * dt);
        b.onGround = b.vy >= 0 && standing(b, floor(b.x), floor(b.y));
        if (!b.onGround && wasGrounded && b.vy >= 0) {
            followDown(b);
        }
        if (b.onGround) {
            b.vy = 0;
            b.y = floor(b.y);
        }
        sense(b);
    }

    private void moveSideways(Body b, float dx, boolean grounded) {
        int step = dx < 0 ? -1 : 1;
        int at = floor(b.x);
        float goal = b.x + dx;
        int end = floor(goal);
        while (at != end) {
            int side = step < 0 ? at - 1 : at + b.w;
            int top = floor(b.y);
            if (!isFree(side, top, 1, b.h)) {
                int climb = grounded ? climb(b, at + step, top) : 0;
                if (climb == 0) {
                    b.hitLeft = step < 0;
                    b.hitRight = step > 0;
                    b.vx = 0;
                    b.x = at;
                    return;
                }
                b.y = top - climb;
            }
            at += step;
        }
        b.x = goal;
    }

    private int climb(Body b, int x, int y) {
        for (int up = 1; up <= b.stepUp; up++) {
            if (isFree(x, y - up, b.w, b.h)) {
                return up;
            }
        }
        return 0;
    }

    private void moveVertically(Body b, float dy) {
        int left = floor(b.x);
        int at = floor(b.y);
        float goal = b.y + dy;
        int end = floor(goal);
        while (at != end) {
            if (dy > 0 ? standing(b, left, at) : !isFree(left, at - 1, b.w, 1)) {
                b.hitCeiling = dy < 0;
                b.vy = 0;
                b.y = at;
                return;
            }
            at += dy > 0 ? 1 : -1;
        }
        b.y = goal;
    }

    private void followDown(Body b) {
        int left = floor(b.x);
        int top = floor(b.y);
        for (int down = 1; down <= b.stepDown; down++) {
            if (standing(b, left, top + down)) {
                b.y = top + down;
                b.onGround = true;
                return;
            }
        }
    }

    /** Is there floor right under a box at this place? A one-way floor counts if the feet are above it, not inside. */
    private boolean standing(Body b, int left, int top) {
        int row = top + b.h;
        for (int x = left; x < left + b.w; x++) {
            int c = world.get(x, row);
            if (blocks(c)) {
                return true;
            }
            if (!b.dropThrough && Materials.is(c & Cell.MAT_MASK, Materials.ONE_WAY)
                    && !Materials.is(world.mat(x, row - 1), Materials.ONE_WAY)) {
                return true;
            }
        }
        return false;
    }

    private void sense(Body b) {
        int left = floor(b.x);
        int top = floor(b.y);
        b.touchLo = b.touchHi = 0;
        b.liquidMat = Mat.AIR;
        int wet = 0;
        int falling = 0;
        for (int y = top - 1; y <= top + b.h; y++) {
            for (int x = left - 1; x <= left + b.w; x++) {
                int c = world.get(x, y);
                b.touch(c);
                boolean inside = x >= left && x < left + b.w && y >= top && y < top + b.h;
                if (inside && Materials.KIND[c & Cell.MAT_MASK] == Kind.LIQUID) {
                    wet++;
                    b.liquidMat = c & Cell.MAT_MASK;
                }
                if (inside && Materials.KIND[c & Cell.MAT_MASK] == Kind.POWDER && !blocks(c)) {
                    falling++;
                }
            }
        }
        b.fallingCells = falling;
        b.submerged = wet / (float) (b.w * b.h);
        b.groundMat = b.onGround ? world.mat(floor(b.centerX()), top + b.h) : Mat.AIR;
    }

    @Override
    public long nearestFree(int x, int y, int w, int h, int maxDist) {
        int reach = Math.min(maxDist, MAX_RADIUS);
        for (int o : disc) {
            if (o >>> 16 > reach * reach) {
                break;
            }
            int px = x + dx(o);
            int py = y + dy(o);
            if (isFree(px, py, w, h)) {
                return Terrain.pack(px, py);
            }
        }
        return NOWHERE;
    }

    private static int dx(int offset) {
        return (offset & 0xFF) - MAX_RADIUS;
    }

    private static int dy(int offset) {
        return (offset >>> 8 & 0xFF) - MAX_RADIUS;
    }

    @Override
    public boolean raycast(float x0, float y0, float x1, float y1, Hit out) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        int x = floor(x0);
        int y = floor(y0);
        int stepX = dx < 0 ? -1 : 1;
        int stepY = dy < 0 ? -1 : 1;
        float perX = dx == 0 ? Float.POSITIVE_INFINITY : Math.abs(1 / dx);
        float perY = dy == 0 ? Float.POSITIVE_INFINITY : Math.abs(1 / dy);
        float nextX = dx == 0 ? Float.POSITIVE_INFINITY : (stepX > 0 ? x + 1 - x0 : x0 - x) * perX;
        float nextY = dy == 0 ? Float.POSITIVE_INFINITY : (stepY > 0 ? y + 1 - y0 : y0 - y) * perY;
        float t = 0;
        out.nx = 0;
        out.ny = 0;
        while (t <= 1) {
            int c = world.get(x, y);
            if (blocks(c)) {
                out.x = x;
                out.y = y;
                out.mat = c & Cell.MAT_MASK;
                out.dist = t * (float) Math.sqrt(dx * dx + dy * dy);
                return true;
            }
            if (nextX < nextY) {
                t = nextX;
                nextX += perX;
                x += stepX;
                out.nx = -stepX;
                out.ny = 0;
            } else {
                t = nextY;
                nextY += perY;
                y += stepY;
                out.nx = 0;
                out.ny = -stepY;
            }
        }
        return false;
    }

    @Override
    public float dig(int x, int y, int radius, float energy, Yield out) {
        int left = Math.round(energy * 16);
        for (int o : disc) {
            if (left <= 0 || o >>> 16 > radius * radius) {
                break;
            }
            left -= spend(x + dx(o), y + dy(o), left, out);
        }
        return Math.max(0, left) / 16f;
    }

    /** Puts up to {@code e16} of dig energy into a cell and returns what it took. */
    private int spend(int x, int y, int e16, Yield out) {
        int c = world.get(x, y);
        int m = c & Cell.MAT_MASK;
        int cost = Materials.DIG_E16[m];
        if (cost == 0) {
            return 0;
        }
        boolean solid = Materials.KIND[m] == Kind.SOLID;
        int need = Math.max(1, cost - (solid ? Cell.aux(c) : 0));
        if (e16 < need) {
            if (solid) {
                world.set(x, y, Cell.withAux(c, Cell.aux(c) + e16));
            }
            return e16;
        }
        out.cells[m]++;
        boolean rubble = (m == Mat.STONE || m == Mat.BASALT || m == Mat.CLAY) && rng.chance(0.3f);
        world.set(x, y, rubble ? CellWorld.fresh(Mat.GRAVEL, Cell.shade(c)) : 0);
        return need;
    }

    @Override
    public void explode(Blast blast, Yield out) {
        debris.spark(0xffe28aff, blast.x(), blast.y(), 0, -60, 12);
        int r = Math.min(blast.radius(), MAX_RADIUS);
        for (int o : disc) {
            int d2 = o >>> 16;
            if (d2 > r * r) {
                return;
            }
            float share = 1 - 0.8f * (float) Math.sqrt(d2) / r;
            spend(blast.x() + dx(o), blast.y() + dy(o), Math.round(blast.power() * share * 16), out);
        }
    }

    @Override
    public int siphon(int x, int y, int radius, int mat, int max, Hit out) {
        int taken = 0;
        out.mat = mat < 0 ? Mat.AIR : mat;
        for (int o : disc) {
            if (taken >= max || o >>> 16 > radius * radius) {
                break;
            }
            int m = world.mat(x + dx(o), y + dy(o));
            if (Materials.KIND[m] == Kind.LIQUID && (out.mat == Mat.AIR || out.mat == m)) {
                out.mat = m;
                world.set(x + dx(o), y + dy(o), 0);
                taken++;
            }
        }
        return taken;
    }

    private static int floor(float v) {
        return (int) Math.floor(v);
    }
}
