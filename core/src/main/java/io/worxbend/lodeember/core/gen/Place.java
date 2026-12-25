package io.worxbend.lodeember.core.gen;

/**
 * A spot world generation set aside.
 *
 * <ul>
 * <li>{@code GATE}: {@code ref} is the gate id. A bedrock plinth 64 wide under a cleared room.
 * <li>{@code CACHE}, {@code SHRINE}, {@code GLOWCAP}: {@code ref} is the prop id.
 * <li>{@code CRUCIBLE}: a hall. The open vessel of built metal stands in its middle on the floor, see
 *     {@link #CRUCIBLE_W}.
 * <li>{@code BOILER}: a hall with a metal pad in the middle. The nth boiler belongs to the nth {@code WATER_POCKET} with
 *     the same {@code ref}. That pocket is closed; its floor is 24 px higher.
 * <li>{@code WATER_POCKET}: closed all round. {@code ref} is {@code mat.water} for the two above the ember of layer 4.
 * <li>{@code BOSS_ARENA}: a dome. Rows from {@code y - 60} up to {@code y} are lava-proof apart from the pillars.
 * <li>{@code ARENA_DOOR}: the only opening of the arena, {@code w} long and {@code h} high, on a sill above the lava.
 * <li>{@code VEIN}: {@code w} and {@code h} are the extent of the ore, {@code y} its lowest row + 1.
 * </ul>
 *
 * @param ref contract id for mission places, else a design id, or the material id of a vein ({@code mat.iron})
 * @param x centre @param y floor level @param w room width @param h room height
 */
public record Place(Type type, String ref, int tier, int x, int y, int w, int h) {
    /** Outer size of the crucible vessel; it stands on the floor, centred on {@link #x}, and has no lid. */
    public static final int CRUCIBLE_W = 48;
    public static final int CRUCIBLE_H = 36;
    /** Thickness of its sides and bottom: 44 x 34 = 1496 cells fit inside. */
    public static final int CRUCIBLE_WALL = 2;

    public enum Type { GATE, CACHE, SHRINE, CRUCIBLE, BOILER, BOSS_ARENA, WATER_POCKET, GLOWCAP, VEIN, ARENA_DOOR }
}
