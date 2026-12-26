package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.List;

/** Draws the contracts on offer, game-design.md section 7. */
public final class ContractBoard {
    private static final String HAUL = "msn.haul";
    private static final String CRUCIBLE = "msn.crucible";
    private static final String BOILERS = "msn.boilers";
    private static final String QUEEN = "msn.queen";

    private ContractBoard() {}

    /** The deepest contract tier open to this player. */
    public static int highestTier(Profile profile) {
        return Math.clamp(profile.level("bld.hearth"), 1, 4);
    }

    /**
     * The contracts on the board, a pure function of its arguments, at Hazard 1: the screen applies the player's choice
     * with {@code RunSpec.withHazard}. One on the very first run, else three: the first at the highest tier (the queen
     * once the Hearth is at 4), the second always a haul, the third at the tier the player asked for.
     *
     * @param wantedTier tier the player set for the last slot, 0 to leave it to the board
     */
    public static List<RunSpec> offers(Profile profile, int wantedTier) {
        long seed = profile.nextSeed();
        if (profile.firstRun()) {
            return List.of(RunSpec.first(seed));
        }
        int top = highestTier(profile);
        List<RunSpec> board = new ArrayList<>();
        // A stream per slot, so choosing a tier for the last one leaves the others as they are.
        Rng first = Rng.of(seed, "board.0");
        if (profile.novice()) {
            // Nobody has to learn on a contract meant for those who know: the first one waits until it is done.
            board.add(RunSpec.first(seed));
        } else {
            board.add(top == 4 ? spec(seed, 0, QUEEN, 4, first) : spec(seed, 0, special(top, first), top, first));
        }
        Rng second = Rng.of(seed, "board.1");
        board.add(spec(seed, 1, HAUL, second.between(1, top), second));
        Rng third = Rng.of(seed, "board.2");
        int tier = wantedTier == 0 ? third.between(Math.max(1, top - 1), top) : Math.clamp(wantedTier, 1, top);
        RunSpec last;
        int tries = 0;
        do {
            last = spec(seed, 2, third.chance(0.4f) ? HAUL : special(tier, third), tier, third);
        } while (repeats(board, last) && ++tries < 40);
        board.add(last);
        return List.copyOf(board);
    }

    private static String special(int tier, Rng rng) {
        return tier >= ContractTypes.ALL.get(CRUCIBLE).minTier() && rng.chance(0.5f) ? CRUCIBLE : BOILERS;
    }

    private static boolean repeats(List<RunSpec> board, RunSpec s) {
        return board.stream().anyMatch(b -> b.contractId().equals(s.contractId()) && b.tier() == s.tier()
                && b.resourceId().equals(s.resourceId()));
    }

    private static RunSpec spec(long boardSeed, int slot, String contract, int tier, Rng rng) {
        ContractTypes.Quota q = switch (contract) {
            case HAUL -> ContractTypes.quotas(tier).get(rng.below(ContractTypes.quotas(tier).size()));
            case CRUCIBLE -> new ContractTypes.Quota("res.gold", ContractTypes.crucibleCells(tier));
            case BOILERS -> new ContractTypes.Quota("res.coal", 3);
            case QUEEN -> new ContractTypes.Quota("res.heartstone", 1);
            default -> throw new IllegalArgumentException(contract);
        };
        return new RunSpec(Rng.mix(boardSeed + slot + 1), contract, tier, q.resourceId(), q.units(), 1, false);
    }
}
