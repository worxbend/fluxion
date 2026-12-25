package io.worxbend.lodeember.core.combat;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Terrain;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Finds enemies by place, for attacks that are not shots. Every list is a copy, so its members may be hurt at once. */
public final class Foes {
    private Foes() {}

    /** Those whose box comes within {@code radius} of a point, nearest first. */
    public static List<EnemyView> near(RunContext ctx, float x, float y, float radius) {
        List<EnemyView> found = new ArrayList<>();
        for (EnemyView e : ctx.swarm().living()) {
            if (distance(e.body(), x, y) <= radius) {
                found.add(e);
            }
        }
        found.sort(Comparator.comparingDouble((EnemyView e) -> distance(e.body(), x, y)).thenComparingInt(EnemyView::id));
        return found;
    }

    /**
     * Those in a cone that rock does not hide, nearest first.
     *
     * @param dx unit direction
     * @param half half width of the cone at its tip, widening by {@code spread} per px
     */
    public static List<EnemyView> cone(RunContext ctx, float x, float y, float dx, float dy, float reach, float half,
            float spread) {
        List<EnemyView> found = near(ctx, x, y, reach);
        found.removeIf(e -> {
            Body b = e.body();
            float rx = b.centerX() - x;
            float ry = b.centerY() - y;
            float along = rx * dx + ry * dy;
            float size = (b.w + b.h) / 4f;
            return along < -size || Math.abs(rx * dy - ry * dx) > half + Math.max(0, along) * spread + size
                    || !sees(ctx, x, y, b);
        });
        return found;
    }

    /** No rock between a point and the middle of a body. */
    public static boolean sees(RunContext ctx, float x, float y, Body b) {
        return !ctx.terrain().raycast(x, y, b.centerX(), b.centerY(), new Terrain.Hit());
    }

    /**
     * How far from the middle of the shooter a shot starts: at the muzzle, unless a target stands so close that the
     * muzzle is already inside or behind it.
     */
    public static float muzzle(RunContext ctx, float x, float y, float dx, float dy, float length) {
        return ctx.targets().sweep(Team.FRIENDLY, x, y, x + dx * length, y + dy * length, 1, new Terrain.Hit()) > 0 ? 0 : length;
    }

    /** From a point to the nearest edge of a box, 0 inside. */
    public static float distance(Body b, float x, float y) {
        float dx = x - Math.clamp(x, b.x, b.x + b.w);
        float dy = y - Math.clamp(y, b.y, b.y + b.h);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
