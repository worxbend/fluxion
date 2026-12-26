package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.cell.CellWorld;

/** What the player has seen, in squares of 4 x 4 px. Fades in, so that the edge of the known does not pop. */
final class Explored {
    private static final int STEP = 10;

    private final int w;
    private final int h;
    private final byte[] level;

    Explored(CellWorld world) {
        w = world.w >> 2;
        h = world.h >> 2;
        level = new byte[w * h];
    }

    /** Marks a square as lit in this frame. */
    void lit(int squareX, int squareY) {
        if (squareX >= 0 && squareY >= 0 && squareX < w && squareY < h) {
            int i = squareY * w + squareX;
            level[i] = (byte) Math.min(255, (level[i] & 255) + STEP);
        }
    }

    /** Nothing more to learn about this square. */
    boolean settled(int squareX, int squareY) {
        return level(squareX, squareY) == 255;
    }

    /** 0 to 255. Outside the world nothing is known. */
    int level(int squareX, int squareY) {
        return squareX >= 0 && squareY >= 0 && squareX < w && squareY < h ? level[squareY * w + squareX] & 255 : 0;
    }

    boolean seen(int worldX, int worldY) {
        return level(worldX >> 2, worldY >> 2) > 0;
    }
}
