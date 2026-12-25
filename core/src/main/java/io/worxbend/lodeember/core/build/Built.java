package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.phys.Body;
import io.worxbend.lodeember.core.phys.Yield;
import java.util.BitSet;

/** One standing structure. Plain state; the rules are in {@link StructureSystem} and {@link Machines}. */
final class Built {
    static final int BUILD_TICKS = 8;
    /** Rows of metal under a relay gate; the rest of it is open so that the player can step in. */
    static final int PLINTH = 2;

    final int id;
    final StructureDef def;
    final int rotation;
    /** Its box. Stays put, except for a turret whose wall falls. */
    final Body box;
    /** What was paid, for the refund. */
    final Cost paid;
    /** Cells of the box it has filled, row by row. */
    final BitSet cells = new BitSet();
    /** Damage taken. Kept instead of health, so that a level-up helps structures that already stand. */
    float wounds;
    int age;
    String state = "build";
    float aim;
    float cooldown;
    /** Turret: id of the enemy in its sights. Rig: how far its search has come. */
    int target;
    float carry;
    /** Seconds a smelter still burns. */
    float fuel;
    /** What a bore rig holds. */
    final Yield store;
    int stored;

    Built(int id, StructureDef def, int rotation, int x, int y, int w, int h, Cost paid) {
        this.id = id;
        this.def = def;
        this.rotation = rotation;
        this.paid = paid;
        box = new Body(w, h);
        box.x = x;
        box.y = y;
        store = def.id().equals("str.bore_rig") ? new Yield() : null;
        fuel = def.id().equals("str.smelter") ? Machines.SMELTER_SECONDS : 0;
    }

    int x() {
        return (int) box.x;
    }

    int y() {
        return (int) box.y;
    }

    int mat() {
        return mat(def);
    }

    static int mat(StructureDef def) {
        return def.id().equals("str.platform") ? Mat.PLATFORM : Mat.BUILT_METAL;
    }

    /** Whether the structure is solid in this row of its box. */
    static boolean solidRow(StructureDef def, int row, int h) {
        return !def.id().equals("str.relay_gate") || row >= h - PLINTH;
    }

    StructureView view(float maxHealth) {
        float value = store != null ? Math.min(1, stored / (float) Machines.RIG_CELLS) : fuel / Machines.SMELTER_SECONDS;
        return new StructureView(id, def.id(), x(), y(), rotation, Math.clamp(1 - wounds / maxHealth, 0, 1),
                age < BUILD_TICKS ? "build" : state, aim, value);
    }
}
