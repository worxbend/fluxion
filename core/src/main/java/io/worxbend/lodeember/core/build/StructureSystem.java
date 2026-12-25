package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Damage;
import io.worxbend.lodeember.core.api.Placement;
import io.worxbend.lodeember.core.api.RunContext;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.api.Structures;
import io.worxbend.lodeember.core.api.Team;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;
import java.util.List;

/** Placeholder: refuses to build anything. To be written by the player workstream. */
public final class StructureSystem implements Structures {
    public StructureSystem(RunContext ctx) {}

    @Override
    public void tick() {}

    @Override
    public Placement plan(String type, int x, int y, int rotation) {
        StructureDef def = StructureTypes.ALL.get(type);
        return new Placement(x, y, def.w(), def.h(), def.cost(), "msg.not_ready");
    }

    @Override
    public String build(String type, int x, int y, int rotation) {
        return plan(type, x, y, rotation).refusal();
    }

    @Override
    public void dismantle(int id) {}

    @Override
    public List<StructureView> all() {
        return List.of();
    }

    @Override
    public int sweep(Team attacker, float x0, float y0, float x1, float y1, float radius, Terrain.Hit out) {
        return NONE;
    }

    @Override
    public void damage(int target, Damage damage) {}

    @Override
    public void blast(Blast blast) {}
}
