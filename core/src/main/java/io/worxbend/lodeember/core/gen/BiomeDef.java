package io.worxbend.lodeember.core.gen;

import java.util.List;

/**
 * One depth layer.
 *
 * @param tier 0 for the surface, else 1 to 4
 * @param y0 first row @param y1 row after the last
 * @param host rock material ids, most common first
 * @param openShare how much of it is cave
 * @param veins what ore it holds
 */
public record BiomeDef(String id, String name, int tier, int y0, int y1, int[] host, float openShare, List<Vein> veins) {
    /** @param mat ore material id @param count veins in the biome @param cells mean size */
    public record Vein(int mat, int count, int cells) {}
}
