package io.worxbend.lodeember.core.api;

/** The player as other core systems may change it. */
public interface Player extends PlayerView, TargetGroup {
    void tick(PlayerInput input);

    void heal(float amount);

    /** Puts the feet at a point, stops all motion and pushes out of solids. */
    void teleport(int x, int footY);

    /** Ignores hits for a while. */
    void shield(float seconds);

    /** Holds the player still in an animation for this tick: {@code crank}, {@code teleport}. Call before the player ticks. */
    void pose(String anim);

    /** Slot 0 and 1 are weapons, 2 is the utility tool. Null empties a slot. */
    void equip(int slot, String itemId);

    void selectWeapon(int slot);
}
