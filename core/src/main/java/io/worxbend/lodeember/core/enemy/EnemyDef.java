package io.worxbend.lodeember.core.enemy;

/**
 * @param damage of its main attack
 * @param cost director price and glimmer dropped
 * @param firstMinute earliest on the threat clock
 * @param weight spawn weight in T1, T2, T3, T4
 */
public record EnemyDef(String id, String name, int health, int speed, int damage, int cost, int w, int h, int firstMinute,
        int[] weight) {}
