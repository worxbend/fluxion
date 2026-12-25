package io.worxbend.lodeember.core.api;

import java.util.Map;

/**
 * What a run came to, for the end screen. Counted live.
 *
 * @param unitsByMethod {@code Loot.Method} name to units won
 * @param unitsLost ore burnt, eaten or shattered
 * @param reward paid on extraction, else {@link Cost#FREE}
 */
public record RunSummary(Map<String, Integer> unitsByMethod, int unitsLost, int banked, int kills, Cost reward, int seals) {}
