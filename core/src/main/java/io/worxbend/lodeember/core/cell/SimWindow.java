package io.worxbend.lodeember.core.cell;

/** The simulated area in chunk coordinates, max exclusive. Everything outside it is frozen. */
public record SimWindow(int cx0, int cy0, int cx1, int cy1) {
    public static final int CHUNKS_X = 16;
    public static final int CHUNKS_Y = 12;

    /** Normal play: 16 x 12 chunks centred on the player's chunk, clamped to the world. */
    public static SimWindow around(CellWorld world, int px, int py) {
        int nx = Math.min(CHUNKS_X, world.chunksX);
        int ny = Math.min(CHUNKS_Y, world.chunksY);
        int x = Math.clamp((px >> CellWorld.CHUNK_SHIFT) - nx / 2, 0, world.chunksX - nx);
        int y = Math.clamp((py >> CellWorld.CHUNK_SHIFT) - ny / 2, 0, world.chunksY - ny);
        return new SimWindow(x, y, x + nx, y + ny);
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
}
