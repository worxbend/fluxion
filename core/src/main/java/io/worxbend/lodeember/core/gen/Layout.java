package io.worxbend.lodeember.core.gen;

import java.util.List;

/** Where things are in a generated world. */
public interface Layout {
    /** Centre of the base. */
    int baseX();

    /** Ground level of the base: feet stand at this y. */
    int groundY();

    /** Centre of the shaft mouth, beside the base. */
    int shaftX();

    /** 0 on the surface, 1 to 4 going down. Also valid inside the mixed bands. */
    int tierAt(int x, int y);

    List<Place> places();

    default List<Place> places(Place.Type type) {
        return places().stream().filter(p -> p.type() == type).toList();
    }

    /** Inside the 420 px base zone where nothing spawns before the siege. */
    default boolean inBase(float x, float y) {
        return Math.abs(x - baseX()) <= 210 && y <= groundY() + 8;
    }

    /** What is different about a layer, by tier. */
    default Variants.Variant variant(int tier) {
        return Variants.Variant.PLAIN;
    }
}
