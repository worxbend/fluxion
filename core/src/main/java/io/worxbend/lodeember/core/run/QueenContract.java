package io.worxbend.lodeember.core.run;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.gen.Place;
import java.util.List;

/** {@code msn.queen}: the Mother Furnace has to die. She and her arena belong to the enemy workstream. */
final class QueenContract implements Contract {
    static final String BOSS = "boss.mother_furnace";

    private final Expedition run;
    private boolean complete;

    QueenContract(Expedition run) {
        this.run = run;
        run.events().on(GameEvent.EnemyKilled.class, k -> complete |= k.type().equals(BOSS));
    }

    @Override
    public void tick() {}

    @Override
    public boolean complete() {
        return complete;
    }

    @Override
    public String title() {
        return "Quench the Mother";
    }

    @Override
    public String task() {
        return boss() == null ? "Find the furnace in the depths" : "Quench her with water, then strike";
    }

    private EnemyView boss() {
        for (EnemyView e : run.enemies()) {
            if (e.type().equals(BOSS)) {
                return e;
            }
        }
        return null;
    }

    @Override
    public int done() {
        return complete ? 1 : 0;
    }

    @Override
    public int target() {
        return 1;
    }

    @Override
    public float progress01() {
        EnemyView boss = boss();
        return complete ? 1 : boss == null ? 0 : 1 - boss.health01();
    }

    @Override
    public void markers(List<Marker> out) {
        for (Place p : run.layout().places(Place.Type.BOSS_ARENA)) {
            out.add(new Marker("objective", p.x(), p.y()));
        }
    }
}
