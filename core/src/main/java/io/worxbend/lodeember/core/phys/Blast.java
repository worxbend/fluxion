package io.worxbend.lodeember.core.phys;

/**
 * An explosion.
 *
 * @param power E per cell at the centre, falling to 20% at the edge
 * @param damage at the centre, falling the same way
 * @param source target id of whoever caused it, or {@code TargetGroup.ofMaterial} of what blew up
 * @param ignites sets fire to the outer third
 */
public record Blast(int x, int y, int radius, float power, float damage, int source, boolean ignites) {}
