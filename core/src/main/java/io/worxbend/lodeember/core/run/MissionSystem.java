package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.Channel;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.SideJob;
import java.util.ArrayList;
import java.util.List;

/** Runs the contract, warns before it wakes the Deep, and says what to do next. */
final class MissionSystem implements MissionView {
    private static final float WARN_AT = 0.8f;

    private final Expedition run;
    private final Contract contract;
    private boolean warned;

    MissionSystem(Expedition run) {
        this.run = run;
        RunSpec spec = run.spec();
        contract = switch (spec.contractId()) {
            case "msn.haul" -> new HaulContract(run);
            case "msn.crucible" -> new CrucibleContract(run);
            case "msn.boilers" -> new BoilersContract(run);
            case "msn.queen" -> new QueenContract(run);
            default -> throw new IllegalArgumentException("Unknown contract: " + spec.contractId());
        };
        run.events().on(GameEvent.EnemyKilled.class, k -> {
            if (k.type().equals(QueenContract.BOSS)) {
                run.bank().commit(run.profile().withHazard(3));
            }
        });
    }

    void tick() {
        if (contract.complete()) {
            return;
        }
        contract.tick();
        if (!warned && !contract.complete() && contract.progress01() >= WARN_AT) {
            warned = true;
            run.notice("msg.wake_warning");
            run.events().cue("sfx.collapse", run.player().body().centerX(), run.player().body().centerY());
        }
    }

    Contract contract() {
        return contract;
    }

    Channel channel() {
        return contract.channel();
    }

    List<Marker> markers() {
        List<Marker> out = new ArrayList<>();
        out.add(new Marker("home", run.layout().baseX() + Base.ASCENDER, run.layout().groundY()));
        if (!contract.complete()) {
            contract.markers(out);
        }
        return out;
    }

    @Override
    public String title() {
        return contract.title();
    }

    @Override
    public String task() {
        RunPhase phase = run.phase();
        if (phase == RunPhase.SURGE) {
            return run.atBase() ? "Start the Ascender" : "Outrun the tide to the Ascender";
        }
        if (phase == RunPhase.SIEGE) {
            return !run.atBase() ? "Back to the base" : run.siegeLeft() > 0 ? "Hold the base" : "Board the Ascender";
        }
        return contract.task();
    }

    @Override
    public int sideDone() {
        SideJob side = SideJob.of(run.spec());
        return side == null ? 0 : Math.min(side.units(), run.loot().count(side.resourceId()) + run.bank().broughtHome(side.resourceId()));
    }

    @Override
    public int done() {
        return contract.done();
    }

    @Override
    public int target() {
        return contract.target();
    }

    @Override
    public float progress01() {
        return contract.complete() ? 1 : contract.progress01();
    }
}
