package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.util.Rng;
import java.util.Arrays;

/** Contact rules: walking, steps, one-way floors, wading through loose powder, digging and siphoning. */
public final class GridTerrain implements Terrain {
    private static final int MAX_RADIUS = Crater.MAX_RADIUS;
    /** Powder falling at least this fast does not hold anything up. */
    private static final int FALLING = 4;
    /** Loose cells a body moves aside per tick. More than that holds it. */
    private static final int MAX_PUSHED = 24;
    /** Share of broken rock that stays as gravel, and of that the share that jumps out of the hole. */
    private static final float GRAVEL = 0.3f;
    private static final float JUMPS = 0.35f;

    private final CellWorld world;
    private final Debris debris;
    private final Rng rng;
    private final Crater crater;
    /** Offsets of a disc, nearest first, packed as distance squared, dy + 64, dx + 64. */
    private final int[] disc;

    public GridTerrain(CellWorld world, Debris debris, Rng rng) {
        this.world = world;
        this.debris = debris;
        this.rng = rng;
        crater = new Crater(world, debris, rng);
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
        int left = MAX_PUSHED - shakeOff(b);
        moveSideways(b, b.vx * dt, wasGrounded, left);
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

    /** Powder that came to rest inside the box, near the feet, goes to the nearest free cell beside or above it. */
    private int shakeOff(Body b) {
        int left = floor(b.x);
        int top = floor(b.y);
        int moved = 0;
        for (int y = top + b.h - 1; y >= top + b.h - b.looseStep; y--) {
            for (int x = left; x < left + b.w && moved < MAX_PUSHED; x++) {
                if (loose(world.get(x, y))) {
                    int side = x < left + b.w / 2 ? -1 : 1;
                    if (!shove(x, y, side < 0 ? left - 1 : left + b.w, side) && !shove(x, y, side < 0 ? left + b.w : left - 1, -side)) {
                        return moved;
                    }
                    moved++;
                }
            }
        }
        return moved;
    }

    /** Moves a cell to the first open place at or above its height, in the few columns from {@code column} on. */
    private boolean shove(int x, int y, int column, int side) {
        for (int up = 0; up <= 8; up++) {
            for (int n = 0; n < 4; n++) {
                int tx = column + n * side;
                if (world.mat(tx, y - up) == Mat.AIR && world.inside(tx, y - up)) {
                    world.set(tx, y - up, world.get(x, y));
                    world.set(x, y, 0);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean loose(int cell) {
        return Materials.KIND[cell & Cell.MAT_MASK] == Kind.POWDER && blocks(cell);
    }

    /**
     * Clears the column in front of the feet if only loose powder is in the way there. It goes behind the body, into the
     * column the next step leaves free, so there is always room for it.
     *
     * @return cells moved, or -1 if something else blocks or it is too much
     */
    private int push(Body b, int side, int tail, int step, int top, int budget) {
        int n = 0;
        for (int y = top; y < top + b.h; y++) {
            int c = world.get(side, y);
            if (blocks(c)) {
                if (!loose(c) || y < top + b.h - b.looseStep || ++n > budget) {
                    return -1;
                }
            }
        }
        for (int y = top + b.h - 1; y >= top + b.h - b.looseStep; y--) {
            if (loose(world.get(side, y)) && !shove(side, y, tail, -step)) {
                return -1;
            }
        }
        return n;
    }

    private void moveSideways(Body b, float dx, boolean grounded, int budget) {
        int step = dx < 0 ? -1 : 1;
        int at = floor(b.x);
        float goal = b.x + dx;
        int end = floor(goal);
        while (at != end) {
            int side = step < 0 ? at - 1 : at + b.w;
            int top = floor(b.y);
            if (!isFree(side, top, 1, b.h)) {
                int climb = grounded ? climb(b, at + step, top) : 0;
                int pushed = climb > 0 ? 0 : push(b, side, step < 0 ? at + b.w - 1 : at, step, top, budget);
                budget -= Math.max(0, pushed);
                if (climb == 0 && pushed < 0) {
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
        boolean rubble = (m == Mat.STONE || m == Mat.BASALT || m == Mat.CLAY) && rng.chance(GRAVEL);
        world.set(x, y, rubble ? CellWorld.fresh(Mat.GRAVEL, Cell.shade(c)) : 0);
        if (rubble && rng.chance(JUMPS)) {
            debris.eject(x, y, rng.range(-70, 70), rng.range(-130, -30));
        }
        return need;
    }

    @Override
    public void explode(Blast blast, Yield out) {
        crater.open(blast, out);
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
