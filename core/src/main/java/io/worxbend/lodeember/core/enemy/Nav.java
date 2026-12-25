package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.cell.Materials;
import io.worxbend.lodeember.core.gen.Layout;
import java.util.Arrays;

/**
 * Where enemies can go around the player: 128 x 96 nodes of 8 px, looked at a few rows per tick, and one flow field per
 * way of moving. A field runs backwards from the player, so every enemy just walks downhill.
 */
final class Nav {
    static final int NODE = 8;
    static final int W = 128;
    static final int H = 96;
    static final int NONE = Integer.MAX_VALUE;

    /** Directions by bit number, left, right, up, down; the opposite is {@code d ^ 1}. */
    static final int[] DX = {-1, 1, 0, 0};
    static final int[] DY = {0, 0, -1, 1};
    private static final int UP = 2;
    private static final int DOWN = 3;

    private static final int ROWS_PER_TICK = 8;
    private static final int CYCLE = H / ROWS_PER_TICK;
    /** Beyond this the player has been teleported and the old picture is useless. */
    private static final int JUMPED = 200;
    /** Cells of an 8 px edge that must be open to pass. */
    private static final int GAP = 5;
    private static final long COLUMN = 0x0101010101010101L;

    private static final int THROUGH_ROCK = 3;
    private static final int BUCKETS = THROUGH_ROCK + 1;

    /** How a creature gets about. */
    enum Mode {
        /** Anything open, whatever the size: tells what is connected to the player. */
        OPEN,
        /** Flies, but needs room. */
        FLY,
        /** Runs on floors, walls and ceilings; through open air only downwards. */
        CLIMB,
        /** Walks, falls and jumps up to four nodes. */
        WALK,
        /** Walks, needs room and barely jumps. */
        HEAVY,
        /** The same, but on its way to ore. */
        ORE,
        /** Goes through any rock it can drill. */
        BORE,
        /** Walks, swims in lava and melts through basalt. */
        MAGMA
    }

    /** Distances in nodes, and from every node the directions that lead closer. */
    static final class Field {
        final int[] dist = new int[W * H];
        final byte[] via = new byte[W * H];
        int x0;
        int y0;
        private long built = Long.MIN_VALUE;
        private long wanted = Long.MIN_VALUE;

        /** Node at a world point, or -1 outside. */
        int at(float x, float y) {
            int nx = Math.floorDiv((int) Math.floor(x) - x0, NODE);
            int ny = Math.floorDiv((int) Math.floor(y) - y0, NODE);
            return nx >= 0 && ny >= 0 && nx < W && ny < H ? ny * W + nx : -1;
        }

        boolean reaches(int n) {
            return n >= 0 && dist[n] != NONE;
        }

        float centerX(int n) {
            return x0 + (n % W) * NODE + NODE / 2f;
        }

        float centerY(int n) {
            return y0 + (n / W) * NODE + NODE / 2f;
        }

        /** The next node on the way, the longer axis first so that paths run diagonally. -1 at the goal. */
        int next(int n, float goalX, float goalY) {
            int ways = via[n];
            if (ways == 0) {
                return -1;
            }
            boolean sideways = Math.abs(goalX - centerX(n)) > Math.abs(goalY - centerY(n));
            int pick = sideways && (ways & 3) != 0 || (ways & 12) == 0 ? ways & 3 : ways & 12;
            int d = Integer.numberOfTrailingZeros(pick);
            return n + DY[d] * W + DX[d];
        }

        /** The best node touching this one, or -1. For bodies whose middle is in a node that counts as closed. */
        int near(int n) {
            int best = -1;
            int bx = n % W;
            int by = n / W;
            for (int y = Math.max(0, by - 1); y <= Math.min(H - 1, by + 1); y++) {
                for (int x = Math.max(0, bx - 1); x <= Math.min(W - 1, bx + 1); x++) {
                    int m = y * W + x;
                    if (dist[m] != NONE && (best < 0 || dist[m] < dist[best])) {
                        best = m;
                    }
                }
            }
            return best;
        }
    }

