package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.cell.HeatZone;
import io.worxbend.lodeember.core.phys.Blast;
import io.worxbend.lodeember.core.phys.Terrain;
import io.worxbend.lodeember.core.util.Rng;

/**
 * What every core system gets in its constructor. Do not call other systems from a constructor: they may not exist yet.
 * The tick order is fixed in {@code core.run.Expedition} and described in engine.md 13.1.
 */
public interface RunContext extends RunView {
    /** Seconds per tick. */
    float DT = 1 / 60f;

    /** A new random stream for this purpose. Ask once, in the constructor, and keep it. */
    Rng rng(String stream);

    /** The buttons of this tick, for systems that react to held keys: cranking, recall, boarding. */
    PlayerInput input();

    EventBus events();

    /** Assist chosen before the run: factor on all damage to the player, 1 for none. */
    default float damageTaken() {
        return 1;
    }

    Terrain terrain();

    /** Queues an explosion; at most a few are carried out per tick. */
    void blast(Blast blast);

    /** Heats or chills cells in the next cell step only. Call again every tick to keep it up. */
    void heat(HeatZone zone);

    /** Everything that can be hit: player, enemies and structures behind one door. */
    TargetGroup targets();

    @Override
    Player player();

    Enemies swarm();

    @Override
    Director director();

    Structures builder();

    Loot loot();

    Gates gateNetwork();
}
