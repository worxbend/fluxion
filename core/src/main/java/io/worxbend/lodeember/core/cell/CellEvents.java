package io.worxbend.lodeember.core.cell;

/** What reactions did during one step, as arrays: no allocation per event. */
public final class CellEvents {
    public enum Type {
        /** Methane met a flame. */
        GAS_IGNITED,
        /** A blastspar fuse ran out. */
        FUSE_BLOWN,
        /** Ore lost: coal burnt up, rimeglass melted. */
        ORE_BURNT,
        ORE_MELTED,
        /** Molten gold became solid. */
        ORE_SET,
        /** Ember ore became safe to drill. */
        QUENCHED,
        /** Lava met water. At most one per chunk and tick, however much of it there is. */
        SIZZLE,
        /** Heat lit dry blastspar, which will blow in 0.6 s. */
        FUSE_LIT
    }

    static final Type[] TYPES = Type.values();

    private long[] data = new long[256];
    private int size;

    public int size() {
        return size;
    }

    public Type type(int i) {
        return TYPES[(int) (data[i] >>> 40) & 0xFF];
    }

    public int x(int i) {
        return (int) data[i] & 0xFFFF;
    }

    public int y(int i) {
        return (int) (data[i] >>> 16) & 0xFFFF;
    }

    /** Material involved. */
    public int mat(int i) {
        return (int) (data[i] >>> 32) & 0xFF;
    }

    public void add(Type type, int x, int y, int mat) {
        if (size == data.length) {
            data = java.util.Arrays.copyOf(data, size * 2);
        }
        data[size++] = (long) type.ordinal() << 40 | (long) mat << 32 | (long) y << 16 | x;
    }

    /** Appends another list, so workers can collect privately and merge in a fixed order. */
    public void addAll(CellEvents other) {
        addRange(other, 0, other.size);
    }

    void addRange(CellEvents other, int from, int to) {
        while (size + to - from > data.length) {
            data = java.util.Arrays.copyOf(data, data.length * 2);
        }
        System.arraycopy(other.data, from, data, size, to - from);
        size += to - from;
    }

    public void clear() {
        size = 0;
    }
}
