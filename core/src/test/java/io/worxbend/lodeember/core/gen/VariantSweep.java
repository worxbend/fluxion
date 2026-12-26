package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Kind;
import io.worxbend.lodeember.core.cell.Mat;
import java.util.ArrayList;
import java.util.List;

/**
 * Makes worlds whose own layer is changed, and as many whose own layer is not, checks them, and prints both. For tuning,
 * not part of the checks. Arguments: first seed, worlds of each kind, and the tiers to try if not all of them.
 */
final class VariantSweep {
    private static final String[] CONTRACTS = {"msn.haul", "msn.boilers", "msn.crucible"};

    private VariantSweep() {}

    /** Contracts of a tier in turn whose own layer is changed, or is not. */
    static List<RunSpec> specs(int tier, boolean changed, long from, int count) {
        List<RunSpec> out = new ArrayList<>();
        for (long seed = from; out.size() < count; seed++) {
            RunSpec spec = WorldPicture.spec(seed, CONTRACTS[out.size() % (tier == 1 ? 2 : 3)], tier);
            if (Variants.of(spec, tier) != Variants.Variant.PLAIN == changed) {
                out.add(spec);
            }
        }
        return out;
    }

    public static void main(String[] args) {
        long from = Long.parseLong(args[0]);
        int count = Integer.parseInt(args[1]);
        for (int tier = 1; tier <= 4; tier++) {
            if (args.length == 2 || List.of(args).subList(2, args.length).contains("" + tier)) {
                System.out.println("tier " + tier + " plain:   " + sweep(tier, false, from, count));
                System.out.println("tier " + tier + " changed: " + sweep(tier, true, from, count));
            }
        }
    }

    private static String sweep(int tier, boolean changed, long from, int count) {
        int again = 0;
        int repairs = 0;
        int broken = 0;
        long nanos = 0;
        StringBuilder seeds = new StringBuilder();
        int[] mats = {Mat.SANDSTONE, Mat.STONE, Mat.SAND, Mat.GRAVEL, Mat.QUARTZ, Mat.ICE, Mat.OBSIDIAN, Mat.BASALT, Mat.WATER, Mat.OIL,
            Mat.METHANE, Mat.ACID, Mat.LAVA, Mat.COAL};
        long[] cells = new long[mats.length];
        float open = 0;
        for (RunSpec spec : specs(tier, changed, from, count)) {
            seeds.append(' ').append(spec.seed());
            try {
                WorldGen.Result made = new LayeredWorldGen().generate(spec, _ -> {});
                again += made.report().attempts() - 1;
                repairs += made.report().repairs().size();
                nanos += made.report().nanos();
                CellWorld w = made.world();
                for (int i = 0; i < mats.length; i++) {
                    cells[i] += Inspector.count(w, mats[i], tier);
                }
                open += 1 - WorldPicture.share(w, Biomes.BY_TIER.get(tier), Kind.SOLID, Kind.POWDER);
                WorldChecks.all(spec, w, made.layout().places());
            } catch (IllegalStateException | AssertionError e) {
                broken++;
                System.out.println("  seed " + spec.seed() + " " + spec.contractId() + ": " + e.getMessage());
            }
        }
        StringBuilder out = new StringBuilder(again + " second attempts, " + repairs + " repairs, " + broken + " broken, "
                + nanos / count / 1_000_000 + " ms, open " + open / count + ", thousands of cells:");
        for (int i = 0; i < mats.length; i++) {
            out.append(' ').append(io.worxbend.lodeember.core.cell.Materials.id(mats[i]).substring(4)).append(' ')
                    .append(cells[i] / count / 100 / 10f);
        }
        return out + "; seeds" + seeds;
    }
}
