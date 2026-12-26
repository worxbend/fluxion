package io.worxbend.lodeember.client.screen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.client.app.Rewards;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PaydayTest {
    @Test
    void theCountRunsDownToNothingInTime() {
        assertEquals(40, Payday.left(40, 0, 44));
        assertTrue(Payday.left(40, 43, 44) > 0);
        assertEquals(0, Payday.left(40, 44, 44));
        assertEquals(80, Rewards.bankTicks(5000));
        for (int units : new int[] {1, 7, 120}) {
            int before = units;
            for (int age = 0; age <= 80; age++) {
                int left = Payday.left(units, age, Rewards.bankTicks(units));
                assertTrue(left <= before && left >= 0);
                before = left;
            }
            assertEquals(0, before);
        }
    }

    @Test
    void itShowsForAHundredTicksAndThenPointsAtWhatCanBeBought() {
        try (Expedition run = Scenario.named("t", "t").withWorld(new Arena()).withProfile(Profile.fresh(1).withBank(Map.of("res.iron", 900, "res.coal", 900)))
                .start(1)) {
            Payday p = new Payday();
            run.tick(PlayerInput.NONE);
            p.tick(run);
            assertFalse(p.bank(30), "an empty bag tells nothing");
            p.event(new GameEvent.PickedUp("res.iron", 30, 0, 0));
            p.event(new GameEvent.PickedUp("res.glimmer", 3, 0, 0));
            assertTrue(p.bank(30));
            assertEquals(17, p.height(200));
            assertTrue(p.shops().isEmpty());
            for (int i = 0; i < 100; i++) {
                p.tick(run);
            }
            assertEquals(0, p.height(200));
            assertFalse(p.shops().isEmpty());
            assertTrue(p.shops().size() <= 3);
            run.player().teleport(run.layout().baseX() + 400, run.layout().groundY());
            p.tick(run);
            assertTrue(p.shops().isEmpty(), "only at the base");
        }
    }

    @Test
    void whatIsSpentAtOnceIsNotADebt() {
        assertEquals(0, Payday.inVault(10, 60));
        assertEquals(40, Payday.inVault(100, 60));
    }

    @Test
    void aSecondBankingAddsUp() {
        Payday p = new Payday();
        p.event(new GameEvent.PickedUp("res.iron", 30, 0, 0));
        p.bank(30);
        p.event(new GameEvent.PickedUp("res.coal", 5, 0, 0));
        p.bank(5);
        assertEquals(0, p.coming("res.iron"), "counted once, not from the start again");
        assertEquals(5, p.coming("res.coal"));
        assertEquals(28, p.height(200));
        assertEquals(17, p.height(20));
        assertEquals(0, p.height(12));
    }
}
