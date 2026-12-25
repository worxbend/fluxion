package io.worxbend.lodeember.core.enemy;

import io.worxbend.lodeember.core.util.Registry;

/** The roster and spawn mix of game-design.md sections 8 and 10. */
public final class EnemyTypes {
    public static final Registry<EnemyDef> ALL = new Registry<>("enemy", EnemyDef::id);

    static {
        add("enm.skitterling", "Skitterling", 14, 80, 5, 1, 8, 6, 0, 70, 52, 54, 50);
        add("enm.borer", "Borer", 45, 55, 14, 3, 12, 10, 2, 12, 12, 14, 14);
        add("enm.cindertick", "Cindertick", 20, 95, 22, 2, 8, 7, 0, 12, 14, 0, 18);
        add("enm.gasbag", "Gasbag", 30, 28, 0, 2, 14, 14, 3, 6, 10, 0, 0);
        add("enm.spitter", "Sludge Spitter", 40, 45, 10, 4, 12, 12, 3, 0, 12, 14, 0);
        add("enm.rimeback", "Rimeback", 110, 40, 18, 6, 20, 14, 5, 0, 0, 18, 0);
        add("enm.magmaw", "Magmaw", 90, 70, 16, 6, 24, 10, 5, 0, 0, 0, 18);
        // Placed by rules, not bought by weight.
        add("enm.lodeback", "Lodeback", 260, 35, 24, 15, 28, 22, 4, 0, 0, 0, 0);
        add("boss.mother_furnace", "Mother Furnace", 6000, 30, 30, 100, 64, 48, 0, 0, 0, 0, 0);
    }

    private EnemyTypes() {}

    private static void add(String id, String name, int health, int speed, int damage, int cost, int w, int h,
            int firstMinute, int... weight) {
        ALL.add(new EnemyDef(id, name, health, speed, damage, cost, w, h, firstMinute, weight));
    }
}
