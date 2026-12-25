package io.worxbend.lodeember.core.cell;

import java.util.List;

/** Moves and reacts cells. The result depends only on the seed, the grid and the call sequence, never on threads. */
public interface CellSim extends AutoCloseable {
    /** Advances one tick inside the window and returns when every worker is done. */
    void step(SimWindow window, List<HeatZone> zones);

    /** Events of the last step, in a fixed order. Valid until the next step. */
    CellEvents events();

    Stats stats();

    @Override
    void close();

    /** @param shed true if outer chunks were skipped this tick to cap the load */
    record Stats(int awakeChunks, int visitedCells, boolean shed, long nanos) {}
}
