package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.RunSpec;
import java.util.List;

/** Placeholder: always offers the first expedition. To be written by the progression workstream. */
public final class ContractBoard {
    private ContractBoard() {}

    /**
     * The contracts on the board, a pure function of its arguments, at Hazard 1: the screen applies the player's choice
     * with {@code RunSpec.withHazard}. One on the very first run, else three.
     *
     * @param wantedTier tier the player set for the last slot, 0 to leave it to the board
     */
    public static List<RunSpec> offers(Profile profile, int wantedTier) {
        return List.of(RunSpec.first(profile.nextSeed()));
    }
}
