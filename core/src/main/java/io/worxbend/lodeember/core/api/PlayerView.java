package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.phys.Body;
import java.util.List;

public interface PlayerView {
    Body body();

    float health();

    float maxHealth();

    /** 0 to 1. */
    float air();

    /** 0 to 1. */
    float fuel();

    /** Aim point in world px. */
    float aimX();

    float aimY();

    /** {@link Status} bits. */
    int status();

    /** Names of art-audio.md 5.2: idle, run, jump, fall, fly, land, drill, hurt, crank, teleport, die. */
    String anim();

    /** Ticks since that animation began. */
    int animTick();

    boolean facingLeft();

    /** The two weapon slots; an empty slot is null. */
    List<WeaponView> weapons();

    /** Slot in hand, 0 or 1. */
    int weaponSlot();

    /** {@code tool.satchel}, {@code tool.siphon} or null. */
    String utility();

    /** Satchel charges, or siphon cells held. */
    int utilityAmount();

    /** Material in the siphon's tank, 0 when empty or not a siphon. */
    default int utilityMat() {
        return 0;
    }

    /** Points of {@code up.rock_shield} left. */
    default float barrier() {
        return 0;
    }

    boolean drilling();

    /** How close dry blastspar under the drill is to going off, 0 to 1. Pulsing the drill lets it cool. */
    default float drillHeat() {
        return 0;
    }

    boolean dead();

    /** @param reload01 0 when ready, else how far the reload has come */
    record WeaponView(String id, int ammo, int magazine, float reload01) {}
}
