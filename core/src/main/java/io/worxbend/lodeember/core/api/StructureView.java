package io.worxbend.lodeember.core.api;

/**
 * @param id target id @param x left edge @param y top edge
 * @param state short word for drawing: build, idle, work, broken
 * @param aim angle of a turret's head in radians
 * @param value01 how full a bore rig is, or how much burning time a smelter has left; else 0
 */
public record StructureView(int id, String type, int x, int y, int rotation, float health01, String state, float aim,
        float value01) {}
