package io.worxbend.lodeember.core.api;

import java.util.List;

/** The living swarm, boss included. */
public interface Enemies extends TargetGroup {
    void tick();

    /**
     * Adds an enemy with its feet at a point. Health and damage are scaled by tier, time and hazard inside.
     *
     * @return its target id, or {@link #NONE} if there is no room for it
     */
    int spawn(String type, int x, int footY);

    List<? extends EnemyView> living();

    /** What kind of enemy an id belongs to or once did, long after its death; null if it never was one. */
    default String typeOf(int id) {
        return null;
    }

    /** Pushes walkers away, for gate arrivals. */
    void repel(int x, int y, int radius);
}
