package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.scenario.Arena;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Helpers for the tests of this package. */
final class RunRules {
    /** Enough of everything for every purchase. */
    static final Profile RICH = Profile.fresh(1).withBank(Map.of("res.iron", 9000, "res.coal", 9000, "res.gold", 9000,
            "res.blastspar", 9000, "res.rimeglass", 9000, "res.ember", 9000, "res.heartstone", 9));

    private RunRules() {}

    /** An empty hall with a contract that is not in the way. */
    static Expedition arena(Profile profile) {
        return Scenario.named("test", "").withWorld(new Arena()).withProfile(profile).withSpec(RunSpec.first(1)).start(1);
    }

    static Expedition scenario(String name) {
        return Scenarios.all().get(name).start(1);
    }

    /** The quota is filled at the base, on the first expedition or a later one. */
    static Expedition finale(boolean first) {
        Scenario scene = Scenarios.all().get("finale");
        RunSpec s = scene.spec();
        return scene.withSpec(new RunSpec(s.seed(), s.contractId(), s.tier(), s.resourceId(), s.target(), s.hazard(), first)).start(1);
    }

    static void idle(Expedition run, int ticks) {
        hold(run, 0, ticks);
    }

    static void hold(Expedition run, int buttons, int ticks) {
        for (int i = 0; i < ticks; i++) {
            run.tick(new PlayerInput(buttons, run.player().body().centerX() + 60, run.player().body().centerY()));
        }
    }

    static List<GameEvent> events(Expedition run) {
        List<GameEvent> events = new ArrayList<>();
        run.drain(events::add);
        return events;
    }

    /** What the feats earned in this run paid of a resource. */
    static int feats(Expedition run, String resource) {
        return run.feats().stream().filter(FeatView::fresh).mapToInt(v -> v.paid().units().getOrDefault(resource, 0)).sum();
    }

    static boolean noticed(Expedition run, String id) {
        return events(run).contains(new GameEvent.Notice(id));
    }

    /** Offset from the centre of the base. */
    static void stand(Expedition run, int offset) {
        run.player().teleport(run.layout().baseX() + offset, run.layout().groundY());
    }
}
