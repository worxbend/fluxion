package io.worxbend.lodeember.core.scenario;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Map;
import java.util.Set;

/** Whole contracts in full worlds, played by {@link Miner}. */
final class PlayScenarios {
    private PlayScenarios() {}

    static void register(Registry<Scenario> all) {
        all.add(contract("play_first", "msn.first", 1, null));
        for (int tier = 1; tier <= 4; tier++) {
            all.add(contract("play_haul" + tier, "msn.haul", tier, null));
        }
        all.add(contract("play_boilers", "msn.boilers", 1, null));
        all.add(contract("play_crucible", "msn.crucible", 2, null));
        all.add(contract("play_queen", "msn.queen", 4, null));
    }

    /** For runs nobody watches: every hand is taken at once, also the rare one of a lodeback, or the run would wait for ever. */
    static void pickCards(RunContext run) {
        Miner.pickCards(run);
        run.events().on(GameEvent.Notice.class, n -> {
            if (n.id().equals("msg.joy.lodeback")) {
                ((Run) run).command(new Command.PickCard(0));
            }
        });
    }

    /** What a player owns who is offered contracts of this tier for the first time or soon after. */
    static Profile profile(int tier) {
        Map<String, Integer> levels = Map.of("bld.hearth", tier, "bld.vault", tier, "bld.forge", tier, "bld.workshop", tier,
                "bld.medbay", tier - 1, "bld.gatehouse", tier, "bld.drafting", tier - 1, "bld.ramparts", tier - 1);
        Profile p = Profile.fresh(1).withBuildings(levels);
        return switch (tier) {
            case 1 -> p;
            case 2 -> p.withUnlocked(Set.of("wpn.scattergun")).withLoadout(Map.of("slot.0", "wpn.rivet_gun", "slot.1", "wpn.scattergun"));
            default -> p.withUnlocked(Set.of("wpn.cryo_lance", "tool.siphon")).withLoadout(Map.of("slot.0", "wpn.rivet_gun", "slot.1",
                    "wpn.cryo_lance", "slot.2", "tool.siphon"));
        };
    }

    /** @param resource the ore of a haul, or null for the first the tier offers */
    static Scenario contract(String name, String contract, int tier, String resource) {
        return contract(name, contract, tier, resource, null);
    }

    /** @param condition see {@link io.worxbend.lodeember.core.meta.Conditions}, or null */
    static Scenario contract(String name, String contract, int tier, String resource, String condition) {
        RunSpec plain = switch (contract) {
            case "msn.first" -> RunSpec.first(1);
            case "msn.crucible" -> new RunSpec(1, contract, tier, "res.gold", ContractTypes.crucibleCells(tier), 1, false);
            case "msn.boilers" -> new RunSpec(1, contract, tier, "res.coal", 3, 1, false);
            case "msn.queen" -> new RunSpec(1, contract, tier, "res.heartstone", 1, 1, false);
            default -> {
                ContractTypes.Quota q = ContractTypes.quotas(tier).stream()
                        .filter(o -> resource == null || o.resourceId().equals(resource)).findFirst().orElseThrow();
                yield new RunSpec(1, contract, tier, q.resourceId(), q.units(), 1, false);
            }
        };
        RunSpec spec = condition == null ? plain : plain.withCondition(condition);
        return Scenario.named(name, "Plays " + ContractTypes.ALL.get(spec.contractId()).name() + ", tier " + tier + ", from start to end")
                .withSpec(spec).withProfile(profile(tier)).withSetup(PlayScenarios::pickCards).withScript(new Miner());
    }
}
