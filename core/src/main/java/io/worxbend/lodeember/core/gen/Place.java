package io.worxbend.lodeember.core.gen;

/**
 * A spot world generation set aside.
 *
 * @param ref design id ({@code gate.t1_a}), or the material id string of a vein ({@code mat.iron})
 * @param x centre @param y floor level @param w room width @param h room height
 */
public record Place(Type type, String ref, int tier, int x, int y, int w, int h) {
    public enum Type { GATE, CACHE, SHRINE, CRUCIBLE, BOILER, BOSS_ARENA, WATER_POCKET, GLOWCAP, VEIN }
}
