package io.worxbend.lodeember.core.api;

/** Loot lying in the world. */
public record Nugget(String resourceId, int units, float x, float y) {}
