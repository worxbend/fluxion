package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;

/**
 * Things that can be hit. Player, enemies and structures each implement it for their own ids; the run joins them, and
 * that joined group is what weapons use. Id ranges keep the three apart.
 */
public interface TargetGroup {
    int NONE = 0;
    int PLAYER = 1;
    /** Structure ids run from here up to {@link #FIRST_ENEMY}. */
    int FIRST_STRUCTURE = 1_000;
    int FIRST_ENEMY = 1_000_000;

    /** Source of damage nobody caused but a material that blew up. No target ever has this id. */
    static int ofMaterial(int mat) {
        return -mat;
    }

    /**
     * The first target a shot by {@code attacker} meets on a segment, or {@link #NONE}. Fills {@code out} with the entry
     * point and distance only when it returns a target.
     */
    int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out);

    /** Ignores ids that no longer exist. */
    void damage(int target, Damage damage);

    /** Hurts everything in reach, falling off with distance. Called by the blast queue, not by weapons. */
    void blast(Blast blast);
}
