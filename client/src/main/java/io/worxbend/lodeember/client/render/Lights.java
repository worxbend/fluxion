package io.worxbend.lodeember.client.render;

import java.util.ArrayList;
import java.util.List;

/** The point lights of one frame. */
final class Lights {
    /** @param glow strength of the soft halo @param reach strength in the light grid, where walls stop it */
    record Light(float x, float y, float radius, int rgb, float glow, float reach) {}

    private final List<Light> all = new ArrayList<>();

    void clear() {
        all.clear();
    }

    void add(float x, float y, float radius, int rgb, float glow, float reach) {
        all.add(new Light(x, y, radius, rgb, glow, reach));
    }

    List<Light> all() {
        return all;
    }
}
