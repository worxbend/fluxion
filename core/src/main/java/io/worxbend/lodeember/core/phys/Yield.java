package io.worxbend.lodeember.core.phys;

import io.worxbend.lodeember.core.cell.Mat;
import java.util.Arrays;

/** Cells removed, counted by material id, before any yield rule. Reused: the caller clears it. */
public final class Yield {
    public final int[] cells = new int[Mat.MAX];

    public void clear() {
        Arrays.fill(cells, 0);
    }

    public int total() {
        int n = 0;
        for (int c : cells) {
            n += c;
        }
        return n;
    }
}