    /** One look at the cells. */
    private static final class Grid {
        int x0;
        int y0;
        /** Cells that block, one bit each, row by row. */
        final long[] solid = new long[W * H];
        final short[] flags = new short[W * H];
        /** Nodes of air below, 0 when on the floor. */
        final byte[] height = new byte[W * H];
    }

    private static final int LIQUID = 1;
    private static final int LAVA = 1 << 1;
    /** Lava, acid or fire: nobody walks in by choice. */
    private static final int HAZARD = 1 << 2;
    private static final int ORE = 1 << 3;
    private static final int PLATFORM = 1 << 4;
    /** Too hard for a borer. */
    private static final int HARD = 1 << 5;
    /** What blocks here is mostly basalt. */
    private static final int BASALT = 1 << 6;
    /** Next to something to cling to. */
    private static final int SURFACE = 1 << 7;
    /** Space around for a large body. */
    private static final int ROOMY = 1 << 8;
    /** A wall splits it into left and right, or a slab into above and below. */
    private static final int SPLIT_H = 1 << 9;
    private static final int SPLIT_V = 1 << 10;
    /** Clear for 16 px each way: a balloon fits. */
    private static final int AIRY = 1 << 11;

    private static final byte T_SOLID = 1;
    private static final byte T_POWDER = 2;
    private static final byte T_LIQUID = 4;
    private static final byte T_HAZARD = 8;
    private static final byte T_ORE = 16;
    private static final byte T_ONE_WAY = 32;
    private static final byte T_HARD = 64;
    private static final byte[] TRAIT = new byte[Mat.MAX];

    static {
        for (int m = 0; m < Materials.count(); m++) {
            Kind k = Materials.KIND[m];
            boolean oneWay = Materials.is(m, Materials.ONE_WAY);
            int t = oneWay ? T_ONE_WAY : k == Kind.SOLID ? T_SOLID : k == Kind.POWDER ? T_POWDER : k == Kind.LIQUID ? T_LIQUID : 0;
            t |= m == Mat.LAVA || m == Mat.ACID || m == Mat.FIRE || m == Mat.MOLTEN_GOLD ? T_HAZARD : 0;
            t |= Materials.is(m, Materials.ORE) ? T_ORE : 0;
            t |= hard(m) ? T_HARD : 0;
            TRAIT[m] = (byte) t;
        }
    }

    private final CellWorld world;
    private final Layout layout;
    private final Field[] fields = new Field[Mode.values().length];
    /** Open nodes by distance modulo {@link #BUCKETS}, as linked lists. */
    private final int[] head = new int[BUCKETS];
    private final int[] link = new int[W * H];
    private int open;
    private Grid now = new Grid();
    private Grid next = new Grid();
    private boolean ready;
    private boolean siege;
    private int row;
    private long tick;
    private float goalX;
    private float goalY;
    /** Other things worth attacking: x, y and how many nodes further than the player they may count. */
    private final int[] lures = new int[3 * (24 + H)];
    private int lureCount;

    Nav(CellWorld world, Layout layout) {
        this.world = world;
        this.layout = layout;
        for (int i = 0; i < fields.length; i++) {
            fields[i] = new Field();
        }
    }

    /** Rock no borer gets through. */
    static boolean hard(int mat) {
        return mat == Mat.QUARTZ || mat == Mat.OBSIDIAN || mat == Mat.BUILT_METAL || mat == Mat.PLATFORM
                || Materials.is(mat, Materials.INDESTRUCTIBLE);
    }

    void clearLures() {
        lureCount = 0;
    }

