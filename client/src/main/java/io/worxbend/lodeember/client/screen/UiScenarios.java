package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSummary;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.util.Registry;
import java.util.Map;

/** One scenario per screen, and the way to open a screen by name. Owned by the interface workstream. */
public final class UiScenarios {
    private UiScenarios() {}

    public static void register(Registry<Scenario> all) {
        for (String screen : new String[] {"title", "contracts", "summary"}) {
            all.add(Scenario.named(screen, "The " + screen + " screen").withScreen(screen));
        }
    }

    /** @param scenario supplies profile and spec; null for a normal start */
    public static Screen open(String screen, Services services, Scenario scenario, long seed) {
        return switch (screen) {
            case "title" -> new TitleScreen(services);
            case "contracts" -> new ContractsScreen(services, scenario.profile());
            case "summary" -> new SummaryScreen(services, RunPhase.FAILED, scenario.spec().withSeed(seed),
                    new RunSummary(Map.of("DRILLED", 42, "BLASTED", 9), 5, 30, 17, Cost.FREE, 0));
            default -> throw new IllegalArgumentException("Unknown screen: " + screen);
        };
    }
}
