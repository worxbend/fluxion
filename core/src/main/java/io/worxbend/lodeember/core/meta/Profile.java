package io.worxbend.lodeember.core.meta;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Everything that survives a run. Immutable: a change makes a new one. Keys are ids from game-design.md, sorted so the
 * saved text is always the same; ids unknown to this version are kept.
 *
 * @param bank resource id to units
 * @param buildings building id to level
 * @param unlocked weapon and tool recipes bought
 * @param loadout {@code slot.0}, {@code slot.1} and {@code slot.2} to item id
 * @param seals earned in total, never spent
 * @param hazardUnlocked highest Hazard level offered
 * @param hintsDone hint ids
 * @param nextSeed seeds the contract board
 */
public record Profile(Map<String, Integer> bank, Map<String, Integer> buildings, Set<String> unlocked,
        Map<String, String> loadout, int seals, int runs, int extractions, int hazardUnlocked, Set<String> hintsDone,
        long nextSeed) {
    public Profile {
        bank = Collections.unmodifiableMap(new TreeMap<>(bank));
        buildings = Collections.unmodifiableMap(new TreeMap<>(buildings));
        unlocked = Collections.unmodifiableSet(new TreeSet<>(unlocked));
        loadout = Collections.unmodifiableMap(new TreeMap<>(loadout));
        hintsDone = Collections.unmodifiableSet(new TreeSet<>(hintsDone));
    }

    /** A new player's profile. */
    public static Profile fresh(long seed) {
        return new Profile(Map.of(), Map.of(), Set.of(), Map.of("slot.0", "wpn.rivet_gun"), 0, 0, 0, 1, Set.of(), seed);
    }

    public int banked(String resourceId) {
        return bank.getOrDefault(resourceId, 0);
    }

    /** Current level, the starting level if never upgraded. */
    public int level(String buildingId) {
        return buildings.getOrDefault(buildingId, Buildings.ALL.get(buildingId).startLevel());
    }

    public Profile withBank(Map<String, Integer> newBank) {
        return new Profile(newBank, buildings, unlocked, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed);
    }

    public Profile withBuildings(Map<String, Integer> levels) {
        return new Profile(bank, levels, unlocked, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed);
    }
}
