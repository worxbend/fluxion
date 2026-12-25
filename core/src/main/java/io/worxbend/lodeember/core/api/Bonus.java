package io.worxbend.lodeember.core.api;

/** What a building level or upgrade rank does to a stat. */
public record Bonus(Stat stat, Op op, float amount) {
    public enum Op {
        /** Replaces the base value. */
        SET,
        ADD,
        /** 0.1 means +10%. Percentages add up before they multiply. */
        PERCENT
    }

    public static Bonus set(Stat stat, float amount) {
        return new Bonus(stat, Op.SET, amount);
    }

    public static Bonus add(Stat stat, float amount) {
        return new Bonus(stat, Op.ADD, amount);
    }

    public static Bonus percent(Stat stat, float amount) {
        return new Bonus(stat, Op.PERCENT, amount);
    }
}
