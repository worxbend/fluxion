package io.worxbend.lodeember.core.meta;

/** @param minTier lowest contract tier that offers it, 1 to 4 */
public record ContractDef(String id, String name, String about, int minTier, int maxTier) {}
