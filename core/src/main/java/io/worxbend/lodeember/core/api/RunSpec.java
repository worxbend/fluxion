package io.worxbend.lodeember.core.api;

/**
 * What an expedition is, decided on the contract board. World generation is a pure function of it.
 *
 * @param contractId for example {@code msn.haul}
 * @param tier contract tier 1 to 4
 * @param resourceId the ore the contract asks for, for example {@code res.iron}
 * @param target units, cells or boilers needed, by contract type
 * @param hazard 1 to 3
 * @param condition what is different about it, for example {@code cond.gassy}, or null
 */
public record RunSpec(long seed, String contractId, int tier, String resourceId, int target, int hazard, boolean firstRun,
        String condition) {
    /** A contract like any other. */
    public RunSpec(long seed, String contractId, int tier, String resourceId, int target, int hazard, boolean firstRun) {
        this(seed, contractId, tier, resourceId, target, hazard, firstRun, null);
    }

    /** The fixed first expedition. */
    public static RunSpec first(long seed) {
        return new RunSpec(seed, "msn.haul", 1, "res.iron", 120, 1, true);
    }

    public RunSpec withHazard(int newHazard) {
        return new RunSpec(seed, contractId, tier, resourceId, target, newHazard, firstRun, condition);
    }

    public RunSpec withSeed(long newSeed) {
        return new RunSpec(newSeed, contractId, tier, resourceId, target, hazard, firstRun, condition);
    }

    public RunSpec withCondition(String id) {
        return new RunSpec(seed, contractId, tier, resourceId, target, hazard, firstRun, id);
    }
}
