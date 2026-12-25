package io.worxbend.lodeember.core.api;

/** Loot lying in the world. Glimmer lies about too, as {@code res.glimmer}, which is not in {@code Resources}. */
public record Nugget(String resourceId, int units, float x, float y) {}