    void lure(int x, int y, int handicap) {
        if (3 * lureCount + 3 > lures.length) {
            return;
        }
        int at = lureCount++;
        for (; at > 0 && lures[3 * at - 1] > handicap; at--) {
            System.arraycopy(lures, 3 * at - 3, lures, 3 * at, 3);
        }
        lures[3 * at] = x;
        lures[3 * at + 1] = y;
        lures[3 * at + 2] = handicap;
    }

    /** @param besieged enemies may enter the base */
    void tick(float x, float y, boolean besieged) {
        tick++;
        goalX = x;
        goalY = y;
        boolean jumped = Math.abs(x - now.x0 - W * NODE / 2f) > JUMPED + clampSlack(now.x0, world.w, W)
                || Math.abs(y - now.y0 - H * NODE / 2f) > JUMPED + clampSlack(now.y0, world.h, H);
        if (!ready || jumped || besieged != siege) {
            siege = besieged;
            look();
            return;
        }
        if (row == 0) {
            aim(next);
        }
        scan(next, row, row + ROWS_PER_TICK);
        row += ROWS_PER_TICK;
        if (row == H) {
            finish(next);
            Grid old = now;
            now = next;
            next = old;
            row = 0;
        }
        // One field per tick, so that they do not pile up.
        int turn = (int) (tick % CYCLE);
        if (turn < fields.length && fields[turn].wanted >= tick - 2 * CYCLE) {
            build(Mode.values()[turn]);
        }
    }

    /** At the edge of the world the player is off centre without having jumped. */
    private static int clampSlack(int origin, int size, int nodes) {
        return origin <= 0 || origin >= size - nodes * NODE ? nodes * NODE / 2 : 0;
    }

    /** Everything at once, for the start and after a teleport. */
    private void look() {
        aim(now);
        scan(now, 0, H);
        finish(now);
        ready = true;
        row = 0;
        for (Field f : fields) {
            f.built = Long.MIN_VALUE;
        }
    }

    Field field(Mode mode) {
        Field f = fields[mode.ordinal()];
        f.wanted = tick;
        if (f.built == Long.MIN_VALUE || f.built < tick - 3 * CYCLE) {
            build(mode);
        }
        return f;
    }

    private void aim(Grid g) {
        g.x0 = origin(goalX, world.w, W);
        g.y0 = origin(goalY, world.h, H);
    }

    private static int origin(float goal, int size, int nodes) {
        int at = Math.floorDiv((int) goal, NODE) * NODE - nodes * NODE / 2;
        return Math.clamp(at, 0, Math.max(0, size - nodes * NODE));
    }

    private void scan(Grid g, int from, int to) {
        int[] cells = world.cells;
        for (int ny = from; ny < to; ny++) {
            int y = g.y0 + ny * NODE;
            for (int nx = 0; nx < W; nx++) {
                int n = ny * W + nx;
                int x = g.x0 + nx * NODE;
                if (x + NODE > world.w || y + NODE > world.h || !siege && layout.inBase(x + 4, y + 4)) {
                    g.solid[n] = -1;
                    g.flags[n] = HARD;
                    continue;
                }
                long mask = 0;
                int liquid = 0;
                int hazard = 0;
                int lava = 0;
                int ore = 0;
                int hard = 0;
                int basalt = 0;
                int seen = 0;
                for (int r = 0; r < NODE; r++) {
                    int i = world.idx(x, y + r);
                    for (int c = 0; c < NODE; c++) {
                        int cell = cells[i + c];
                        int m = cell & Cell.MAT_MASK;
                        if (m == 0) {
                            continue;
                        }
                        int t = TRAIT[m];
                        seen |= t;
                        if ((t & T_SOLID) != 0 || (t & T_POWDER) != 0 && Cell.aux(cell) < 4) {
                            mask |= 1L << r * NODE + c;
                            basalt += m == Mat.BASALT ? 1 : 0;
                        }
                        liquid += (t & T_LIQUID) != 0 ? 1 : 0;
                        hazard += (t & T_HAZARD) != 0 ? 1 : 0;
                        lava += m == Mat.LAVA ? 1 : 0;
                        ore += (t & T_ORE) != 0 ? 1 : 0;
                        hard += (t & T_HARD) != 0 ? 1 : 0;
                    }
                }
                g.solid[n] = mask;
                g.flags[n] = (short) ((liquid >= 32 ? LIQUID : 0) | (hazard >= 6 ? HAZARD : 0) | (lava >= 16 ? LAVA : 0)
                        | (ore >= 4 ? ORE : 0) | (hard >= 2 ? HARD : 0) | ((seen & T_ONE_WAY) != 0 ? PLATFORM : 0)
                        | (mask != 0 && basalt >= Long.bitCount(mask) * 3 / 4 ? BASALT : 0));
            }
        }
    }

