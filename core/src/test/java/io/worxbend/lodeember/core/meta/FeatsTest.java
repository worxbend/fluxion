package io.worxbend.lodeember.core.meta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.meta.Feats.Feat;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** The table of feats makes sense and can be earned in full. */
class FeatsTest {
    @Test
    void everyFeatHasItsWordsAndAPrefixNobodyElseCounts() {
        Set<String> names = new HashSet<>();
        for (Feat f : Feats.ALL.all()) {
            assertTrue(f.id().matches("feat\\.[a-z0-9_]+"), f.id());
            assertTrue(names.add(f.name()), f.name());
            assertTrue(f.name().length() <= 24 && f.about().length() <= 60, f.id());
            assertFalse(f.about().endsWith("."), f.id());
            assertTrue(f.target() > 0, f.id());
            assertEquals(f.group().equals("Secret"), f.secret(), f.id());
            for (String taken : List.of("com.", "won.", "best.")) {
                assertFalse(f.id().startsWith(taken) || f.measure().startsWith(taken), f.id());
            }
        }
    }

    @Test
    void aCareerWithEverythingInItEarnsThemAll() {
        Map<String, Integer> records = new TreeMap<>();
        for (Feat f : Feats.ALL.all()) {
            if (f.measure().contains(".")) {
                records.merge(f.measure(), f.target(), Math::max);
            }
        }
        for (int i = 1; i <= 4; i++) {
            records.put(Feats.LAYER + i, 1);
            records.put(Feats.TIER + i, 1);
        }
        Resources.ALL.all().forEach(r -> records.put(Feats.ORE + r.id(), 1));
        records.put("sum.gold_cells", 200 * Resources.CELLS_PER_UNIT);
        Map<String, Integer> levels = new TreeMap<>();
        Buildings.ALL.all().forEach(b -> levels.put(b.id(), b.maxLevel()));
        Profile p = new Profile(Map.of(), levels, Set.of(), Map.of(), 22, 40, 30, 3, Set.of(), 1, records);
        for (FeatView v : Feats.all(p)) {
            assertEquals(v.target(), v.done(), v.id());
            assertFalse(v.finished(), "only a run hands them out");
        }
        assertTrue(Feats.all(Profile.fresh(1)).stream().allMatch(v -> v.done() < v.target()), "nothing for nothing");
    }

    @Test
    void theHardOnesPayMoreAndGoldOnlyToThoseWhoCanUseIt() {
        Profile p = Profile.fresh(1);
        assertEquals(Map.of("res.iron", 20, "res.coal", 10), Feats.pay(Feats.ALL.get("feat.dig"), p).units());
        assertEquals(Map.of("res.iron", 60), Feats.pay(Feats.ALL.get("feat.queen"), p).units());
        assertEquals(Map.of("res.iron", 60, "res.gold", 20),
                Feats.pay(Feats.ALL.get("feat.queen"), p.withBuildings(Map.of("bld.hearth", 3))).units());
    }
}
