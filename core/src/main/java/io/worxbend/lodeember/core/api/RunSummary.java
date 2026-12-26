package io.worxbend.lodeember.core.api;

import java.util.Map;

/**
 * What a run came to, for the end screen. Counted live.
 *
 * @param unitsByMethod {@code Loot.Method} name to units won
 * @param unitsLost ore burnt, eaten or shattered
 * @param reward paid on extraction, else {@link Cost#FREE}
 * @param killedBy cause of death as in {@link GameEvent.PlayerHurt#by}, or null if alive
 * @param hurtBy cause to health and shield lost to it, in order of the ids
 *
 * <p>What was lost with the bag is not here: {@code RunView.bag()} keeps its contents after a failed run.
 */
public record RunSummary(Map<String, Integer> unitsByMethod, int unitsLost, int banked, int kills, Cost reward, int seals,
        String killedBy, Map<String, Integer> hurtBy) {
    public RunSummary(Map<String, Integer> unitsByMethod, int unitsLost, int banked, int kills, Cost reward, int seals) {
        this(unitsByMethod, unitsLost, banked, kills, reward, seals, null, Map.of());
    }
}
