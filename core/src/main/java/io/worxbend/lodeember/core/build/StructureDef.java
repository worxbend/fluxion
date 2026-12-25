package io.worxbend.lodeember.core.build;

import io.worxbend.lodeember.core.api.Cost;

/** @param limit how many may stand at once @param draftingLevel Drafting Hall level that unlocks it, 0 = from the start */
public record StructureDef(String id, String name, String about, Cost cost, int w, int h, int health, int limit,
        int draftingLevel) {}
