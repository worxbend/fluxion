package io.worxbend.lodeember.core.cell;

/**
 * A circle that melts, ignites or freezes cells for one tick: smelter, crucible, flamer cone, cryo source.
 *
 * @param intensity random cells sampled per tick
 * @param cold true freezes and quenches, false heats
 */
public record HeatZone(int x, int y, int radius, int intensity, boolean cold) {}
