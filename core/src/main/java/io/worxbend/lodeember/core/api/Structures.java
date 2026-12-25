package io.worxbend.lodeember.core.api;

import java.util.List;

/** Things built during a run with the fabricator, plus the rampart turrets. */
public interface Structures extends TargetGroup {
    void tick();

    /** Where it would go if asked for here (left and top edge), snapped, and whether that is allowed. Changes nothing. */
    Placement plan(String type, int x, int y, int rotation);

    /** Places what {@link #plan} says and pays. Returns the refusal, or null when built. */
    String build(String type, int x, int y, int rotation);

    /** Removes it and refunds half. */
    void dismantle(int id);

    List<StructureView> all();
}
