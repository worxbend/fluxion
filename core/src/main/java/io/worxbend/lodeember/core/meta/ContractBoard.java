package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.RunSpec;
import java.util.List;

/** Placeholder: always offers the first expedition. To be written by the progression workstream. */
public final class ContractBoard {
    private ContractBoard() {}

    /** The contracts on the board, a pure function of the profile. One on the very first run, else three. */
    public static List<RunSpec> offers(Profile profile) {
        return List.of(RunSpec.first(profile.nextSeed()));
    }
}
