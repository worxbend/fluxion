package io.worxbend.lodeember.core.api;

/**
 * Where a structure would really go: the ghost of build mode, and what {@code build} then does.
 *
 * @param x left edge after snapping @param y top edge after snapping @param w width as rotated @param h height as rotated
 * @param cost price right now, discounts and the free platform included
 * @param refusal null if it can be built, else a reason id such as {@code msg.no_room}
 */
public record Placement(int x, int y, int w, int h, Cost cost, String refusal) {}
