package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Status;
import io.worxbend.lodeember.core.api.TargetGroup;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

/**
 * Carries out explosions in order, a few per tick, so a chain reaction rolls instead of freezing the game. Besides what
 * others add, it turns blown fuses and lit gas from the cell simulation into explosions, as strong as the vein or the
 * pocket is big, and lets shattered rimeglass release its cold.
 */
public final class BlastQueue {
    public static final int PER_TICK = 6;
    /** Cells one explosion can take up. A bigger vein or cloud goes off in several. */
    static final int MAX_POCKET = 1200;
    /** Less gas than this just burns. */
    private static final int MIN_GAS = 16;
    /** Later fuses of a vein that is gone, and flames in a cloud that is gone, are not explosions of their own. */
    private static final int ECHO_TICKS = 45;
    private static final int COLD_TICKS = 40;

    /** An explosion to come: ready made, or a cell where blastspar or methane went off and whose size is not known yet. */
    private record Waiting(Blast blast, int x, int y, int mat) {}

    private record Echo(int x, int y, int radius, int mat, long until) {}

    private record Cold(int x, int y, int radius, long until) {}

    private final RunContext ctx;
    private final Rng rng;
    private final Queue<Waiting> waiting = new ArrayDeque<>();
    private final List<Echo> echoes = new ArrayList<>();
    private final List<Cold> colds = new ArrayList<>();
    private final Yield yield = new Yield();
    private final int[] pocket = new int[MAX_POCKET];
    private long now;

    public BlastQueue(RunContext ctx) {
        this.ctx = ctx;
        rng = ctx.rng("blasts");
        ctx.events().on(GameEvent.Reaction.class, this::reacted);
    }

    private void reacted(GameEvent.Reaction r) {
        switch (r.type()) {
            case FUSE_BLOWN, GAS_IGNITED -> waiting.add(new Waiting(null, r.x(), r.y(), r.mat()));
            case FUSE_LIT -> ctx.events().cue("sfx.blastspar_fizz", r.x(), r.y());
            default -> { }
        }
    }

    public void add(Blast blast) {
        waiting.add(new Waiting(blast, 0, 0, Mat.AIR));
    }

    public void tick() {
        now++;
        echoes.removeIf(e -> e.until < now);
        for (int left = PER_TICK; left > 0 && !waiting.isEmpty(); ) {
            Waiting w = waiting.remove();
            yield.clear();
            Blast b = w.blast != null ? w.blast : w.mat == Mat.BLASTSPAR ? vein(w.x, w.y) : gas(w.x, w.y);
            if (b != null) {
                carryOut(b);
                left--;
            }
        }
        keepCold();
    }

    private void carryOut(Blast b) {
        ctx.terrain().explode(b, yield);
        int rime = yield.cells[Mat.RIMEGLASS];
        ctx.loot().mined(yield, Loot.Method.BLASTED, b.x(), b.y());
        ctx.targets().blast(b);
        ctx.events().emit(new GameEvent.Exploded(b.x(), b.y(), b.radius()));
        if (rime > 0) {
            shatter(b, rime);
        }
    }

    /** The whole vein goes at once: {@code radius = min(40, 4 + 1.2 sqrt(cells))}, 90 damage, 30 E per cell. */
    private Blast vein(int x, int y) {
        yield.cells[Mat.BLASTSPAR]++; // The cell with the fuse, which has turned into fire already.
        int n = clear(x, y, Mat.BLASTSPAR);
        if (n == 0 && echoes(x, y, Mat.BLASTSPAR)) {
            ctx.loot().mined(yield, Loot.Method.BLASTED, x, y);
            return null;
        }
        yield.cells[Mat.BLASTSPAR] += n;
        int radius = (int) Math.min(40, 4 + 1.2f * (float) Math.sqrt(n + 1));
        return blast(x, y, n, radius, 30, 90, Mat.BLASTSPAR);
    }

