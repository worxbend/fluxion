package io.worxbend.lodeember.core.meta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PurchasesTest {
    private static final Map<String, Integer> PLENTY = Map.of("res.iron", 9000, "res.coal", 9000, "res.gold", 9000,
            "res.blastspar", 9000, "res.rimeglass", 9000, "res.ember", 9000, "res.heartstone", 9);

    private static Profile hearth(int level) {
        return Profile.fresh(1).withBank(PLENTY).withBuildings(Map.of("bld.hearth", level));
    }

    @Test
    void aLevelIsPaidAndBuiltAndNothingElseChanges() {
        Profile before = hearth(1);
        Profile after = Purchases.building(before, "bld.medbay");
        assertEquals(1, after.level("bld.medbay"));
        Map<String, Integer> bank = new HashMap<>(PLENTY);
        Buildings.ALL.get("bld.medbay").cost(1).units().forEach((ore, n) -> bank.merge(ore, -n, Integer::sum));
        assertEquals(bank, after.bank());
        assertEquals(before, after.withBank(before.bank()).withBuildings(before.buildings()));
        assertEquals(0, before.level("bld.medbay"), "the old one stays as it was");
    }

    @Test
    void whatIsNotOpenOrNotPaidForIsRefused() {
        assertNull(Purchases.building(hearth(1).withBuildings(Map.of("bld.hearth", 1, "bld.forge", 1)), "bld.forge"), "Hearth first");
        assertNull(Purchases.building(hearth(1), "bld.hearth"), "Seals");
        assertNull(Purchases.building(hearth(5).withSeals(99), "bld.hearth"), "the last level");
        assertNull(Purchases.building(hearth(1), "bld.nothing"));
        Map<String, Integer> short1 = new HashMap<>(Buildings.ALL.get("bld.medbay").cost(1).units());
        assertNotNull(Purchases.building(hearth(1).withBank(short1), "bld.medbay"), "exactly enough");
        short1.merge("res.iron", -1, Integer::sum);
        assertNull(Purchases.building(hearth(1).withBank(short1), "bld.medbay"));
    }

    @Test
    void theThirdHearthOpensHazard() {
        Profile rich = hearth(1).withSeals(99);
        Profile second = Purchases.building(rich, "bld.hearth");
        assertEquals(1, second.hazardUnlocked());
        assertEquals(2, Purchases.building(second, "bld.hearth").hazardUnlocked());
    }
}
