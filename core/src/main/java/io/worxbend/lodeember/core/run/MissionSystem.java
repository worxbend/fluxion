package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Resources;

/** Placeholder: shows the ore quota but never completes. To be written by the progression workstream. */
final class MissionSystem implements MissionView {
    private final RunContext ctx;

    MissionSystem(RunContext ctx) {
        this.ctx = ctx;
    }

    void tick() {}

    @Override
    public String title() {
        return ContractTypes.ALL.get(ctx.spec().contractId()).name() + ": "
                + Resources.ALL.get(ctx.spec().resourceId()).name();
    }

    @Override
    public String task() {
        return "Hold " + target() + " " + Resources.ALL.get(ctx.spec().resourceId()).name().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public int done() {
        return ctx.loot().bag().count(ctx.spec().resourceId());
    }

    @Override
    public int target() {
        return ctx.spec().target();
    }
}
