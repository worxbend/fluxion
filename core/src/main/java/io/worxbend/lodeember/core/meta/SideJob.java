package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.util.Rng;
import java.util.List;

/**
 * Something extra the guild would like while the player is down there: a little of another ore. Nobody has to do it, and it
 * pays only with the contract, so it is a reason to stay a little longer than is wise.
 */
public record SideJob(String resourceId, int units, Cost pay) {
    private static final List<List<ContractTypes.Quota>> WANTED = List.of(
            List.of(q("res.iron", 90), q("res.coal", 60)),
            List.of(q("res.iron", 110), q("res.gold", 50), q("res.blastspar", 50)),
            List.of(q("res.gold", 60), q("res.rimeglass", 60), q("res.iron", 120)),
            List.of(q("res.gold", 60), q("res.ember", 35)));

    /** As much of the reward table of the tier, whatever the contract itself pays. */
    private static final float SHARE = 0.75f;

    private static ContractTypes.Quota q(String id, int units) {
        return new ContractTypes.Quota(id, units);
    }

    /** The side job of a contract, a pure function of it; null on the first expedition, which has enough to teach, and in a quiet mountain. */
    public static SideJob of(RunSpec spec) {
        if (spec.firstRun() || Conditions.is(spec, Conditions.QUIET)) {
            return null;
        }
        List<ContractTypes.Quota> others = WANTED.get(spec.tier() - 1).stream().filter(q -> !q.resourceId().equals(spec.resourceId())).toList();
        ContractTypes.Quota wanted = others.get(Rng.of(spec.seed(), "side").below(others.size()));
        return new SideJob(wanted.resourceId(), wanted.units(), ContractTypes.table(spec, SHARE));
    }
}
