package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Draws the contracts on offer, game-design.md section 7. */
public final class ContractBoard {
    private static final String HAUL = "msn.haul";
    private static final String CRUCIBLE = "msn.crucible";
    private static final String BOILERS = "msn.boilers";
    private static final String QUEEN = "msn.queen";
    /** How often a contract that may have a condition has one. */
    private static final float CONDITION = 0.8f;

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
        if (!profile.novice()) {
            conditions(seed, board);
        }
        return List.copyOf(board);
    }

    /**
     * At most one of each kind, and one contract without any. A stream of its own per slot, so that the contracts stay what
     * they were, and asking for another tier changes only the last one.
     */
    private static void conditions(long seed, List<RunSpec> board) {
        int plain = board.getFirst().contractId().equals(QUEEN) ? 0 : Rng.of(seed, "board.plain").below(board.size());
        Set<String> used = new HashSet<>();
        for (int i = 0; i < board.size(); i++) {
            Rng rng = Rng.of(seed, "board.condition." + i);
            if (i == plain || !rng.chance(CONDITION)) {
                continue;
            }
            int tier = board.get(i).tier();
            List<Conditions.Condition> open = Conditions.ALL.all().stream().filter(c -> c.fits(tier) && !used.contains(c.id())).toList();
            String id = open.get(rng.below(open.size())).id();
            used.add(id);
            board.set(i, board.get(i).withCondition(id));
        }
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
