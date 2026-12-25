package io.worxbend.lodeember.core.api;

/**
 * Something the player has to hold or wait out, for the progress ring.
 *
 * @param id {@code recall}, {@code teleport}, {@code crank}, {@code repair}
 */
public record Channel(String id, float progress01) {}
