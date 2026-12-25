package io.worxbend.lodeember.core.cell;

import static io.worxbend.lodeember.core.cell.CellWorld.CHUNK;
import static io.worxbend.lodeember.core.cell.Materials.PHASE;
import static io.worxbend.lodeember.core.cell.Materials.PHASE_FIRE;
import static io.worxbend.lodeember.core.cell.Materials.PHASE_LIQUID;
import static io.worxbend.lodeember.core.cell.Materials.PHASE_POWDER;
import static io.worxbend.lodeember.core.cell.Materials.PHASE_SOLID;
import static io.worxbend.lodeember.core.cell.Materials.WEIGHT;

import io.worxbend.lodeember.core.util.Rng;

/**
 * Moves and reacts the cells of one chunk for one tick. One object per worker; it holds everything a job writes besides
 * the cells themselves: random state, events and the marks of what has to be looked at next tick.
 *
 * <p>It touches cells at most {@link #REACH} outside its chunk. {@link GridCellSim} relies on that when it decides which
 * chunks may run at the same time.
 */
final class ChunkStep {
    /** The longest fall, plus one for the neighbour looked at beyond it. */
    static final int REACH = 9;
    /** Ints a chunk writes into the marks array: a rectangle for itself and each of its 8 neighbours. */
    static final int MARKS = 9 * 4;
    /** Cells that powder may slide down a slope per tick. */
    private static final int SLOPE_RUN = 3;
    /** Powder this high above a cell pushes it out sideways. */
    private static final int LOAD = 7;
    /** Fall speed of liquid that is pressed out of an opening. */
    private static final int SPURT = 10;
    private static final int BUSY = Cell.BURNING | Cell.TIMER_MASK;
    /** Pockets of gas reported per chunk and tick. The rest burns and is reported in the next one. */
    private static final int MAX_GAS_EVENTS = 8;
    private static final boolean[] SLOW = new boolean[Mat.MAX];
    private static final int[] RULES = Reactions.TABLE;

    static {
        for (int m = 0; m < Mat.MAX; m++) {
            SLOW[m] = Reactions.ACTS[m] || Materials.LASTS[m] > 0;
            if (Materials.SPREAD[m] >= REACH) {
                throw new IllegalStateException(Materials.id(m) + " runs further per tick than a chunk may reach");
            }
        }
    }

    final CellEvents events = new CellEvents();
    private final CellWorld world;
    private final int[] cells;
    private final int stride;
    private final int[] near = new int[MARKS];
    private int random;
    private int stamp;
    private int tick;
    private int left;
    private int top;
    // Marks inside the chunk itself, by far the most common.
    private int minX;
    private int minY;
    private int maxX;
    private int maxY;
    private boolean sizzled;
    private int gasEvents;

    ChunkStep(CellWorld world) {
        this.world = world;
        cells = world.cells;
        stride = world.stride;
    }

    /** Works through a rectangle inside one chunk and writes {@link #MARKS} ints of marks at {@code at}. */
    void run(int x0, int y0, int x1, int y1, long seed, long now, int[] marks, int at) {
        random = (int) Rng.mix(seed) | 1;
        tick = (int) now;
        stamp = (tick & 3) << Cell.STAMP_SHIFT;
        left = x0 & -CHUNK;
        top = y0 & -CHUNK;
        sizzled = false;
        gasEvents = 0;
        minX = minY = CHUNK;
        maxX = maxY = -1;
        for (int i = 0; i < MARKS; i += 4) {
            near[i] = near[i + 1] = CHUNK;
            near[i + 2] = near[i + 3] = -1;
        }
        // Bottom to top, so that whatever falls finds the place below it empty already.
        for (int y = y1; y >= y0; y--) {
            // Half as often as the order of the chunks in a row changes. In step with it, one side would always be the
            // slow one, and a flow would pile up at chunk borders.
            int dx = ((tick >> 1 ^ y) & 1) == 0 ? 1 : -1;
            int x = dx > 0 ? x0 : x1;
            int i = world.idx(x, y);
            for (int n = x1 - x0; n >= 0; n--, x += dx, i += dx) {
                int c = cells[i];
                if (c != 0) {
                    visit(i, x, y, c);
                }
            }
        }
        near[16] = Math.min(near[16], minX);
        near[17] = Math.min(near[17], minY);
        near[18] = Math.max(near[18], maxX);
        near[19] = Math.max(near[19], maxY);
        System.arraycopy(near, 0, marks, at, MARKS);
    }

