package io.worxbend.lodeember.core.api;

/** Whose side an attack is on; decides whom it can hit. */
public enum Team {
    /** Hits enemies. */
    FRIENDLY,
    /** Hits the player and structures. */
    HOSTILE,
    /** Hits everyone: falling icicles, loose rock. */
    NEUTRAL
}
