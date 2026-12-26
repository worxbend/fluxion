package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.util.Registry;

/** The roster and spawn mix of game-design.md sections 8 and 10. */
public final class EnemyTypes {
    public static final Registry<EnemyDef> ALL = new Registry<>("enemy", EnemyDef::id);

    static {
        add("enm.skitterling", "Skitterling", 14, 80, 4, 1, 8, 6, 0, 70, 52, 54, 50);
        add("enm.borer", "Borer", 45, 55, 11, 3, 12, 10, 2, 12, 12, 14, 14);
        add("enm.cindertick", "Cindertick", 20, 95, 18, 2, 8, 7, 0, 12, 14, 0, 18);
        add("enm.gasbag", "Gasbag", 30, 28, 0, 2, 14, 14, 3, 6, 10, 0, 0);
        add("enm.spitter", "Sludge Spitter", 40, 45, 10, 4, 12, 12, 3, 0, 12, 14, 0);
        add("enm.rimeback", "Rimeback", 100, 40, 16, 6, 20, 14, 5, 0, 0, 18, 0);
        add("enm.magmaw", "Magmaw", 90, 70, 14, 6, 24, 10, 5, 0, 0, 0, 18);
        // Placed by rules, not bought by weight.
        add("enm.lodeback", "Lodeback", 240, 35, 18, 15, 28, 22, 4, 0, 0, 0, 0);
        add("boss.mother_furnace", "Mother Furnace", 6000, 30, 30, 100, 64, 48, 0, 0, 0, 0, 0);
    }

    private EnemyTypes() {}

    private static void add(String id, String name, int health, int speed, int damage, int cost, int w, int h,
            int firstMinute, int... weight) {
        ALL.add(new EnemyDef(id, name, health, speed, damage, cost, w, h, firstMinute, weight));
    }
}
