package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Gates;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.gen.Place;
import java.util.ArrayList;
import java.util.List;

/** Placeholder: lists the gates; none can be powered yet. To be written by the progression workstream. */
final class GateSystem implements Gates {
    private final List<GateView> gates = new ArrayList<>();

    GateSystem(RunContext ctx) {
        gates.add(new GateView("gate.base", ctx.layout().baseX() - 120, ctx.layout().groundY(), true, true, 1, false));
        for (Place p : ctx.layout().places(Place.Type.GATE)) {
            gates.add(new GateView(p.ref(), p.x(), p.y(), false, false, 0, false));
        }
    }

    @Override
    public void tick() {}

    @Override
    public void addRelay(int x, int y) {}

    @Override
    public List<GateView> all() {
        return List.copyOf(gates);
    }
}
