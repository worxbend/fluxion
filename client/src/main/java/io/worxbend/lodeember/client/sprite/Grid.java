package io.worxbend.lodeember.client.sprite;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;

/** Rows of letters and the ways to make another pose out of them. Every method returns a new grid. */
record Grid(String... rows) {
    static Grid of(String text) {
        return new Grid(text.strip().lines().map(String::strip).toArray(String[]::new));
    }

    String text() {
        return String.join("\n", rows);
    }

    int width() {
        return rows[0].length();
    }

    /** Replaces the last rows. */
    Grid legs(String... last) {
        String[] out = rows.clone();
        System.arraycopy(last, 0, out, out.length - last.length, last.length);
        return new Grid(out);
    }

    Grid without(int row) {
        String[] out = new String[rows.length - 1];
        System.arraycopy(rows, 0, out, 0, row);
        System.arraycopy(rows, row + 1, out, row, out.length - row);
        return new Grid(out);
    }

    Grid twice(int row) {
        String[] out = new String[rows.length + 1];
        System.arraycopy(rows, 0, out, 0, row + 1);
        System.arraycopy(rows, row, out, row + 1, rows.length - row);
        return new Grid(out);
    }

    /** Moves some rows sideways; what leaves the grid is lost. */
    Grid shift(int from, int to, int dx) {
        String[] out = rows.clone();
        for (int y = from; y < to; y++) {
            String empty = ".".repeat(Math.abs(dx));
            out[y] = dx > 0 ? empty + rows[y].substring(0, width() - dx) : rows[y].substring(-dx) + empty;
        }
        return new Grid(out);
    }

    /** Swaps letters: {@code swap("Eq", "Yq")} turns E and Y into q. */
    Grid swap(String... pairs) {
        String[] out = rows.clone();
        for (int y = 0; y < out.length; y++) {
            char[] row = out[y].toCharArray();
            for (int x = 0; x < row.length; x++) {
                for (String p : pairs) {
                    if (rows[y].charAt(x) == p.charAt(0)) {
                        row[x] = p.charAt(1);
                    }
                }
            }
            out[y] = new String(row);
        }
        return new Grid(out);
    }

    /** Tips the shape: its left end rises by some px, or sinks if negative. */
    Grid tilt(int rise) {
        return bend(x -> Math.round(-rise * (width() - 1f - x) / (width() - 1f)), Math.abs(rise));
    }

    /** Moves the first columns, a head, down by some px. */
    Grid nod(int columns, int down) {
        return bend(x -> x < columns ? down : 0, Math.abs(down));
    }

    /** Bends the whole shape in a wave, for crawling and swimming bodies. */
    Grid wave(double phase, double amplitude, double length) {
        return bend(x -> (int) Math.round(Math.sin(phase + x / length * 2 * Math.PI) * amplitude), (int) Math.ceil(amplitude));
    }

    private Grid bend(IntUnaryOperator down, int extra) {
        char[][] out = new char[rows.length + 2 * extra][width()];
        for (char[] row : out) {
            Arrays.fill(row, '.');
        }
        for (int x = 0; x < width(); x++) {
            for (int y = 0; y < rows.length; y++) {
                out[y + extra + down.applyAsInt(x)][x] = rows[y].charAt(x);
            }
        }
        return new Grid(Arrays.stream(out).map(String::new).toArray(String[]::new)).trimmed();
    }

    /** Without empty rows at the top and bottom, so that feet stay on the ground. */
    private Grid trimmed() {
        int from = 0;
        int to = rows.length;
        String empty = ".".repeat(width());
        while (from < to - 1 && rows[from].equals(empty)) {
            from++;
        }
        while (to > from + 1 && rows[to - 1].equals(empty)) {
            to--;
        }
        return new Grid(Arrays.copyOfRange(rows, from, to));
    }

    /**
     * One frame of a walk: legs swing and lift in turn.
     *
     * @param top first row of the legs @param legs pairs of first and last column
     */
    Grid stride(int top, int frame, int... legs) {
        char[][] out = new char[rows.length][];
        for (int y = 0; y < rows.length; y++) {
            out[y] = rows[y].toCharArray();
            if (y >= top) {
                Arrays.fill(out[y], '.');
            }
        }
        for (int leg = 0; leg < legs.length / 2; leg++) {
            int phase = Math.floorMod(frame + leg * 2 + leg / 2, 4);
            int dx = phase == 0 ? -1 : phase == 2 ? 1 : 0;
            int up = phase == 3 ? 1 : 0;
            for (int y = top; y < rows.length; y++) {
                for (int x = legs[leg * 2]; x <= legs[leg * 2 + 1]; x++) {
                    char c = rows[y].charAt(x);
                    // The upper row stays with the body, so hips do not tear off.
                    int at = y == top ? x : x + dx;
                    int row = y - (y > top ? up : 0);
                    if (c != '.' && at >= 0 && at < width()) {
                        out[row][at] = c;
                    }
                }
            }
        }
        return new Grid(Arrays.stream(out).map(String::new).toArray(String[]::new));
    }
}