    /** Works out what depends on the neighbours. */
    private static void finish(Grid g) {
        for (int n = W * H - 1; n >= 0; n--) {
            long s = g.solid[n];
            int f = g.flags[n];
            if (s != 0) {
                long cols = s & s >>> 32;
                cols &= cols >>> 16;
                cols &= cols >>> 8;
                f |= (cols & 0xFF) != 0 && (cols & 0x81) == 0 ? SPLIT_H : 0;
                long rows = s & s >>> 4;
                rows &= rows >>> 2;
                rows &= rows >>> 1;
                rows &= COLUMN;
                f |= rows != 0 && (rows & (1L | 1L << 56)) == 0 ? SPLIT_V : 0;
            }
            int x = n % W;
            int y = n / W;
            // Its own cells, or the near five rows of a neighbour: with one more open it could go through there itself.
            // The corners count too, or nothing would get round a ledge.
            boolean surface = s != 0
                    || x > 0 && (g.solid[n - 1] & 0xF8F8F8F8F8F8F8F8L) != 0 || x < W - 1 && (g.solid[n + 1] & 0x1F1F1F1F1F1F1F1FL) != 0
                    || y > 0 && g.solid[n - W] >>> 24 != 0 || y < H - 1 && (g.solid[n + W] & 0xFFFFFFFFFFL) != 0
                    || x > 0 && y > 0 && (g.solid[n - W - 1] & 0xF8F8F8F8F8000000L) != 0
                    || x < W - 1 && y > 0 && (g.solid[n - W + 1] & 0x1F1F1F1F1F000000L) != 0
                    || x > 0 && y < H - 1 && (g.solid[n + W - 1] & 0xF8F8F8F8F8L) != 0
                    || x < W - 1 && y < H - 1 && (g.solid[n + W + 1] & 0x1F1F1F1F1FL) != 0;
            f |= surface ? SURFACE : 0;
            g.flags[n] = (short) f;
        }
        for (int n = W * H - 1; n >= 0; n--) {
            boolean floor = n >= W * (H - 1) || !passes(g, n, DOWN) || ((g.flags[n] | g.flags[n + W]) & PLATFORM) != 0;
            g.height[n] = (byte) (floor ? 0 : Math.min(100, g.height[n + W] + 1));
        }
        for (int y = 1; y < H - 1; y++) {
            for (int x = 1; x < W - 1; x++) {
                int n = y * W + x;
                int blocked = 0;
                for (int m = n - W; m <= n + W; m += W) {
                    blocked += Long.bitCount(g.solid[m - 1]) + Long.bitCount(g.solid[m]) + Long.bitCount(g.solid[m + 1]);
                }
                boolean airy = g.solid[n] == 0 && Long.bitCount(g.solid[n - 1] & 0xF0F0F0F0F0F0F0F0L) <= 3
                        && Long.bitCount(g.solid[n + 1] & 0x0F0F0F0F0F0F0F0FL) <= 3
                        && Long.bitCount(g.solid[n - W] >>> 32) <= 3 && Long.bitCount(g.solid[n + W] & 0xFFFFFFFFL) <= 3;
                g.flags[n] |= (short) ((blocked <= 230 && Long.bitCount(g.solid[n]) <= 24 ? ROOMY : 0) | (airy ? AIRY : 0));
            }
        }
    }

