package io.worxbend.lodeember.core.api;

/**
 * How far the player is with a feat, see {@code Feats}.
 *
 * @param before how far when this expedition began
 * @param done never more than {@code target}
 * @param finished in this expedition or an earlier one
 * @param fresh in this expedition
 */
public record FeatView(String id, int before, int done, int target, boolean finished, boolean fresh) {
    public float share() {
        return done / (float) target;
    }

    /** This expedition brought it closer. */
    public boolean moved() {
        return done > before;
    }
}
