package io.worxbend.lodeember.core.api;

public interface DirectorView {
    enum Beat { CALM, LULL, BUILD, SURGE }

    Beat beat();

    /** Seconds until the next surge beat. */
    float untilSurge();

    /** Minutes on the threat clock. */
    float minute();
}
