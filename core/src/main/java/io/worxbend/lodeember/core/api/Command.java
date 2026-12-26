package io.worxbend.lodeember.core.api;

/** One-off player decisions. Queued by the client and applied at the start of the next tick, or at once while paused. */
public sealed interface Command {
    record Pause(boolean on) implements Command {}

    record PickCard(int index) implements Command {}

    record RerollCards() implements Command {}

    /** Takes none of the cards but a little health. */
    record SkipCards() implements Command {}

    /** Buys the next level of a building. */
    record UpgradeBuilding(String buildingId) implements Command {}

    /** Buys a weapon or tool recipe. */
    record Craft(String itemId) implements Command {}

    /** @param slot 0 and 1 are weapons, 2 is the utility tool */
    record Equip(int slot, String itemId) implements Command {}

    record SelectWeapon(int slot) implements Command {}

    record SwapUtility() implements Command {}

    /** @param x left edge in px @param y top edge in px */
    record Build(String structureId, int x, int y, int rotation) implements Command {}

    record Dismantle(int structureId) implements Command {}

    /** Feeds a gate the player stands at. */
    record FuelGate(String gateId, String resourceId) implements Command {}

    /** Takes one of the three things in a cache the player stands at: 0 ore, 1 a card, 2 health and glimmer. */
    record OpenCache(int poiId, int choice) implements Command {}

    record Teleport(String gateId) implements Command {}

    /** Remembers a finished hint in the profile. */
    record HintDone(String hintId) implements Command {}

    record Abandon() implements Command {}
}
