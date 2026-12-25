package io.worxbend.lodeember.core.api;

import java.util.List;

/** Things built during a run with the fabricator, plus the rampart turrets. */
public interface Structures extends TargetGroup {
    void tick();

    /** Null if it fits and can be paid, else a reason id such as {@code msg.no_room}. For the ghost, and before placing. */
    String refusal(String type, int x, int y, int rotation);

    /** Places and pays. Returns the refusal, or null when built. */
    String build(String type, int x, int y, int rotation);

    /** Removes it and refunds half. */
    void dismantle(int id);

    List<StructureView> all();
}
