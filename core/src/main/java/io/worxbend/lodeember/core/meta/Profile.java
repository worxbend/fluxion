package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.util.Rng;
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
 * @param records commissions done, best times in seconds and the like, by id: see {@link Commissions} and {@link Feats}
 */
public record Profile(Map<String, Integer> bank, Map<String, Integer> buildings, Set<String> unlocked,
        Map<String, String> loadout, int seals, int runs, int extractions, int hazardUnlocked, Set<String> hintsDone,
        long nextSeed, Map<String, Integer> records) {
    public Profile {
        bank = Collections.unmodifiableMap(new TreeMap<>(bank));
        buildings = Collections.unmodifiableMap(new TreeMap<>(buildings));
        unlocked = Collections.unmodifiableSet(new TreeSet<>(unlocked));
        loadout = Collections.unmodifiableMap(new TreeMap<>(loadout));
        hintsDone = Collections.unmodifiableSet(new TreeSet<>(hintsDone));
        records = Collections.unmodifiableMap(new TreeMap<>(records));
    }

    /** Somebody without records. */
    public Profile(Map<String, Integer> bank, Map<String, Integer> buildings, Set<String> unlocked, Map<String, String> loadout,
            int seals, int runs, int extractions, int hazardUnlocked, Set<String> hintsDone, long nextSeed) {
        this(bank, buildings, unlocked, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed, Map.of());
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

    /** Has never brought a contract home: the first one stays on offer. */
    public boolean novice() {
        return extractions == 0;
    }

    /** The very first expedition starts without a look at the board. */
    public boolean firstRun() {
        return runs == 0;
    }

    /** Weapons and tools without a recipe are owned by everybody. */
    public boolean owns(String itemId, Unlock unlock) {
        return unlock == null || unlocked.contains(itemId);
    }

    public Profile withBank(Map<String, Integer> newBank) {
        return new Profile(newBank, buildings, unlocked, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed, records);
    }

    public Profile withBuildings(Map<String, Integer> levels) {
        return new Profile(bank, levels, unlocked, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed, records);
    }

    public Profile withUnlocked(Set<String> recipes) {
        return new Profile(bank, buildings, recipes, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed, records);
    }

    public Profile withLoadout(Map<String, String> items) {
        return new Profile(bank, buildings, unlocked, items, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed, records);
    }

    public Profile withSeals(int earned) {
        return new Profile(bank, buildings, unlocked, loadout, earned, runs, extractions, hazardUnlocked, hintsDone, nextSeed, records);
    }

    /** Opens a Hazard level, never closes one. */
    public Profile withHazard(int level) {
        return new Profile(bank, buildings, unlocked, loadout, seals, runs, extractions, Math.max(level, hazardUnlocked),
                hintsDone, nextSeed, records);
    }

    public Profile withHints(Set<String> done) {
        return new Profile(bank, buildings, unlocked, loadout, seals, runs, extractions, hazardUnlocked, done, nextSeed, records);
    }

    /** One more expedition set out: it counts from here on, however it ends, and the board is drawn anew. */
    public Profile withRunStarted() {
        return new Profile(bank, buildings, unlocked, loadout, seals, runs + 1, extractions, hazardUnlocked, hintsDone,
                Rng.mix(nextSeed + 0x9E3779B97F4A7C15L), records);
    }

    public Profile withExtraction() {
        return new Profile(bank, buildings, unlocked, loadout, seals, runs, extractions + 1, hazardUnlocked, hintsDone, nextSeed, records);
    }

    public Profile withRecord(String id, int value) {
        Map<String, Integer> all = new TreeMap<>(records);
        all.put(id, value);
        return new Profile(bank, buildings, unlocked, loadout, seals, runs, extractions, hazardUnlocked, hintsDone, nextSeed, all);
    }
}
