package io.worxbend.lodeember.core.api;

/** Final numbers after base upgrades and level-ups. Read them each time; they change mid-run. */
public interface Stats {
    float get(Stat stat);

    /** Ranks taken of an in-run upgrade, 0 if none. For perks that are rules rather than numbers. */
    int rank(String upgradeId);
}
