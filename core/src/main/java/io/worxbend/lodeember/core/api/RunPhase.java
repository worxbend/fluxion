package io.worxbend.lodeember.core.api;

/** Where an expedition stands. Order of play: BRIEF, DEPLOY, OBJECTIVE, SURGE, SIEGE, then one of the ends. */
public enum RunPhase {
    BRIEF, DEPLOY, OBJECTIVE, SURGE, SIEGE, EXTRACTED, FAILED, ABANDONED;

    public boolean ended() {
        return this == EXTRACTED || this == FAILED || this == ABANDONED;
    }
}
