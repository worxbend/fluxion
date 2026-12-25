package io.worxbend.lodeember.core.player;

import io.worxbend.lodeember.core.api.Unlock;

/** @param reach px from the player's centre */
public record ToolDef(String id, String name, String about, int reach, Unlock unlock) {}
