package io.worxbend.lodeember.core.meta;

/** @param ore material id it is mined from, or 0 @param weight bag space per unit */
public record ResourceDef(String id, String name, int ore, int weight) {}