    private void visit(int i, int x, int y, int c) {
        int m = c & 0x7F;
        int phase = PHASE[m];
        if (phase == PHASE_SOLID) {
            if ((c & BUSY) != 0) {
                solid(i, x, y, c, m);
            }
            return;
        }
        if ((c & Cell.STAMP_MASK) == stamp) {
            // Moved already this tick, or an old stamp that happens to match: look again next tick.
            mark(x, y);
            return;
        }
        if (SLOW[m] || (c & Cell.BURNING) != 0) {
            c = act(i, x, y, c, m);
            if (c == 0) {
                return;
            }
        }
        if (phase == PHASE_LIQUID) {
            if (m == Mat.METHANE) {
                liquid(i, x, y, c, m, 0, -1);
            } else {
                liquid(i, x, y, c, m, WEIGHT[m], 1);
            }
        } else if (phase == PHASE_POWDER) {
            powder(i, x, y, c, m);
        } else {
            gas(i, x, y, c, m, phase == PHASE_FIRE);
        }
    }

    private int roll() {
        int r = random;
        r ^= r << 13;
        r ^= r >>> 17;
        r ^= r << 5;
        random = r;
        return r;
    }

    /** True {@code chance} times out of 256. */
    private boolean luck(int chance) {
        return roll() >>> 24 < chance;
    }

    /** Has the next tick look at the 3 x 3 around a cell. */
    private void mark(int x, int y) {
        int lx = x - left;
        int ly = y - top;
        if ((lx - 1 | ly - 1 | CHUNK - 2 - lx | CHUNK - 2 - ly) >= 0) {
            minX = Math.min(minX, lx - 1);
            minY = Math.min(minY, ly - 1);
            maxX = Math.max(maxX, lx + 1);
            maxY = Math.max(maxY, ly + 1);
        } else {
            markAcross(lx, ly);
        }
    }

    private void markAcross(int lx, int ly) {
        for (int cy = ly - 1 >> CellWorld.CHUNK_SHIFT; cy <= ly + 1 >> CellWorld.CHUNK_SHIFT; cy++) {
            for (int cx = lx - 1 >> CellWorld.CHUNK_SHIFT; cx <= lx + 1 >> CellWorld.CHUNK_SHIFT; cx++) {
                int at = (cy + 1) * 12 + (cx + 1) * 4;
                int ox = cx << CellWorld.CHUNK_SHIFT;
                int oy = cy << CellWorld.CHUNK_SHIFT;
                near[at] = Math.min(near[at], Math.max(lx - 1 - ox, 0));
                near[at + 1] = Math.min(near[at + 1], Math.max(ly - 1 - oy, 0));
                near[at + 2] = Math.max(near[at + 2], Math.min(lx + 1 - ox, CHUNK - 1));
                near[at + 3] = Math.max(near[at + 3], Math.min(ly + 1 - oy, CHUNK - 1));
            }
        }
    }

    private int stamped(int c) {
        return c & ~Cell.STAMP_MASK | stamp;
    }

    /** Writes a changed cell. It rests for the remainder of this tick. */
    private void write(int i, int x, int y, int c) {
        cells[i] = c == 0 ? 0 : stamped(c);
        mark(x, y);
    }

    private static int fresh(int mat, int old) {
        return CellWorld.fresh(mat, Cell.shade(old));
    }

