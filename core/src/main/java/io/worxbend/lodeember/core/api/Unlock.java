package io.worxbend.lodeember.core.api;

/** How an item is obtained: a building at some level, then a price. Null in a definition means owned from the start. */
public record Unlock(String buildingId, int level, Cost cost) {}
