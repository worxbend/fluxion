package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.util.Rng;

/** Which layers are not their usual selves this time: other rock, other pools, other light, the same depths and rules. */
public final class Variants {
    /** The layer of the contract is where the player spends the time, so it changes more often. */
    static final float OWN_CHANCE = 0.7f;
    static final float OTHER_CHANCE = 0.5f;

    /** One for each layer, and the usual look. */
    public enum Variant {
        PLAIN(0, null, null, null),
        DUST(1, "Dust Galleries", "Sandstone with loose pockets. Dig below one and the roof comes down", "msg.joy.layer_dust"),
        BLACKDAMP(2, "Blackdamp Works", "More gas, oil and coal, and water where acid would be", "msg.joy.layer_blackdamp"),
        DROWNED(3, "Drowned Halls", "Stone instead of ice, and twice the water", "msg.joy.layer_drowned"),
        GLASS(4, "Glass Deep", "Much obsidian: slow to drill. Half the lava, and some water", "msg.joy.layer_glass");

        /** The only layer it is found in, 0 for the usual look. */
        public final int tier;
        /** Null for the usual look, as are the next two. */
        public final String title;
        public final String about;
        /** Told once, on the first step into such a layer. */
        public final String notice;

        Variant(int tier, String title, String about, String notice) {
            this.tier = tier;
            this.title = title;
            this.about = about;
            this.notice = notice;
        }
    }

    private Variants() {}

    /** By the seed of the contract alone, so that its card can tell beforehand, whichever attempt at a world succeeds. */
    public static Variant of(RunSpec spec, int tier) {
        if (spec.firstRun() || tier < 1 || tier > 4) {
            return Variant.PLAIN;
        }
        Rng rng = Rng.of(spec.seed(), "gen.variants");
        float roll = 1;
        for (int t = 1; t <= tier; t++) {
            roll = rng.unit();
        }
        return roll < (tier == spec.tier() ? OWN_CHANCE : OTHER_CHANCE) ? Variant.values()[tier] : Variant.PLAIN;
    }

    /** What a layer is called in this expedition. */
    public static String title(RunSpec spec, int tier) {
        return title(of(spec, tier), tier);
    }

    public static String title(Variant variant, int tier) {
        return variant == Variant.PLAIN ? Biomes.BY_TIER.get(tier).name() : variant.title;
    }

    /** The rock a layer is made of, most common first. */
    public static int[] host(Variant variant, int tier) {
        return switch (variant) {
            case DUST -> new int[] {Mat.SANDSTONE, Mat.STONE, Mat.SAND};
            case BLACKDAMP -> new int[] {Mat.STONE, Mat.SANDSTONE, Mat.SAND};
            case DROWNED -> new int[] {Mat.STONE, Mat.QUARTZ};
            case GLASS -> new int[] {Mat.OBSIDIAN, Mat.BASALT};
            case PLAIN -> Biomes.BY_TIER.get(tier).host();
        };
    }
}