    /** What a reaction leaves. Freshly quenched ember has cold to pass on. */
    private static int product(int mat, int old) {
        int c = fresh(mat, old);
        return mat == Mat.EMBER_QUENCHED ? Cell.withTimer(c, Cell.QUENCH_FULL) : c;
    }

    private void event(int type, int x, int y, int mat) {
        if (type == CellEvents.Type.SIZZLE.ordinal()) {
            if (sizzled) {
                return;
            }
            sizzled = true;
        } else if (type == CellEvents.Type.GAS_IGNITED.ordinal() && ++gasEvents > MAX_GAS_EVENTS) {
            return;
        }
        events.add(CellEvents.TYPES[type], x, y, mat);
    }

    // Reactions, burning and timers

    /** Everything but movement for a mobile cell. Returns the cell as it is now, or 0 if it is gone or already written. */
    private int act(int i, int x, int y, int c, int m) {
        if (Reactions.ACTS[m]) {
            c = react(i, x, y, c, m);
        }
        if (c != 0 && (c & Cell.BURNING) != 0) {
            c = burn(i, x, y, c, m);
        }
        if (c != 0 && Materials.LASTS[m] > 0) {
            c = expire(i, x, y, c, m);
        }
        return c;
    }

    private int react(int i, int x, int y, int c, int m) {
        int row = m << 7;
        int up = RULES[row | cells[i - stride] & 0x7F];
        int down = RULES[row | cells[i + stride] & 0x7F];
        int west = RULES[row | cells[i - 1] & 0x7F];
        int east = RULES[row | cells[i + 1] & 0x7F];
        if ((up | down | west | east) == 0) {
            return c;
        }
        int first = roll() >>> 30;
        for (int k = 0; k < 4; k++) {
            int side = first + k & 3;
            int rule = side == 0 ? up : side == 1 ? down : side == 2 ? west : east;
            if (rule == 0 || !change(rule, i, x, y, side, 0)) {
                continue;
            }
            int self = rule & 0xFF;
            if (self == Reactions.KEEP || self == Reactions.HALF && roll() < 0) {
                return c;
            }
            if (self == Reactions.IGNITE) {
                return c | Cell.BURNING;
            }
            write(i, x, y, self >= Reactions.KEEP ? 0 : product(self, c));
            return 0;
        }
        return c;
    }

    /**
     * Tries a rule on the neighbour at one side: 0 up, 1 down, 2 left, 3 right. As long as the rule could still fire,
     * the acting cell stays awake.
     *
     * @param more doubles the chance this many times
     */
    private boolean change(int rule, int i, int x, int y, int side, int more) {
        int dx = side < 2 ? 0 : side * 2 - 5;
        int dy = side < 2 ? side * 2 - 1 : 0;
        int j = i + dx + dy * stride;
        int other = cells[j];
        int becomes = rule >>> 8 & 0xFF;
        if (becomes == Reactions.IGNITE && (other & Cell.BURNING) != 0
                || becomes == Reactions.IGNITE && PHASE[other & 0x7F] == PHASE_SOLID && touches(j, Mat.WATER)
                || (becomes == Reactions.WET || becomes == Reactions.FUSE) && other >>> Cell.TIMER_SHIFT != 0) {
            return false;
        }
        mark(x, y);
        if (!luck(Math.min(255, (rule >>> 16 & 0xFF) << more))) {
            return false;
        }
        int type = (rule >>> 24) - 1;
        if (type >= 0) {
            // The event is about the ore or gas, which is this cell only if this is the one that changes into something.
            switch (rule & 0xFF) {
                case Mat.GOLD -> event(type, x, y, Mat.GOLD);
                case Mat.FIRE, Mat.BASALT -> event(type, x, y, cells[i] & 0x7F);
                default -> event(type, x + dx, y + dy, other & 0x7F);
            }
        }
        if (becomes != Reactions.KEEP) {
            write(j, x + dx, y + dy, switch (becomes) {
                case Reactions.IGNITE -> other | Cell.BURNING;
                case Reactions.WET -> Cell.withTimer(other, Cell.WET_FULL);
                case Reactions.FUSE -> Cell.withTimer(other, Cell.FUSE_FULL);
                case Mat.AIR -> 0;
                default -> product(becomes, other);
            });
        }
        return true;
    }

