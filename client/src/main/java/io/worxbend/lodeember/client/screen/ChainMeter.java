package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.api.RunView;

/** Kills in a row and the time left for the next one, below the level. Gone without a word when the chain ends. */
final class ChainMeter {
    private static final int HEIGHT = 15;
    private static final int FROM = 5;

    private ChainMeter() {}

    /** Returns the height it took, 0 while there is nothing to show. */
    static int draw(Canvas c, RunView run, int x, int y) {
        int kills = run.chain();
        if (kills < FROM) {
            return 0;
        }
        c.label(c.w() < 400 ? "x" + kills : kills + " in a row", x, y, Palette.BRASS[kills < 20 ? 4 : 5]);
        c.fill(x - 1, y + 9, 42, 4, Palette.INK[0], 1);
        c.bar(x, y + 10, 40, 2, run.chainLeft01(), Palette.BRASS);
        return HEIGHT;
    }
}
