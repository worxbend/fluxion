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
import java.util.stream.IntStream;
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

    @Test
    void conditionsNeverFillTheBoardAndNeverRepeat() {
        Set<String> seen = new HashSet<>();
        int with = 0;
        for (int hearth = 1; hearth <= 5; hearth++) {
            for (long seed = 0; seed < 400; seed++) {
                List<RunSpec> board = ContractBoard.offers(at(hearth, seed), 0);
                List<String> on = board.stream().map(RunSpec::condition).filter(java.util.Objects::nonNull).toList();
                assertTrue(on.size() <= 2, "one card has none");
                assertEquals(on.size(), Set.copyOf(on).size());
                for (RunSpec s : board) {
                    assertTrue(s.condition() == null || !s.contractId().equals("msn.queen") && Conditions.of(s).fits(s.tier()), s.toString());
                }
                seen.addAll(on);
                with += on.size();
            }
        }
        assertEquals(Conditions.ALL.all().size(), seen.size());
        assertTrue(with > 2000 && with < 3800, "about one or two of three: " + with);
        assertTrue(ContractBoard.offers(Profile.fresh(3), 0).stream().allMatch(s -> s.condition() == null));
        for (long seed = 0; seed < 50; seed++) {
            assertTrue(ContractBoard.offers(Profile.fresh(seed).withRunStarted(), 0).stream().allMatch(s -> s.condition() == null),
                    "none before the first contract is done");
        }
    }

    @Test
    void aConditionGoesWithItsContract() {
        RunSpec s = new RunSpec(1, "msn.boilers", 2, "res.coal", 3, 1, false, Conditions.GASSY);
        assertEquals(Conditions.GASSY, s.withHazard(2).withSeed(4).condition());
        assertNull(new RunSpec(1, "msn.boilers", 2, "res.coal", 3, 1, false).condition());
    }

    @Test
    void theHarderWorkPaysMoreAndTheSideJobWhatItAlwaysDid() {
        RunSpec haul = new RunSpec(1, "msn.haul", 2, "res.gold", 180, 1, false);
        RunSpec boilers = new RunSpec(1, "msn.boilers", 2, "res.coal", 3, 1, false);
        RunSpec pour = new RunSpec(1, "msn.crucible", 2, "res.gold", 900, 1, false);
        assertEquals(Map.of("res.iron", 40, "res.gold", 25, "res.blastspar", 15), ContractTypes.reward(haul).units());
        assertEquals(Map.of("res.iron", 100, "res.gold", 63, "res.blastspar", 38), ContractTypes.reward(boilers).units());
        assertEquals(Map.of("res.iron", 80, "res.gold", 50, "res.blastspar", 30), ContractTypes.reward(pour).units());
        for (RunSpec s : List.of(haul, boilers, pour, boilers.withCondition(Conditions.HUNTED))) {
            assertEquals(Map.of("res.iron", 30, "res.gold", 19, "res.blastspar", 12), SideJob.of(s).pay().units());
        }
        assertEquals(56, ContractTypes.reward(haul.withCondition(Conditions.BROKEN_GATES)).units().get("res.iron"));
        assertEquals(32, ContractTypes.reward(haul.withCondition(Conditions.QUIET)).units().get("res.iron"));
        assertNull(SideJob.of(haul.withCondition(Conditions.QUIET)));
        RunSpec queen = new RunSpec(1, "msn.queen", 4, "res.heartstone", 1, 1, false);
        assertEquals(Map.of("res.iron", 210, "res.gold", 105, "res.ember", 88), ContractTypes.reward(queen).units());
    }

    @Test
    void aShiftPaysTheSameForEveryContractAndMoreEachTime() {
        RunSpec haul = new RunSpec(1, "msn.haul", 2, "res.gold", 180, 1, false);
        assertEquals(Map.of(), ContractTypes.shiftPay(haul, 0).units());
        assertEquals(List.of(15, 35, 60, 85), IntStream.rangeClosed(1, 4)
                .mapToObj(n -> ContractTypes.shiftPay(haul, n).units().get("res.iron")).toList());
        assertEquals(ContractTypes.shiftPay(haul, 10), ContractTypes.shiftPay(haul, 25), "a base that holds for ever is no mint");
        assertEquals(ContractTypes.shiftPay(haul, 2), ContractTypes.shiftPay(new RunSpec(1, "msn.boilers", 2, "res.coal", 3, 1, false), 2));
        assertEquals(21, ContractTypes.shiftPay(haul.withCondition(Conditions.BROKEN_GATES), 1).units().get("res.iron"));
        assertEquals(27, ContractTypes.shiftPay(haul.withHazard(3), 1).units().get("res.iron"));
    }
}
