package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.util.Registry;
import java.util.List;

/** The contracts of game-design.md section 7. */
public final class ContractTypes {
    public static final Registry<ContractDef> ALL = new Registry<>("contract", ContractDef::id);

    /** Paid on extraction, by tier 1 to 4, before the Hazard factor. */
    public static final List<Cost> REWARD = List.of(Cost.of("40 Fe 20 Co"), Cost.of("40 Fe 25 Au 15 Bs"),
            Cost.of("50 Fe 30 Au 25 Rg"), Cost.of("60 Fe 30 Au 25 Em"));

    static {
        ALL.add(new ContractDef("msn.haul", "Ore Quota", "Bring together a quota of one ore", 1, 4));
        ALL.add(new ContractDef("msn.crucible", "The Pour", "Fill the old crucible with molten gold", 2, 4));
        ALL.add(new ContractDef("msn.boilers", "Cold Boilers", "Restart three boilers and hold them", 1, 4));
        ALL.add(new ContractDef("msn.queen", "Quench the Mother", "Kill the Mother Furnace", 4, 4));
    }

    /** An ore a haul may ask for, and how many units. */
    public record Quota(String resourceId, int units) {}

    /** What restarting one boiler takes. */
    public record BoilerNeeds(int coal, int waterCells, int holdSeconds) {}

    /** More than a bag holds, so that a haul takes a trip home or two. */
    private static final List<List<Quota>> HAUL = List.of(
            List.of(new Quota("res.iron", 300), new Quota("res.coal", 220)),
            List.of(new Quota("res.blastspar", 190), new Quota("res.gold", 180)),
            List.of(new Quota("res.rimeglass", 220), new Quota("res.gold", 190)),
            List.of(new Quota("res.ember", 120)));

    /** Molten gold cells the crucible needs, by tier; none at tier 1. */
    private static final int[] CRUCIBLE_CELLS = {0, 900, 1200, 1400};

    private static final List<BoilerNeeds> BOILERS = List.of(new BoilerNeeds(8, 200, 20), new BoilerNeeds(12, 300, 24),
            new BoilerNeeds(12, 300, 26), new BoilerNeeds(14, 350, 30));

    /** Factor on resource rewards, by Hazard level 1 to 3. */
    private static final float[] HAZARD_REWARD = {1, 1.4f, 1.8f};

    /** What a shift pays is a share of the table times this: the first, the second, and every later one. */
    private static final float SHIFT_BASE = 2.5f;
    private static final float[] SHIFT_SHARE = {0.15f, 0.20f, 0.25f};
    /** The guild pays for so many shifts. A good base can hold for ever, and must not be a mint. */
    public static final int PAID_SHIFTS = 10;

    private ContractTypes() {}

    /** The quotas a haul of this tier may ask for, tier 1 to 4. */
    public static List<Quota> quotas(int tier) {
        return HAUL.get(tier - 1);
    }

    public static int crucibleCells(int tier) {
        return CRUCIBLE_CELLS[tier - 1];
    }

    public static BoilerNeeds boilers(int tier) {
        return BOILERS.get(tier - 1);
    }

    /**
     * What this contract pays on extraction. A haul leaves the player its ore as well, so the contracts that take something
     * instead pay more; measured, they are also the longer and the more dangerous ones.
     */
    public static Cost reward(RunSpec spec) {
        float work = switch (spec.contractId()) {
            case "msn.boilers" -> 2.5f;
            case "msn.crucible" -> 2;
            case "msn.queen" -> 3.5f;
            default -> 1;
        };
        return table(spec, work * Conditions.pay(spec));
    }

    /**
     * What so many shifts after the siege add to it, rounded once. A share of the table and not of the contract's own pay,
     * so that a haul is worth a shift too.
     */
    public static Cost shiftPay(RunSpec spec, int shifts) {
        if (shifts <= 0) {
            return Cost.FREE;
        }
        float share = 0;
        for (int i = 0; i < Math.min(shifts, PAID_SHIFTS); i++) {
            share += SHIFT_SHARE[Math.min(i, SHIFT_SHARE.length - 1)];
        }
        return table(spec, share * SHIFT_BASE * Conditions.pay(spec));
    }

    /** The table alone, for whatever is a share of it. */
    static Cost table(RunSpec spec, float factor) {
        return REWARD.get(spec.tier() - 1).times(factor * HAZARD_REWARD[spec.hazard() - 1]);
    }

    /** Guild Seals it earns: 1, 1, 2, 2 by tier, 3 for the boss, and 1 more per Hazard level above 1. */
    public static int seals(RunSpec spec) {
        int base = spec.contractId().equals("msn.queen") ? 3 : spec.tier() >= 3 ? 2 : 1;
        return base + spec.hazard() - 1;
    }
}