    /** One tick of a burning solid or oil cell: heat one neighbour, throw flames, run out of fuel. */
    private int burn(int i, int x, int y, int c, int m) {
        boolean floating = PHASE[m] == PHASE_LIQUID;
        int r = roll();
        int side = r >>> 30;
        int n = cells[side == 0 ? i - stride : side == 1 ? i + stride : side == 2 ? i - 1 : i + 1] & 0x7F;
        // Oil keeps burning on top of water; anything goes out with water on it.
        if ((n == Mat.WATER || n == Mat.CRYO) && (side == 0 || !floating)) {
            c &= ~Cell.BURNING;
            write(i, x, y, c);
            return floating ? c : 0;
        }
        int rule = RULES[Mat.FIRE << 7 | n];
        if (rule != 0 && n != Mat.WATER && n != Mat.SAND) {
            change(rule, i, x, y, side, 1);
        }
        mark(x, y);
        // Lasts longer while there is more to light, so that a thin fuse does not die halfway.
        if ((r & 1023) < Materials.BURNOUT[m] && ((r & 0x7C00) == 0 || !touches(i, m))) {
            if (Materials.is(m, Materials.ORE)) {
                event(CellEvents.Type.ORE_BURNT.ordinal(), x, y, m);
            }
            int remains = floating || (r & 0x1000000) != 0 ? Mat.SMOKE : m == Mat.MOSS ? Mat.AIR : Mat.ASH;
            write(i, x, y, fresh(remains, c));
            return 0;
        }
        if ((r & 0xF0000) < 0x30000) {
            flame(i, x, y, r >>> 20 & 15);
        } else if ((r & 0x3F0000) == 0x3F0000 && smothered(i)) {
            c &= ~Cell.BURNING;
        }
        cells[i] = c;
        return c;
    }

    /** Is a cell of this material that does not burn next to it? */
    private boolean touches(int i, int mat) {
        int mask = 0x7F | Cell.BURNING;
        return (cells[i - stride] & mask) == mat || (cells[i + stride] & mask) == mat
                || (cells[i - 1] & mask) == mat || (cells[i + 1] & mask) == mat;
    }

    /** Fire needs something open, ash or another burning cell on one side. */
    private boolean smothered(int i) {
        return !feeds(cells[i - stride]) && !feeds(cells[i + stride]) && !feeds(cells[i - 1]) && !feeds(cells[i + 1]);
    }

    private static boolean feeds(int c) {
        int n = c & 0x7F;
        return PHASE[n] != PHASE_SOLID && PHASE[n] != PHASE_POWDER || n == Mat.ASH || (c & Cell.BURNING) != 0;
    }

    /** Puts fire, or now and then smoke, into an open neighbour. Upwards more often than not. */
    private void flame(int i, int x, int y, int pick) {
        int dx = pick < 10 ? 0 : pick < 13 ? -1 : 1;
        int dy = pick < 8 ? -1 : pick < 10 ? 1 : 0;
        int j = i + dx + dy * stride;
        if (cells[j] == 0) {
            write(j, x + dx, y + dy, fresh(luck(24) ? Mat.SMOKE : Mat.FIRE, roll() >>> 12));
        }
    }

