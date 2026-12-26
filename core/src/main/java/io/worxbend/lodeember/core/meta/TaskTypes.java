package io.worxbend.lodeember.core.meta;

import io.worxbend.lodeember.core.util.Registry;

/** Short tasks that come up during an expedition: game-design.md section 20. */
public final class TaskTypes {
    /**
     * @param text with %d for how many
     * @param targets by tier of the contract, 1 to 4
     * @param fight still makes sense once the Deep is awake
     */
    public record TaskType(String id, String text, int[] targets, boolean fight) {
        public int target(int tier) {
            return targets[tier - 1];
        }

        public String text(int tier) {
            return text.replace("%d", Integer.toString(target(tier)));
        }
    }

    public static final Registry<TaskType> ALL = new Registry<>("task", TaskType::id);

    /** At a time, and in one expedition. */
    public static final int AT_ONCE = 2;
    public static final int MOST = 6;

    static {
        add("task.ore", "Mine %d ore", false, 30, 35, 40, 45);
        add("task.coal", "Mine %d coal", false, 10, 10, 10, 10);
        add("task.kills", "Kill %d", true, 10, 14, 18, 22);
        add("task.depth", "Go %d m deeper", false, 100, 100, 100, 100);
        add("task.blast", "Blow something up", false, 1, 1, 1, 1);
        add("task.cache", "Open a cache", false, 1, 1, 1, 1);
        add("task.vein", "Clear a vein", false, 1, 1, 1, 1);
        add("task.unhurt", "Fight %d s unhurt", true, 30, 30, 30, 30);
    }

    private TaskTypes() {}

    private static void add(String id, String text, boolean fight, int... targets) {
        ALL.add(new TaskType(id, text, targets, fight));
    }

    /** Glimmer for one that is done. */
    public static int pay(int tier) {
        return 3 + tier;
    }
}
