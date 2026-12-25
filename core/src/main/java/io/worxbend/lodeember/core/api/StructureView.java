package io.worxbend.lodeember.core.api;

/** @param id target id @param x left edge @param y top edge @param state short word for drawing: build, idle, work, broken */
public record StructureView(int id, String type, int x, int y, int rotation, float health01, String state, float aim) {}
