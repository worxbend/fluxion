package io.worxbend.lodeember.core.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.meta.Conditions;
import org.junit.jupiter.api.Test;

/** What the conditions of a contract do to the mountain. {@link ConditionSweep} tries many more seeds. */
class ConditionsWorldTest {
    private static int cells(String condition, int tier, int mat) {
        RunSpec spec = WorldPicture.spec(5, "msn.haul", tier).withCondition(condition);
        WorldGen.Result made = new LayeredWorldGen().generate(spec, _ -> {});
        WorldChecks.all(spec, made.world(), made.layout().places());
        return Inspector.count(made.world(), mat, tier);
    }

    @Test
    void gassyLayersHoldMoreMethane() {
        assertTrue(cells(Conditions.GASSY, 1, Mat.METHANE) > cells(null, 1, Mat.METHANE) + 4000);
    }

    @Test
    void floodedLayersHoldMoreWater() {
        assertTrue(cells(Conditions.FLOODED, 2, Mat.WATER) > cells(null, 2, Mat.WATER) + 5000);
    }

    @Test
    void richVeinsHoldFortyPercentMore() {
        // Not the ore of the contract, which is topped up either way.
        assertEquals(1.4f, cells(Conditions.RICH, 2, Mat.IRON) / (float) cells(null, 2, Mat.IRON), 0.2f);
    }
}
