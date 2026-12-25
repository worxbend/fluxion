package io.worxbend.lodeember.core.api;

/** @param x centre of the plinth @param y ground level @param crank01 cranking progress @param dead drowned by the tide */
public record GateView(String id, int x, int y, boolean found, boolean powered, float crank01, boolean dead) {}