    /** Counts down liquids that do not last. Molten gold starts over while something hot is next to it. */
    private int expire(int i, int x, int y, int c, int m) {
        mark(x, y);
        int t = c >>> Cell.TIMER_SHIFT;
        if (t == 0) {
            return Cell.withTimer(c, Materials.LASTS[m]);
        }
        if ((roll() >>> 8 & Materials.LASTS_EVERY[m] - 1) != 0) {
            return c;
        }
        if (m == Mat.MOLTEN_GOLD) {
            if (heats(cells[i - stride]) || heats(cells[i + stride]) || heats(cells[i - 1]) || heats(cells[i + 1])) {
                return Cell.withTimer(c, Materials.LASTS[m]);
            }
            if (t == 1) {
                if (cells[i + stride] == 0) {
                    return c; // Still falling: gold sets where it lies, not in mid-air.
                }
                event(CellEvents.Type.ORE_SET.ordinal(), x, y, Mat.GOLD);
                write(i, x, y, fresh(Mat.GOLD, c));
                return 0;
            }
        } else if (t == 1) {
            write(i, x, y, 0);
            return 0;
        }
        return Cell.withTimer(c, t - 1);
    }

    private static boolean heats(int c) {
        int m = c & 0x7F;
        return (c & Cell.BURNING) != 0 || m != Mat.MOLTEN_GOLD && Materials.is(m, Materials.HOT);
    }

    private void solid(int i, int x, int y, int c, int m) {
        if ((c & Cell.BURNING) != 0) {
            if (Materials.BURNOUT[m] == 0) {
                cells[i] = c & ~Cell.BURNING; // Something else took the place of what was burning.
            } else {
                burn(i, x, y, c, m);
            }
        } else if (m == Mat.BLASTSPAR) {
            blastspar(i, x, y, c);
        } else if (m == Mat.EMBER_QUENCHED) {
            quenched(i, x, y, c);
        } else {
            cells[i] = c & ~Cell.TIMER_MASK;
        }
    }

    private void blastspar(int i, int x, int y, int c) {
        int t = c >>> Cell.TIMER_SHIFT;
        mark(x, y);
        int side = roll() >>> 30;
        int dx = side < 2 ? 0 : side * 2 - 5;
        int dy = side < 2 ? side * 2 - 1 : 0;
        int j = i + dx + dy * stride;
        int other = cells[j];
        int theirs = (other & 0x7F) == Mat.BLASTSPAR ? other >>> Cell.TIMER_SHIFT : -1;
        if (t > Cell.WET_FULL) {
            t -= 3 + (tick & 1);
            if (t <= Cell.WET_FULL) {
                event(CellEvents.Type.FUSE_BLOWN.ordinal(), x, y, Mat.BLASTSPAR);
                write(i, x, y, fresh(Mat.FIRE, c));
                return;
            }
            // The fizz creeps along the vein, always later than here, so that the first cell to blow finds the rest.
            if (theirs == 0) {
                write(j, x + dx, y + dy, Cell.withTimer(other, Math.min(Cell.FUSE_FULL, t + 24)));
            }
        } else {
            if (luck(54)) {
                t--;
            }
            if ((other & 0x7F) == Mat.WATER) {
                t = Cell.WET_FULL;
            } else if (theirs >= 0 && theirs < t - 5 && luck(64)) {
                write(j, x + dx, y + dy, Cell.withTimer(other, t - 5));
            }
        }
        cells[i] = Cell.withTimer(c, t);
    }

    /** The cold of a splash creeps on into the vein for a while, about 8 cells deep. */
    private void quenched(int i, int x, int y, int c) {
        int t = c >>> Cell.TIMER_SHIFT;
        int r = roll();
        int side = r >>> 30;
        int dx = side < 2 ? 0 : side * 2 - 5;
        int dy = side < 2 ? side * 2 - 1 : 0;
        int j = i + dx + dy * stride;
        int other = cells[j];
        if (t > 5 && (r & 0x100) != 0) {
            if ((other & 0x7F) == Mat.EMBER) {
                event(CellEvents.Type.QUENCHED.ordinal(), x + dx, y + dy, Mat.EMBER);
                write(j, x + dx, y + dy, Cell.withTimer(fresh(Mat.EMBER_QUENCHED, other), t - 5));
            } else if ((other & 0x7F) == Mat.EMBER_QUENCHED && other >>> Cell.TIMER_SHIFT < t - 5) {
                write(j, x + dx, y + dy, Cell.withTimer(other, t - 5));
            }
        }
        mark(x, y);
        cells[i] = Cell.withTimer(c, (r & 0xFF) < 54 ? t - 1 : t);
    }

