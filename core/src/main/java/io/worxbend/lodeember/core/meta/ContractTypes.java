package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Cost;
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

    private ContractTypes() {}
}
