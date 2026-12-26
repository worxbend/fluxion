package io.worxbend.lodeember.core.gen;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Conditions;

/**
 * Makes worlds with every condition in every tier it is offered in, checks them, and prints what became of them. For tuning,
 * not part of the checks. Arguments: first seed, count, and the conditions to try if not all of them.
 */
final class ConditionSweep {
    private static final String[] CONTRACTS = {"msn.haul", "msn.boilers", "msn.crucible"};

    private ConditionSweep() {}

    public static void main(String[] args) {
        int from = Integer.parseInt(args[0]);
        int count = Integer.parseInt(args[1]);
        for (String id : new String[] {null, Conditions.GASSY, Conditions.FLOODED, Conditions.RICH}) {
            for (int tier = 1; tier <= 4; tier++) {
                if (id == null || Conditions.ALL.get(id).fits(tier)) {
                    System.out.println((id == null ? "plain" : id) + " tier " + tier + ": " + sweep(id, tier, from, count));
                }
            }
        }
    }

    private static String sweep(String id, int tier, int from, int count) {
        int again = 0;
        int broken = 0;
        long[] cells = new long[4];
        for (int seed = from; seed < from + count; seed++) {
            String contract = CONTRACTS[seed % (tier == 1 ? 2 : 3)];
            RunSpec spec = WorldPicture.spec(seed, contract, tier).withCondition(id);
            try {
                WorldGen.Result made = new LayeredWorldGen().generate(spec, _ -> {});
                again += made.report().attempts() - 1;
                WorldChecks.all(spec, made.world(), made.layout().places());
                CellWorld w = made.world();
                cells[0] += Inspector.count(w, Mat.METHANE, tier);
                cells[1] += Inspector.count(w, Mat.WATER, tier);
                cells[2] += Inspector.count(w, Mat.IRON, tier) + Inspector.count(w, Mat.GOLD, tier) + Inspector.count(w, Mat.EMBER, tier);
            } catch (IllegalStateException | AssertionError e) {
                broken++;
                System.out.println("  seed " + seed + " " + contract + ": " + e.getMessage());
            }
        }
        return count + " worlds, " + again + " second attempts, " + broken + " broken; on average methane " + cells[0] / count + ", water "
                + cells[1] / count + ", ore " + cells[2] / count;
    }
}
