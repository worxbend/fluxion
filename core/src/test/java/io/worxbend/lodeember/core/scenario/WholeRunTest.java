package io.worxbend.lodeember.core.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.scenario.MinerBench.Result;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Every kind of contract from the first step to the Ascender in full worlds, by buttons and interface commands only.
 * The bot is clumsy, so it gets several seeds, and in the deeper layers healing as well: those lines prove that a
 * contract can be done, not how hard it is.
 */
class WholeRunTest {
    @Test
    void theFirstContractIsWithinReachOfAClumsyBeginner() {
        Result r = MinerBench.play("msn.first", 1, null, 2, 0, false);
        assertEquals(RunPhase.EXTRACTED, r.end(), r.toString());
        assertTrue(r.minutes() < 8, "a first run is short: " + r.minutes());
    }

    @Timeout(value = 15, unit = TimeUnit.MINUTES)
    @ParameterizedTest
    @Tag("slow")
    @CsvSource({"msn.haul, 1, 0", "msn.boilers, 1, 0", "msn.haul, 2, 25", "msn.crucible, 2, 25", "msn.haul, 3, 25", "msn.boilers, 3, 60",
        "msn.haul, 4, 25", "msn.crucible, 4, 60", "msn.queen, 4, 45"})
    void everyContractCanBeFinished(String contract, int tier, float aid) {
        StringBuilder tries = new StringBuilder();
        for (long seed = 1; seed <= 8; seed++) {
            Result r = MinerBench.play(contract, tier, null, seed, aid, false);
            if (r.end() == RunPhase.EXTRACTED) {
                return;
            }
            tries.append("\n seed ").append(seed).append(": ").append(r);
        }
        fail("nobody came home" + tries);
    }
}
