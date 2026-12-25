package io.worxbend.lodeember.core.api;

import java.util.Map;

/** Carried loot, in units. */
public interface BagView {
    int count(String resourceId);

    /** Resource id to units, richest first. */
    Map<String, Integer> contents();

    /** Space taken; heavy ores count more. */
    int used();

    int capacity();
}