    // Movement

    private void swap(int i, int j, int x, int y, int x2, int y2, int c) {
        int other = cells[j];
        cells[j] = stamped(c);
        cells[i] = other == 0 ? 0 : stamped(other);
        mark(x, y);
        mark(x2, y2);
    }

    /** Falling cells pick up speed at slightly different rates, so that a mass frays into a stream instead of dropping as a block. */
    private int gather(int speed, int top) {
        return Math.min(speed + (roll() >>> 30 == 0 ? 0 : 1), top);
    }

    private boolean yields(int cell, int density) {
        return WEIGHT[cell & 0x7F] < density;
    }

    private void powder(int i, int x, int y, int c, int m) {
        int density = Materials.DENSITY[m];
        int below = cells[i + stride];
        int speed = Cell.aux(c);
        if (yields(below, density)) {
            int j = i + stride;
            int y2 = y + 1;
            if (below == 0) {
                int reach = 1 + (speed >> 2);
                while (y2 - y < reach && cells[j + stride] == 0) {
                    j += stride;
                    y2++;
                }
                speed = gather(speed, 28);
            } else {
                speed = 0;
                if (PHASE[below & 0x7F] == PHASE_LIQUID && (roll() & 0x300) == 0) {
                    cells[i] = stamped(c);
                    mark(x, y);
                    return;
                }
            }
            swap(i, j, x, y, x, y2, Cell.withAux(c, speed));
            return;
        }
        int d = roll() < 0 ? 1 : -1;
        for (int side = 0; side < 2; side++, d = -d) {
            if (yields(cells[i + d], density) && yields(cells[i + stride + d], density)) {
                if (roll() >>> 24 <= Materials.SLIDE[m]) {
                    // Runs down an open slope several cells at a time, or a steep pile would take ages to collapse.
                    int n = 1;
                    while (n < SLOPE_RUN && cells[i + n * (stride + d) + d] == 0 && cells[i + (n + 1) * (stride + d)] == 0
                            && cells[i + (n + 1) * stride + n * d] != 0) {
                        n++;
                    }
                    swap(i, i + n * (stride + d), x, y, x + n * d, y + n, Cell.withAux(c, Math.max(1, speed >> 1)));
                } else {
                    cells[i] = stamped(c);
                    mark(x, y);
                }
                return;
            }
        }
        // The foot of a high wall gives way under the load.
        if (PHASE[cells[i - LOAD * stride] & 0x7F] == PHASE_POWDER && PHASE[cells[i - stride] & 0x7F] == PHASE_POWDER
                && (cells[i + d] == 0 || cells[i + (d = -d)] == 0)) {
            if (luck(Materials.SLIDE[m] >> 1)) {
                swap(i, i + d, x, y, x + d, y, Cell.withAux(c, 0));
            } else {
                cells[i] = stamped(c);
                mark(x, y);
            }
            return;
        }
        cells[i] = stamped(Cell.withAux(c, 0));
    }