    /** Is there a hole big enough between a node and its neighbour in a direction? */
    private static boolean passes(Grid g, int n, int dir) {
        int m = n + DY[dir] * W + DX[dir];
        long from = g.solid[n];
        long to = g.solid[m];
        if ((from | to) == 0) {
            return true;
        }
        if (((g.flags[n] | g.flags[m]) & (dir < UP ? SPLIT_H : SPLIT_V)) != 0) {
            return false;
        }
        return switch (dir) {
            case 0 -> Long.bitCount(~(to >>> 7 | from) & COLUMN) >= GAP;
            case 1 -> Long.bitCount(~(from >>> 7 | to) & COLUMN) >= GAP;
            case UP -> Long.bitCount(~(to >>> 56 | from) & 0xFF) >= GAP;
            default -> Long.bitCount(~(from >>> 56 | to) & 0xFF) >= GAP;
        };
    }

    private static boolean travels(Grid g, Mode mode, int n, int dir) {
        int m = n + DY[dir] * W + DX[dir];
        int here = g.flags[n];
        int there = g.flags[m];
        if (mode == Mode.BORE) {
            return (there & (HARD | HAZARD)) == 0 && (dir == DOWN || (here & (SURFACE | LIQUID)) != 0);
        }
        if (mode == Mode.MAGMA) {
            boolean rock = ((here | there) & HARD) == 0 && ((here & BASALT) != 0 && g.solid[n] != 0 || (there & BASALT) != 0 && g.solid[m] != 0);
            return (rock || passes(g, n, dir)) && (dir == DOWN || rock || (here & (LAVA | LIQUID)) != 0
                    || g.height[dir == UP ? m : n] <= 4);
        }
        if (!passes(g, n, dir)) {
            return false;
        }
        if (mode == Mode.OPEN) {
            return true;
        }
        if ((there & HAZARD) != 0 || mode == Mode.FLY && (here & AIRY) == 0
                || (mode == Mode.HEAVY || mode == Mode.ORE) && (there & ROOMY) == 0) {
            return false;
        }
        boolean free = dir == DOWN || (here & LIQUID) != 0 && mode != Mode.FLY;
        return free || switch (mode) {
            case FLY -> (there & LIQUID) == 0;
            case CLIMB -> (here & SURFACE) != 0 || dir < UP && leaps(g, n, dir);
            case WALK -> g.height[dir == UP ? m : n] <= 4;
            default -> g.height[dir == UP ? m : n] <= 2;
        };
    }

    /** Gaps up to 32 px wide are run across: one step out, one step over, one step to the other side. */
    private static boolean leaps(Grid g, int n, int dir) {
        int x = n % W - DX[dir];
        return (g.flags[n + DX[dir]] & SURFACE) != 0 || x >= 0 && x < W && (g.flags[n - DX[dir]] & SURFACE) != 0;
    }

    private void build(Mode mode) {
        Field f = fields[mode.ordinal()];
        Grid g = now;
        f.built = tick;
        f.x0 = g.x0;
        f.y0 = g.y0;
        Arrays.fill(f.dist, NONE);
        Arrays.fill(f.via, (byte) 0);
        Arrays.fill(head, -1);
        open = 0;
        if (mode == Mode.ORE) {
            // Every open node within two of some ore is a table to eat at.
            for (int n = 2 * W; n < W * (H - 2); n++) {
                int x = n % W;
                if (x > 1 && x < W - 2 && (g.flags[n] & ROOMY) != 0 && ((g.flags[n - 1] | g.flags[n + 1] | g.flags[n - W]
                        | g.flags[n + W] | g.flags[n + 2] | g.flags[n - 2] | g.flags[n + 2 * W]) & ORE) != 0) {
                    push(f, n, 0);
                }
            }
        } else {
            seed(f, f.at(goalX, goalY), 0);
        }
        int given = lureCount;
        if (mode != Mode.OPEN && mode != Mode.ORE && mode != Mode.FLY) {
            below(g, f);
        }
        boolean lured = mode != Mode.ORE && mode != Mode.OPEN;
        int waiting = 0;
        for (int level = 0; open > 0 || lured && waiting < lureCount; level++) {
            for (; lured && waiting < lureCount && lures[3 * waiting + 2] <= level; waiting++) {
                seed(f, f.at(lures[3 * waiting], lures[3 * waiting + 1]), level);
            }
            int bucket = level % BUCKETS;
            while (head[bucket] >= 0) {
                int n = head[bucket];
                head[bucket] = link[n];
                open--;
                spread(g, f, mode, n);
            }
        }
        lureCount = given;
    }

