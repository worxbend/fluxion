package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Unlock;

/**
 * A weapon's own numbers, before {@code Stat} factors.
 *
 * @param damage per pellet, or per hit for beams
 * @param rate shots per second
 * @param reach px
 * @param speed px/s of the shot, 0 for beams and cones
 * @param digEnergy E per hit
 * @param blastRadius 0 if it does not explode
 */
public record WeaponDef(String id, String name, String about, float damage, int pellets, float rate, int magazine,
        float reload, int reach, float speed, float digEnergy, int blastRadius, Unlock unlock) {}
