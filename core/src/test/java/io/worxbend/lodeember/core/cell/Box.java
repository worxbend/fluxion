package io.worxbend.lodeember.core.cell;

import java.util.List;

/** A small world with its own simulation, for tests. */
final class Box implements AutoCloseable {
    final CellWorld w;
    final GridCellSim sim;
    /** Events of all steps so far. */
    final CellEvents events = new CellEvents();
    int ticks;

    Box(int width, int height, long seed) {
        w = new CellWorld(width, height);
        sim = new GridCellSim(w, seed, 1);
    }

    /** Fills a rectangle, upper bounds exclusive. */
    Box fill(int x0, int y0, int x1, int y1, int mat) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                w.put(x, y, mat);
            }
        }
        return this;
    }

    void step(HeatZone... zones) {
        sim.step(SimWindow.all(w), List.of(zones));
        events.addAll(sim.events());
        ticks++;
    }

    void run(int n) {
        for (int i = 0; i < n; i++) {
            step();
        }
    }

    /** Steps until nothing is awake and returns how long that took, at most {@code limit}. */
    int settle(int limit) {
        int start = ticks;
        while (w.awakeChunks() > 0 && ticks - start < limit) {
            step();
        }
        return ticks - start;
    }

    int count(int mat) {
        return count(w, mat);
    }

    static int count(CellWorld w, int mat) {
        int n = 0;
        for (int y = 0; y < w.h; y++) {
            for (int x = 0; x < w.w; x++) {
                n += w.mat(x, y) == mat ? 1 : 0;
            }
        }
        return n;
    }

    int count(CellEvents.Type type) {
        int n = 0;
        for (int i = 0; i < events.size(); i++) {
            n += events.type(i) == type ? 1 : 0;
        }
        return n;
    }

    @Override
    public void close() {
        sim.close();
    }
}
