package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.phys.Body;

public interface EnemyView {
    /** Target id. */
    int id();

    /** For example {@code enm.skitterling}. */
    String type();

    Body body();

    float health01();

    /** {@link Status} bits. */
    int status();

    /** Animation name of art-audio.md 5.2. */
    String anim();

    int animTick();

    boolean facingLeft();

    /** Surface normal it clings to; 0, -1 when on the floor. */
    int upX();

    int upY();
}
