package io.worxbend.lodeember.core.api;

/**
 * One helping of damage.
 *
 * @param source target id of whoever caused it, {@link TargetGroup#ofMaterial}, or {@link TargetGroup#NONE}
 * @param pushX change of velocity in px/s
 * @param status {@link Status} bits to apply
 * @param statusSeconds how long they last, or 0 for the usual time of each effect
 */
public record Damage(float amount, Kind kind, int source, float pushX, float pushY, int status, float statusSeconds) {
    public enum Kind { BULLET, BLAST, FIRE, COLD, ARC, ACID, CRUSH, MELEE, DROWNING }

    public static Damage of(float amount, Kind kind, int source) {
        return new Damage(amount, kind, source, 0, 0, 0, 0);
    }
}
