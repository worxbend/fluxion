package io.worxbend.lodeember.core.cell;

/**
 * The simulated area in chunk coordinates, max exclusive. Everything outside it is frozen.
 *
 * @param focusX chunk of the player; the chunks around it are never slowed down by the load cap
 */
public record SimWindow(int cx0, int cy0, int cx1, int cy1, int focusX, int focusY) {
    public static final int CHUNKS_X = 16;
    public static final int CHUNKS_Y = 12;
    /** Full-rate area, 640 x 512 px: more than the view of 480 x 270 on every side. */
    private static final int NEAR_X = 5;
    private static final int NEAR_Y = 4;

    /** Focused on its middle. */
    public SimWindow(int cx0, int cy0, int cx1, int cy1) {
        this(cx0, cy0, cx1, cy1, cx0 + cx1 >> 1, cy0 + cy1 >> 1);
    }

    /** Normal play: 16 x 12 chunks centred on the player's chunk, clamped to the world. */
    public static SimWindow around(CellWorld world, int px, int py) {
        int nx = Math.min(CHUNKS_X, world.chunksX);
        int ny = Math.min(CHUNKS_Y, world.chunksY);
        int focusX = Math.clamp(px >> CellWorld.CHUNK_SHIFT, 0, world.chunksX - 1);
        int focusY = Math.clamp(py >> CellWorld.CHUNK_SHIFT, 0, world.chunksY - 1);
        int x = Math.clamp(focusX - nx / 2, 0, world.chunksX - nx);
        int y = Math.clamp(focusY - ny / 2, 0, world.chunksY - ny);
        return new SimWindow(x, y, x + nx, y + ny, focusX, focusY);
    }

    public static SimWindow all(CellWorld world) {
        return new SimWindow(0, 0, world.chunksX, world.chunksY);
    }

    /** True if the cell is inside the window. */
    public boolean contains(int x, int y) {
        int cx = x >> CellWorld.CHUNK_SHIFT;
        int cy = y >> CellWorld.CHUNK_SHIFT;
        return cx >= cx0 && cx < cx1 && cy >= cy0 && cy < cy1;
    }

    /** True for the chunks on and around the screen. */
    boolean near(int cx, int cy) {
        return cx >= focusX - NEAR_X && cx < focusX + NEAR_X && cy >= focusY - NEAR_Y && cy < focusY + NEAR_Y;
    }
}
