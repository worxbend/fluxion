package io.worxbend.lodeember.core.scenario;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.build.StructureTypes;
import io.worxbend.lodeember.core.gen.Place;
import io.worxbend.lodeember.core.meta.Buildings;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.player.Tools;
import io.worxbend.lodeember.core.player.Weapons;
import io.worxbend.lodeember.core.run.Expedition;
import io.worxbend.lodeember.core.util.Registry;
import io.worxbend.lodeember.core.util.Rng;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Somebody who understands nothing presses everything everywhere. Nothing may break, and the bank never goes below zero. */
@ResourceLock("big-world")
class MonkeyTest {
    private static final int TICKS = 60 * 60 * 3;

    private static Profile rich(int tier) {
        Map<String, Integer> bank = new TreeMap<>();
        Resources.ALL.all().forEach(r -> bank.put(r.id(), 3000));
        return PlayScenarios.profile(tier).withBank(bank).withSeals(30);
    }

    @ParameterizedTest
    @CsvSource({"msn.haul, 1, 31", "msn.crucible, 3, 32"})
    void nothingBreaks(String contract, int tier, long seed) {
        play(contract, tier, seed);
    }

    @Tag("slow")
    @ParameterizedTest
    @CsvSource({"msn.haul, 1, 41", "msn.haul, 2, 42", "msn.haul, 3, 43", "msn.haul, 4, 44", "msn.boilers, 1, 45", "msn.boilers, 2, 46",
        "msn.boilers, 3, 47", "msn.boilers, 4, 48", "msn.crucible, 2, 49", "msn.crucible, 3, 50", "msn.crucible, 4, 51", "msn.queen, 4, 52",
        "msn.queen, 4, 53", "msn.haul, 2, 54", "msn.haul, 4, 55"})
    void nothingBreaksAnywhere(String contract, int tier, long seed) {
        play(contract, tier, seed);
        play(contract, tier, seed + 100);
    }

    /** @return the hash at the end, the same for every number of threads */
    static long play(String contract, int tier, long seed) {
        Rng rng = Rng.of(seed, "monkey");
        try (Expedition run = PlayScenarios.contract("monkey", contract, tier, null).withProfile(rich(tier)).start(seed)) {
            int buttons = 0;
            for (int t = 0; t < TICKS && !run.phase().ended(); t++) {
                Body b = run.player().body();
                if (rng.chance(0.06f)) {
                    buttons = rng.below(1 << 10);
                    if (rng.chance(0.9f)) {
                        buttons &= ~PlayerInput.RECALL;
                    }
                }
                if (t % (60 * 12) == 0) {
                    // A new place each time, so that a short test sees all of the mountain.
                    List<Place> places = run.layout().places();
                    Place p = places.get(rng.below(places.size()));
                    run.player().teleport(p.x(), p.y());
                }
                if (rng.chance(0.08f)) {
                    ((Run) run).command(anything(run, rng));
                }
                if (run.paused()) {
                    run.command(new Command.PickCard(rng.below(3)));
                    run.command(new Command.Pause(false));
                    assertFalse(run.paused(), "a choice can always be made");
                }
                run.tick(new PlayerInput(buttons, b.centerX() + rng.range(-90, 90), b.centerY() + rng.range(-90, 90)));
                run.player().heal(4);
                run.drain(_ -> {});
                check(run, contract + tier + " seed " + seed + " tick " + t);
            }
            long hash = run.hash();
            run.command(new Command.Abandon());
            run.tick(PlayerInput.NONE);
            assertTrue(run.phase().ended(), "one can always leave");
            Map<String, Integer> bank = run.profile().bank();
            run.tick(PlayerInput.NONE);
            assertEquals(bank, run.profile().bank());
            return hash;
        }
    }

    private static void check(Expedition run, String when) {
        Body b = run.player().body();
        assertTrue(Float.isFinite(b.x + b.y + b.vx + b.vy + run.player().health() + run.player().fuel()), when);
        assertTrue(b.x >= 0 && b.x + b.w <= run.world().w && b.footY() <= run.world().h, when + ": out of the world at " + b.x + ", " + b.y);
        assertTrue(run.enemies().size() <= 80, when);
        run.profile().bank().forEach((id, n) -> assertTrue(n >= 0, when + ": owes " + id));
        run.bag().contents().forEach((id, n) -> assertTrue(n > 0, when + ": empty " + id));
        assertTrue(run.phase() != RunPhase.BRIEF, when);
        run.enemies().forEach(e -> assertTrue(Float.isFinite(e.body().x + e.body().y + e.health01()), when + " " + e.type()));
    }

    private static <T> T one(Registry<T> all, Rng rng) {
        return List.copyOf(all.all()).get(rng.below(all.size()));
    }

    private static Command anything(Run run, Rng rng) {
        String item = rng.chance(0.6f) ? one(Weapons.ALL, rng).id() : one(Tools.ALL, rng).id();
        Body b = run.player().body();
        return switch (rng.below(12)) {
            case 0 -> new Command.UpgradeBuilding(one(Buildings.ALL, rng).id());
            case 1 -> new Command.Craft(item);
            case 2 -> new Command.Equip(rng.below(3), rng.chance(0.1f) ? null : item);
            case 3 -> new Command.SelectWeapon(rng.below(2));
            case 4 -> new Command.SwapUtility();
            case 5, 6, 7 -> new Command.Build(one(StructureTypes.ALL, rng).id(),
                    (int) b.x + rng.between(-60, 60), (int) b.y + rng.between(-40, 40), rng.below(2));
            case 8 -> run.structures().isEmpty() ? new Command.Pause(true)
                    : new Command.Dismantle(run.structures().get(rng.below(run.structures().size())).id());
            case 9 -> new Command.FuelGate(run.gates().get(rng.below(run.gates().size())).id(), "res.coal");
            case 10 -> new Command.Teleport(run.gates().get(rng.below(run.gates().size())).id());
            default -> new Command.RerollCards();
        };
    }
}
