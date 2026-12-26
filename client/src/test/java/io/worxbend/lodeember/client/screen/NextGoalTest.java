package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.worxbend.lodeember.core.meta.Profile;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NextGoalTest {
    @Test
    void namesTheBuildingThatWantsLeast() {
        Profile p = Profile.fresh(1).withBuildings(Map.of("bld.medbay", 1, "bld.drafting", 1, "bld.ramparts", 1));
        assertEquals("Hearth 2: 1 more Seal, 9 coal", NextGoal.text(p.withSeals(1).withBank(Map.of("res.iron", 130, "res.coal", 51))));
        assertEquals("Hearth 2: ready to build", NextGoal.text(p.withSeals(2).withBank(Map.of("res.iron", 130, "res.coal", 60))));
        assertEquals("Medbay 1: 10 iron", NextGoal.text(Profile.fresh(1).withBank(Map.of("res.iron", 30, "res.coal", 40))
                .withBuildings(Map.of("bld.drafting", 1, "bld.ramparts", 1))));
    }
}
