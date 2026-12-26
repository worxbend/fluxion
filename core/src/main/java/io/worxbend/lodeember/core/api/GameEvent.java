package io.worxbend.lodeember.core.api;

import io.worxbend.lodeember.core.cell.CellEvents;

/**
 * Something that happened in a tick. Core systems subscribe through {@link EventBus#on}; the client drains the same
 * events for sound and effects. A one-shot sound or effect nobody has to react to is a {@link Cue}, not a new type.
 */
public sealed interface GameEvent {
    /**
     * Plays a sound ({@code sfx.*} from art-audio.md 10.3) or starts an effect ({@code vfx.*}). Unknown ids are ignored,
     * so any system may emit new ones without touching this file.
     */
    record Cue(String id, float x, float y, float strength) implements GameEvent {}

    /** Cells removed by a drill or tool this tick, for dust and chips. */
    record Dug(int mat, int cells, float x, float y) implements GameEvent {}

    record Exploded(int x, int y, int radius) implements GameEvent {}

    /** A reaction reported by the cell simulation. */
    record Reaction(CellEvents.Type type, int x, int y, int mat) implements GameEvent {}

    /** An attack that is a line and not a shot: arc bolts ({@code vfx.arc}), cryo and flame streams, the boss's cone. */
    record Beam(String id, float x0, float y0, float x1, float y1) implements GameEvent {}

    record EnemyHurt(int enemyId, float amount, float x, float y) implements GameEvent {}

    /** @param cost director price, which is also the glimmer paid */
    record EnemyKilled(String type, int cost, float x, float y) implements GameEvent {}

    /**
     * Hits at once; damage from materials and effects added up by cause and reported at most twice a second, and always
     * before {@link PlayerDied}. The amounts add up to the health and shield lost.
     *
     * @param by what did it: an enemy type ({@code enm.*}, {@code boss.*}), {@code str.*}, a material ({@code mat.lava};
     *     {@code mat.water} for drowning), {@code self} for the player's own blasts, shots and arcs, {@code fx.burning}
     *     for burning on, {@code cave_in} for what falls from above; null if nobody knows
     * @param x where it came from, or NaN if it has no direction, as burning and choking
     */
    record PlayerHurt(float amount, Damage.Kind kind, String by, float x, float y) implements GameEvent {
        public PlayerHurt(float amount, Damage.Kind kind) {
            this(amount, kind, null, Float.NaN, Float.NaN);
        }
    }

    record PlayerDied() implements GameEvent {}

    record PickedUp(String resourceId, int units, float x, float y) implements GameEvent {}

    /** Carried loot reached the Vault. */
    record Banked(int units) implements GameEvent {}

    record LevelUp(int level) implements GameEvent {}

    /** A building level, recipe or card was obtained. */
    record Acquired(String id, int level) implements GameEvent {}

    record GateFound(String gateId) implements GameEvent {}

    record GatePowered(String gateId) implements GameEvent {}

    record Teleported(String gateId) implements GameEvent {}

    record StructureBuilt(int id, String type, int x, int y) implements GameEvent {}

    /** Destroyed or dismantled. For {@code str.relay_gate} this also closes the gate. */
    record StructureLost(int id, String type, int x, int y) implements GameEvent {}

    record PhaseChanged(RunPhase from, RunPhase to) implements GameEvent {}

    /** The director changed beat, for the horn and the music. */
    record BeatChanged(DirectorView.Beat beat) implements GameEvent {}

    /** One line for the player, by id: {@code msg.bag_full}, {@code msg.wake_warning}. */
    record Notice(String id) implements GameEvent {}
}
