package io.worxbend.lodeember.core.api;

/** A number that buildings and level-ups can change. The value here is the one with no bonuses at all. */
public enum Stat {
    MAX_HEALTH(100),
    /** px/s */
    WALK_SPEED(92),
    AIR_ACCEL(600),
    /** Seconds of thrust in a full tank. */
    JET_FUEL(1.6f),
    AIR_SECONDS(8),
    /** E per second. */
    DRILL_POWER(1100),
    DRILL_RADIUS(9),
    /** Factor on the weapon's own damage. */
    WEAPON_DAMAGE(1),
    FIRE_RATE(1),
    RELOAD_TIME(1),
    MAGAZINE(1),
    /** Units the bag holds. */
    BAG(100),
    PICKUP_RADIUS(28),
    /** Factor on damage from fire, lava and burning. */
    FIRE_TAKEN(1),
    BLAST_RADIUS(1),
    /** Share of the player's own explosions that hurts the player. */
    SELF_BLAST(0.4f),
    ORE_YIELD(1),
    /** Share of ordinary ore an explosion recovers. */
    BLASTED_ORE(0.5f),
    BLASTED_SPAR(0.35f),
    IGNITE_CHANCE(0),
    CHILL_CHANCE(0),
    /** Health per second in the safe zone. */
    BASE_HEAL(5),
    REVIVES(0),
    REROLLS(1),
    /** Units of ore to power a gate. */
    GATE_FUEL(20),
    /** Seconds of cranking to power a gate. */
    GATE_CRANK(20),
    /** Share of the bag lost by an emergency recall. */
    RECALL_LOSS(0.5f),
    STRUCTURE_COST(1),
    STRUCTURE_HEALTH(1),
    STRUCTURE_SPEED(1),
    RAMPART_TURRETS(0),
    RAMPART_TURRET_DAMAGE(1),
    RAMPART_HEALTH(0);

    public final float base;

    Stat(float base) {
        this.base = base;
    }
}
