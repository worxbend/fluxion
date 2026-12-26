package io.worxbend.lodeember.core.meta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.Biomes;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** What the board promises, over many boards. */
class ContractBoardTest {
    private static Profile at(int hearth, long seed) {
        return Profile.fresh(seed).withBuildings(Map.of("bld.hearth", hearth)).withRunStarted().withExtraction();
    }

    @Test
    void theFirstExpeditionIsFixed() {
        assertEquals(List.of(RunSpec.first(9)), ContractBoard.offers(Profile.fresh(9), 0));
    }

    @Test
    void theFirstContractWaitsUntilItIsDone() {
        Profile failedTwice = Profile.fresh(9).withRunStarted().withRunStarted();
        List<RunSpec> board = ContractBoard.offers(failedTwice, 0);
        assertEquals(3, board.size());
        assertTrue(board.getFirst().firstRun() && !board.get(1).firstRun());
        assertFalse(ContractBoard.offers(failedTwice.withExtraction(), 0).getFirst().firstRun());
    }

    @Test
    void sideJobsAskForSomethingElseThatTheLayerHas() {
        assertNull(SideJob.of(RunSpec.first(1)));
        for (int tier = 1; tier <= 4; tier++) {
            for (ContractTypes.Quota q : ContractTypes.quotas(tier)) {
                for (long seed = 0; seed < 20; seed++) {
                    SideJob side = SideJob.of(new RunSpec(seed, "msn.haul", tier, q.resourceId(), q.units(), 1, false));
                    assertNotEquals(q.resourceId(), side.resourceId());
                    int ore = Resources.ALL.get(side.resourceId()).ore();
                    assertTrue(Biomes.BY_TIER.get(tier).veins().stream().anyMatch(v -> v.mat() == ore), side + " in tier " + tier);
                }
            }
        }
    }

    @Test
    void everyBoardKeepsItsPromises() {
        Set<String> kinds = new HashSet<>();
        for (int hearth = 1; hearth <= 5; hearth++) {
            int top = Math.min(4, hearth);
            for (long seed = 0; seed < 300; seed++) {
                Profile p = at(hearth, seed);
                List<RunSpec> board = ContractBoard.offers(p, 0);
                assertEquals(board, ContractBoard.offers(p, 0));
                assertEquals(3, board.size());
                assertTrue(board.stream().anyMatch(s -> s.tier() == top));
                assertTrue(board.stream().anyMatch(s -> s.contractId().equals("msn.haul")));
                assertEquals(hearth >= 4, board.stream().anyMatch(s -> s.contractId().equals("msn.queen")));
                assertEquals(3, board.stream().map(s -> s.contractId() + s.tier() + s.resourceId()).distinct().count());
                assertEquals(3, board.stream().map(RunSpec::seed).distinct().count());
                for (RunSpec s : board) {
                    ContractDef def = ContractTypes.ALL.get(s.contractId());
                    assertTrue(s.tier() >= def.minTier() && s.tier() <= Math.min(top, def.maxTier()));
                    assertTrue(s.target() > 0 && s.hazard() == 1 && !s.firstRun());
                    kinds.add(s.contractId() + s.tier() + s.resourceId());
                }
            }
        }
        // 7 hauls, 3 crucibles, 4 boilers and the queen.
        assertEquals(15, kinds.size(), kinds.toString());
    }

    @Test
    void theWantedTierChangesOnlyTheLastSlot() {
        for (long seed = 0; seed < 50; seed++) {
            Profile p = at(4, seed);
            for (int tier = 1; tier <= 4; tier++) {
                List<RunSpec> asked = ContractBoard.offers(p, tier);
                assertEquals(tier, asked.getLast().tier());
                assertEquals(ContractBoard.offers(p, 0).subList(0, 2), asked.subList(0, 2));
            }
        }
        assertEquals(2, ContractBoard.offers(at(2, 1), 4).getLast().tier(), "not deeper than the Hearth allows");
    }
}