    /** As strong as a gasbag, 35 damage at radius 24, for a cloud of 400 cells. Soft rock breaks, stone does not. */
    private Blast gas(int x, int y) {
        int n = clear(x, y, Mat.METHANE);
        if (n < MIN_GAS) {
            return null;
        }
        float size = (float) Math.sqrt(n);
        return blast(x, y, n, (int) Math.min(40, 6 + 0.9f * size), 4, Math.min(60, 15 + size), Mat.METHANE);
    }

    private boolean echoes(int x, int y, int mat) {
        for (Echo e : echoes) {
            int dx = x - e.x;
            int dy = y - e.y;
            if (e.mat == mat && dx * dx + dy * dy <= e.radius * e.radius) {
                return true;
            }
        }
        return false;
    }

    /** An explosion around the middle of the {@code n} cells that {@link #clear} found. */
    private Blast blast(int x, int y, int n, int radius, float power, float damage, int mat) {
        long sumX = x;
        long sumY = y;
        for (int i = 0; i < n; i++) {
            sumX += pocket[i] & 0xFFFF;
            sumY += pocket[i] >>> 16;
        }
        Blast b = new Blast((int) (sumX / (n + 1)), (int) (sumY / (n + 1)), radius, power, damage, TargetGroup.ofMaterial(mat), true);
        echoes.add(new Echo(b.x(), b.y(), radius + 40, mat, now + ECHO_TICKS));
        return b;
    }

    /**
     * Takes out the cells of a material that hang together around a point, which itself may be something else by now.
     * Blastspar leaves holes, gas leaves flames. Wet blastspar does not count.
     */
    private int clear(int x, int y, int mat) {
        CellWorld world = ctx.world();
        int n = take(world, x, y, mat, 0);
        for (int i = -1; i < n; i++) {
            int cx = i < 0 ? x : pocket[i] & 0xFFFF;
            int cy = i < 0 ? y : pocket[i] >>> 16;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    n = take(world, cx + dx, cy + dy, mat, n);
                }
            }
        }
        return n;
    }

    private int take(CellWorld world, int x, int y, int mat, int n) {
        int c = world.get(x, y);
        if (n == MAX_POCKET || Cell.mat(c) != mat || Cell.wet(c)) {
            return n;
        }
        if (mat == Mat.METHANE && rng.below(3) == 0) {
            world.put(x, y, Mat.FIRE);
        } else {
            world.set(x, y, 0);
        }
        pocket[n] = y << 16 | x;
        return n + 1;
    }

    /** Blasted rimeglass: all its cold at once. A vein of 400 cells freezes a circle of radius 104. */
    private void shatter(Blast b, int cells) {
        int radius = (int) Math.min(104, 12 + 4.6f * (float) Math.sqrt(cells));
        colds.add(new Cold(b.x(), b.y(), radius, now + COLD_TICKS));
        ctx.events().cue("sfx.shatter", b.x(), b.y());
        ctx.events().cue("sfx.freeze", b.x(), b.y());
        Damage chill = new Damage(0, Damage.Kind.COLD, b.source(), 0, 0, Status.CHILLED, 0);
        if (reaches(b, radius / 2, ctx.player().body())) {
            ctx.targets().damage(TargetGroup.PLAYER, chill);
        }
        for (EnemyView e : List.copyOf(ctx.swarm().living())) {
            if (reaches(b, radius / 2, e.body())) {
                ctx.targets().damage(e.id(), chill);
            }
        }
    }

    private static boolean reaches(Blast b, int radius, Body body) {
        float dx = body.centerX() - b.x();
        float dy = body.centerY() - b.y();
        return dx * dx + dy * dy <= radius * radius;
    }

    private void keepCold() {
        colds.removeIf(c -> c.until < now);
        for (Cold c : colds) {
            // Six looks at every cell in all, so that hardly any stays liquid.
            ctx.heat(new HeatZone(c.x, c.y, c.radius, 6 * 3 * c.radius * c.radius / COLD_TICKS, true));
        }
    }

    public int size() {
        return waiting.size();
    }
}