    /** @param dir 1 for liquids; -1 for methane, which pools under ceilings the way water does on floors */
    private void liquid(int i, int x, int y, int c, int m, int density, int dir) {
        int down = dir * stride;
        int below = cells[i + down];
        int aux = Cell.aux(c);
        if (yields(below, density)) {
            int speed = aux & 15;
            int j = i + down;
            int fall = 1;
            if (below == 0 && dir > 0) {
                int reach = 1 + (speed >> 1);
                while (fall < reach && cells[j + down] == 0) {
                    j += down;
                    fall++;
                }
                speed = gather(speed, 15);
            } else {
                speed = 0;
            }
            swap(i, j, x, y, x, y + fall * dir, Cell.withAux(c, speed));
            return;
        }
        int d = (c & Cell.DIR) != 0 ? 1 : -1;
        boolean open = yields(cells[i + d], density);
        boolean openBack = yields(cells[i - d], density);
        if (open || openBack) {
            // A step down on either side is better than a level run ahead.
            boolean back = !open || openBack && !yields(cells[i + d + down], density) && yields(cells[i - d + down], density);
            if (run(i, x, y, c, m, density, dir, back ? -d : d)) {
                return;
            }
        }
        cells[i] = stamped(Cell.withAux(c, aux & 0xF0));
    }

    /**
     * Runs sideways, one side known to be open, and down every step on the way. That way a slope of liquid moves as fast
     * as a level one; stopping at the first step, a broken lake would creep out one cell at a time.
     */
    private boolean run(int i, int x, int y, int c, int m, int density, int dir, int d) {
        int down = dir * stride;
        // Under pressure it always gives way, and shoots out past an edge instead of dropping right behind it.
        boolean pressed = PHASE[cells[i - down] & 0x7F] == PHASE_LIQUID;
        int j = i;
        int across = 0;
        int drops = 0;
        for (int left = Materials.SPREAD[m]; left > 0 && yields(cells[j + d], density); left--) {
            j += d;
            across++;
            if (yields(cells[j + down], density)) {
                j += down;
                drops++;
                if (!pressed && yields(cells[j + down], density)) {
                    break; // From here it falls by itself.
                }
            }
            if (cells[j] != 0) {
                break;
            }
        }
        int rest = Cell.aux(c) >> 4;
        if (drops == 0 && !pressed && rest == 15) {
            return false;
        }
        // What shoots out starts falling at speed, or it would hang in front of the opening like a curtain.
        int speed = pressed && dir > 0 && yields(cells[j + down], density) ? SPURT : 0;
        int next = Cell.withAux(c, drops > 0 || pressed ? speed : rest + 1 << 4);
        swap(i, j, x, y, x + d * across, y + dir * drops, facing(next, d));
        return true;
    }

    private static int facing(int c, int d) {
        return d > 0 ? c | Cell.DIR : c & ~Cell.DIR;
    }

    /** Steam, smoke and fire: they rise, drift and run out. */
    private void gas(int i, int x, int y, int c, int m, boolean fire) {
        int q = roll();
        int life = Cell.aux(c) - (fire ? 1 : q & 1);
        if (life <= 0) {
            write(i, x, y, fire && (q & 0x700) == 0 ? fresh(Mat.SMOKE, c) : 0);
            return;
        }
        if (m == Mat.STEAM && (q & 0x3F00000) == 0 && WEIGHT[cells[i - stride] & 0x7F] == Integer.MAX_VALUE) {
            // Against a ceiling it turns back into drops, but most of it is lost.
            write(i, x, y, q < 0 ? fresh(Mat.WATER, c) : 0);
            return;
        }
        c = Cell.withAux(c, life);
        int dx = (q >>> 10 & 3) - 1;
        if (dx == 2) {
            dx = 0;
        }
        int dy = (q >>> 13 & 3) != 0 ? -1 : 0;
        int j = i + dy * stride + dx;
        if (j != i && cells[j] == 0) {
            swap(i, j, x, y, x + dx, y + dy, c);
            return;
        }
        dx = q < 0 ? 1 : -1;
        if (dy != 0 && cells[i + dx] == 0) {
            swap(i, i + dx, x, y, x + dx, y, c); // Spreads out below whatever stopped it.
            return;
        }
        cells[i] = stamped(c);
        mark(x, y);
    }
}