    /** Tells the neighbours of a node how far they are. */
    private void spread(Grid g, Field f, Mode mode, int n) {
        int x = n % W;
        int y = n / W;
        for (int d = 0; d < 4; d++) {
            int mx = x + DX[d];
            int my = y + DY[d];
            if (mx < 0 || my < 0 || mx >= W || my >= H) {
                continue;
            }
            int m = my * W + mx;
            if (f.dist[m] <= f.dist[n] || !travels(g, mode, m, d ^ 1)) {
                continue;
            }
            // Melting through rock is slow, so a way round is worth a detour.
            int far = f.dist[n] + (mode == Mode.MAGMA && g.solid[n] != 0 && !passes(g, m, d ^ 1) ? THROUGH_ROCK : 1);
            if (far < f.dist[m]) {
                if (f.dist[m] != NONE) {
                    unlink(m, f.dist[m] % BUCKETS);
                }
                f.via[m] = 0;
                push(f, m, far);
            }
            if (far == f.dist[m]) {
                f.via[m] |= (byte) (1 << (d ^ 1));
            }
        }
    }

    private void push(Field f, int n, int dist) {
        f.dist[n] = dist;
        link[n] = head[dist % BUCKETS];
        head[dist % BUCKETS] = n;
        open++;
    }

    private void unlink(int n, int bucket) {
        int at = head[bucket];
        if (at == n) {
            head[bucket] = link[n];
        } else {
            while (link[at] != n) {
                at = link[at];
            }
            link[at] = link[n];
        }
        open--;
    }

    /** Under a player in mid-air is the next best place for those who cannot fly. */
    private void below(Grid g, Field f) {
        int n = f.at(goalX, goalY);
        for (int k = 1; n >= 0 && n < W * (H - 1) && g.height[n] > 0; k++) {
            n += W;
            lure((int) f.centerX(n), (int) f.centerY(n), k + 6);
        }
    }

    private void seed(Field f, int n, int dist) {
        if (n >= 0 && f.dist[n] == NONE) {
            push(f, n, dist);
        }
    }

    /** The middle of the open cells of a node, right now. False if there are none. */
    boolean opening(Field f, int n, float[] out) {
        int x = f.x0 + (n % W) * NODE;
        int y = f.y0 + (n / W) * NODE;
        int sumX = 0;
        int sumY = 0;
        int open = 0;
        for (int r = 0; r < NODE; r++) {
            for (int c = 0; c < NODE; c++) {
                if (!blocked(world.get(x + c, y + r))) {
                    sumX += c;
                    sumY += r;
                    open++;
                }
            }
        }
        if (open == 0) {
            return false;
        }
        out[0] = x + 0.5f + sumX / (float) open;
        out[1] = y + 0.5f + sumY / (float) open;
        return true;
    }

    /** The rule of {@code Terrain.isFree} for one cell. */
    static boolean blocked(int cell) {
        int t = TRAIT[cell & Cell.MAT_MASK];
        return (t & T_SOLID) != 0 || (t & T_POWDER) != 0 && Cell.aux(cell) < 4;
    }
}
