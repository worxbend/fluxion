package io.worxbend.lodeember.core.api;

/**
 * An object that is neither structure nor enemy: base building, gate, chest, shrine, boiler, crucible, glow cap, vault
 * pad, Ascender.
 *
 * @param type for example {@code poi.cache}, {@code prop.boiler}, {@code prop.vault_pad}, {@code prop.gate}, {@code bld.forge}
 * @param ref what it stands for, such as the gate id; may be null
 * @param x centre @param y ground level
 * @param state short word for drawing: idle, open, work, broken
 * @param value01 fill or progress
 * @param prompt what E does here, or null
 */
public record Prop(int id, String type, String ref, int x, int y, int w, int h, String state, float value01, String prompt) {}
