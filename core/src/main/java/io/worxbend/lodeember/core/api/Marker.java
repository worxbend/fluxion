package io.worxbend.lodeember.core.api;

/**
 * A spot the map and the compass point out. Gates are not listed: they have {@link GateView}.
 *
 * @param type {@code objective}, {@code vein} (placed by the vein guard) or {@code home}
 * @param x centre @param y ground level
 */
public record Marker(String type, int x, int y) {}
