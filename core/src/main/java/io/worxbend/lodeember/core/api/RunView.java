package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.gen.Layout;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.phys.Debris;
import java.util.List;
import java.util.Map;

/** Read access to a running expedition, for drawing, sound and the interface. Read between ticks, on the same thread. */
public interface RunView {
    RunSpec spec();

    /** Ticks since the start. Use this for animation, never the clock. */
    long tick();

    RunPhase phase();

    /** True in menus, level-up choice and base panels. */
    boolean paused();

    CellWorld world();

    Layout layout();

    PlayerView player();

    List<? extends EnemyView> enemies();

    Projectiles projectiles();

    Debris debris();

    List<StructureView> structures();

    /** The ghost of build mode: see {@link Structures#plan}. */
    Placement plan(String structureId, int x, int y, int rotation);

    List<Nugget> nuggets();

    List<GateView> gates();

    /** Is the next gate free, as the first of a first expedition is? Any {@link Command.FuelGate} wakes it then. */
    default boolean gateGift() {
        return false;
    }

    List<Prop> props();

    /** The prop E acts on right now, or null. The client opens a panel for {@code bld.*} and the map for a gate. */
    Prop focus();

    /** Spots for the map and the compass. */
    default List<Marker> markers() {
        return List.of();
    }

    /** What the player is holding or waiting for right now, or null. */
    default Channel channel() {
        return null;
    }

    /** Seconds until the emergency recall works again, 0 when ready. */
    default float recallWait() {
        return 0;
    }

    MissionView mission();

    DirectorView director();

    BagView bag();

    Stats stats();

    /** In-run level, from 1. */
    int level();

    /** Progress to the next level, 0 to 1. */
    float xp01();

    /** Cards to choose from; empty when no choice is open. */
    List<Card> offer();

    /** Did the open hand come without a level, for example from a chest? */
    default boolean offerFree() {
        return false;
    }

    int rerollsLeft();

    /** Kills in a row, 0 when the last one is too long ago. */
    default int chain() {
        return 0;
    }

    /** What is left of the time for the next kill of the chain, 1 to 0. */
    default float chainLeft01() {
        return 0;
    }

    /** What is banked, built and unlocked right now, purchases of this run included. */
    Profile profile();

    /** y of the lava front, or {@link Integer#MAX_VALUE} before the tide. */
    int tideY();

    /** Seconds left on the Ascender during the siege, else 0. */
    float siegeLeft();

    /** Which shift after the siege is running, from 1, or 0. While it runs {@link #siegeLeft} is what is left of it. */
    default int shift() {
        return 0;
    }

    /** What the sealed mission crate holds, by resource; empty while there is none. Safe at the base, lost by leaving from elsewhere. */
    default Map<String, Integer> crate() {
        return Map.of();
    }

    /** Assist chosen before the run: factor on all damage to the player, 1 for none. */
    default float damageTaken() {
        return 1;
    }

    /** What the guild would like besides the contract; at most three. */
    default List<CommissionView> commissions() {
        return List.of();
    }

    /** What the career of the player is measured by, with this run in it. */
    default List<FeatView> feats() {
        return List.of();
    }

    /**
     * Numbers of this run: {@code chain}, {@code veins}, {@code shifts}, {@code cells}, {@code kills}, {@code home} and
     * {@code tasks}. One that beat an older record also has {@code best.} and its name, with that record.
     */
    default Map<String, Integer> marks() {
        return Map.of();
    }

    /** Short tasks of the moment, at most two; one that is done stays for a second. */
    default List<CommissionView> tasks() {
        return List.of();
    }

    RunSummary summary();

    /** Hash of everything that decides the future of the run. */
    long hash();
}
