package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Loot;
import io.worxbend.lodeember.core.api.RunContext;
import java.util.ArrayDeque;
import java.util.Queue;

/** Carries out explosions in order, a few per tick, so a chain reaction rolls instead of freezing the game. */
public final class BlastQueue {
    public static final int PER_TICK = 6;

    private final RunContext ctx;
    private final Queue<Blast> waiting = new ArrayDeque<>();
    private final Yield yield = new Yield();

    public BlastQueue(RunContext ctx) {
        this.ctx = ctx;
    }

    public void add(Blast blast) {
        waiting.add(blast);
    }

    public void tick() {
        for (int i = 0; i < PER_TICK && !waiting.isEmpty(); i++) {
            Blast b = waiting.remove();
            yield.clear();
            ctx.terrain().explode(b, yield);
            ctx.loot().mined(yield, Loot.Method.BLASTED, b.x(), b.y());
            ctx.targets().blast(b);
            ctx.events().emit(new GameEvent.Exploded(b.x(), b.y(), b.radius()));
        }
    }

    public int size() {
        return waiting.size();
    }
}
