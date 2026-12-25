package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;

/** Hit maths shared by everything that has a {@link Body}. */
public final class Sweep {
    private Sweep() {}

    /** Segment against the body's box grown by a radius. Fills the entry point and distance on a hit. */
    public static boolean box(Body b, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float near = 0;
        float far = 1;
        float[] from = {x0, y0};
        float[] delta = {dx, dy};
        float[] lo = {b.x - radius, b.y - radius};
        float[] hi = {b.x + b.w + radius, b.y + b.h + radius};
        for (int axis = 0; axis < 2; axis++) {
            if (delta[axis] == 0) {
                if (from[axis] < lo[axis] || from[axis] > hi[axis]) {
                    return false;
                }
                continue;
            }
            float t0 = (lo[axis] - from[axis]) / delta[axis];
            float t1 = (hi[axis] - from[axis]) / delta[axis];
            near = Math.max(near, Math.min(t0, t1));
            far = Math.min(far, Math.max(t0, t1));
        }
        if (near > far) {
            return false;
        }
        out.x = (int) Math.floor(x0 + dx * near);
        out.y = (int) Math.floor(y0 + dy * near);
        out.dist = near * (float) Math.sqrt(dx * dx + dy * dy);
        return true;
    }

    /** Share of a blast's centre damage that reaches a body: 1 at the centre, 0.2 at the edge, 0 beyond. */
    public static float blastShare(Body b, Blast blast) {
        float dx = blast.x() - Math.clamp(blast.x(), b.x, b.x + b.w);
        float dy = blast.y() - Math.clamp(blast.y(), b.y, b.y + b.h);
        float d = (float) Math.sqrt(dx * dx + dy * dy);
        return d > blast.radius() ? 0 : 1 - 0.8f * d / blast.radius();
    }
}
