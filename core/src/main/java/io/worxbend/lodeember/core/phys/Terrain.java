package io.worxbend.lodeember.core.phys;

/** All gameplay contact with the cell grid. Tick thread only, between cell steps. */
public interface Terrain {
    /** Moves the box by its speed, sliding along what blocks it, and fills in its result fields. */
    void move(Body body, float dt);

    /** True if no solid or settled powder is in the box. One-way floors do not count. */
    boolean isFree(int x, int y, int w, int h);

    /** The nearest free place for a box within {@code maxDist}, packed for {@link #unpackX}, or {@link #NOWHERE}. */
    long nearestFree(int x, int y, int w, int h, int maxDist);

    /** The first solid or settled powder cell on a segment. */
    boolean raycast(float x0, float y0, float x1, float y1, Hit out);

    /**
     * Spends E on the cells of a disc, nearest to its centre first. A cell that is not finished keeps the damage.
     *
     * @return E left once the disc is empty, 0 if all was spent
     */
    float dig(int x, int y, int radius, float energy, Yield out);

    /** Breaks cells only. Use {@code RunContext.blast} from gameplay, which also hurts and sorts the loot. */
    void explode(Blast blast, Yield out);

    /**
     * Removes up to {@code max} liquid cells near a point.
     *
     * @param mat the liquid wanted, or -1 for whichever is nearest
     * @param out {@code out.mat} is what was taken
     */
    int siphon(int x, int y, int radius, int mat, int max, Hit out);

    long NOWHERE = Long.MIN_VALUE;

    static long pack(int x, int y) {
        return (long) x << 32 | y & 0xFFFFFFFFL;
    }

    static int unpackX(long place) {
        return (int) (place >> 32);
    }

    static int unpackY(long place) {
        return (int) place;
    }

    /** Where a ray ended. {@code nx, ny} is the side it came in by. */
    final class Hit {
        public int x;
        public int y;
        public int nx;
        public int ny;
        public int mat;
        public float dist;
    }
}
