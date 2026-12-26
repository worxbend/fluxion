package io.worxbend.lodeember.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.api.Unlock;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.enemy.EnemyDef;
import io.worxbend.lodeember.core.enemy.EnemyTypes;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.Upgrades;
import io.worxbend.lodeember.core.player.ToolDef;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.WeaponDef;
import io.worxbend.lodeember.core.player.Weapons;
import io.worxbend.lodeember.core.run.StatSheet;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The content tables agree with the design and with each other. */
class ContentTest {
    @Test
    void countsMatchTheDesign() {
        assertEquals(6, Weapons.ALL.size());
        assertEquals(4, Tools.ALL.size());
        assertEquals(6, StructureTypes.ALL.size());
        assertEquals(10, EnemyTypes.ALL.size());
        assertEquals(31, Upgrades.ALL.size(), "30 and the filler");
        assertEquals(9, Buildings.ALL.size());
        assertEquals(4, ContractTypes.ALL.size());
        assertEquals(5, Biomes.ALL.size());
        assertEquals(7, Resources.ALL.size());
        assertEquals(35, Feats.ALL.size());
    }

    @Test
    void biomesCoverTheWorldWithoutGaps() {
        int y = 0;
        for (BiomeDef b : Biomes.BY_TIER) {
            assertEquals(y, b.y0(), b.id());
            y = b.y1();
        }
        assertEquals(6000, y);
    }

    @Test
    void spawnWeightsAddUpToAHundred() {
        for (int tier = 0; tier < 4; tier++) {
            int t = tier;
            assertEquals(100, EnemyTypes.ALL.all().stream().mapToInt((EnemyDef e) -> e.weight()[t]).sum());
        }
    }

    @Test
    void recipesPointAtRealBuildingLevels() {
        for (WeaponDef w : Weapons.ALL.all()) {
            check(w.unlock());
        }
        for (ToolDef t : Tools.ALL.all()) {
            check(t.unlock());
        }
    }

    private static void check(Unlock u) {
        if (u != null) {
            assertTrue(u.level() <= Buildings.ALL.get(u.buildingId()).maxLevel());
            u.cost().units().keySet().forEach(Resources.ALL::get);
        }
    }

    @Test
    void buildingsHaveABonusRowPerLevel() {
        for (BuildingDef b : Buildings.ALL.all()) {
            assertTrue(b.bonuses().isEmpty() || b.bonuses().size() == b.maxLevel(), b.id());
        }
        assertEquals(1, Buildings.ALL.get("bld.hearth").cost(5).units().get("res.heartstone"));
    }

    @Test
    void costsParseScaleAndCompare() {
        Cost c = Cost.of("120 Fe 5 Co");
        assertEquals(Map.of("res.iron", 84, "res.coal", 4), c.times(0.7f).units());
        assertTrue(c.coveredBy(Map.of("res.iron", 120, "res.coal", 5)));
        assertTrue(!c.coveredBy(Map.of("res.iron", 500)));
    }

    @Test
    void statsAddPercentagesBeforeMultiplying() {
        StatSheet s = new StatSheet(Profile.fresh(1).withBuildings(Map.of("bld.workshop", 3, "bld.forge", 3)));
        assertEquals(1850, s.get(Stat.DRILL_POWER), 0.01f);
        s.addRank("up.diamond_bit");
        s.addRank("up.diamond_bit");
        s.addRank("up.wide_bore");
        assertEquals(1850 * 1.55f, s.get(Stat.DRILL_POWER), 0.1f);
        assertEquals(11, s.get(Stat.DRILL_RADIUS));
        s.addRank("up.hot_loads");
        assertEquals(1.35f, s.get(Stat.WEAPON_DAMAGE), 0.001f);
        assertEquals(2, s.rank("up.diamond_bit"));
        assertEquals(1.5f, s.with("up.hot_loads").get(Stat.WEAPON_DAMAGE), 0.001f);
        assertEquals(1.35f, s.get(Stat.WEAPON_DAMAGE), 0.001f, "only a look ahead");
    }

    @Test
    void freshProfileHasTheStartingBase() {
        StatSheet s = new StatSheet(Profile.fresh(1));
        assertEquals(100, s.get(Stat.MAX_HEALTH));
        assertEquals(100, s.get(Stat.BAG));
        assertEquals(1, s.get(Stat.REROLLS));
    }

    @Test
    void rewardsAndSealsFollowTierAndHazard() {
        RunSpec haul = new RunSpec(1, "msn.haul", 3, "res.rimeglass", 60, 1, false);
        assertEquals(Map.of("res.iron", 50, "res.gold", 30, "res.rimeglass", 25), ContractTypes.reward(haul).units());
        assertEquals(2, ContractTypes.seals(haul));
        assertEquals(Map.of("res.iron", 90, "res.gold", 54, "res.rimeglass", 45), ContractTypes.reward(haul.withHazard(3)).units());
        assertEquals(5, ContractTypes.seals(new RunSpec(1, "msn.queen", 4, "res.heartstone", 1, 3, false)));
    }
}
