package io.worxbend.lodeember.core.meta;

import java.util.List;

/** What a cache offers: one of three things, game-design.md section 5. */
public final class Caches {
    /** The choices of {@code Command.OpenCache}. */
    public static final int ORE = 0;
    public static final int CARD = 1;
    public static final int REST = 2;
    public static final int CHOICES = 3;

    /** Glimmer that comes with the rest. */
    public static final int GLIMMER = 25;
    /** Points of noise. */
    public static final int NOISE = 8;

    /** The best ore of each layer. */
    private static final List<ContractTypes.Quota> ORES = List.of(new ContractTypes.Quota("res.iron", 45), new ContractTypes.Quota("res.gold", 30),
            new ContractTypes.Quota("res.rimeglass", 30), new ContractTypes.Quota("res.ember", 20));

    private Caches() {}

    /** The ore in a cache of this layer. */
    public static ContractTypes.Quota ore(int tier) {
        return ORES.get(Math.clamp(tier, 1, 4) - 1);
    }
}
