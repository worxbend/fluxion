package io.worxbend.lodeember.core.api;

/**
 * A commission of the guild that this expedition counts for.
 *
 * @param done never more than {@code target}
 * @param finished in this expedition
 */
public record CommissionView(String id, String name, int done, int target, boolean finished) {}
