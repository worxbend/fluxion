package io.worxbend.lodeember.core.enemy;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Nobody stands about in the caves of a real world. */
@ResourceLock("big-world")
class StuckTest {
    /** The rule allows 6 s without progress before one burrows; the rest is slack for crowds. */
    private static final int LONGEST = 15 * 60;

    @Test
    void the_first_waves_in_the_first_layer() {
        check(1, 700, 110, null);
    }

    @Tag("slow")
    @ParameterizedTest
    @CsvSource({"1, 700, enm.skitterling", "3, 700, enm.skitterling", "1, 700, enm.borer", "3, 700, enm.borer",
        "1, 700, enm.cindertick", "2, 2100, enm.cindertick", "1, 700, enm.gasbag", "1, 2100, enm.spitter",
        "3, 2100, enm.spitter", "1, 3500, enm.rimeback", "3, 3500, enm.rimeback", "1, 5000, enm.magmaw",
        "3, 5000, enm.magmaw"})
    void each_type_for_two_minutes(long seed, int depth, String type) {
        check(seed, depth, 120, type);
    }

    @Tag("slow")
    @ParameterizedTest
    @CsvSource({"1, 700", "2, 2100", "3, 3500", "1, 5000"})
    void whole_swarms_for_five_minutes(long seed, int depth) {
        check(seed, depth, 300, null);
    }

    private static void check(long seed, int depth, int seconds, String only) {
        SwarmBench.watch(seed, depth, seconds, only, false).forEach((type, row) -> {
            // Lodebacks graze in peace and may take their time.
            if (!type.equals("enm.lodeback")) {
                assertTrue(row.longest < LONGEST, type + " stood still for " + row.longest / 60f + " s");
            }
        });
    }
}
