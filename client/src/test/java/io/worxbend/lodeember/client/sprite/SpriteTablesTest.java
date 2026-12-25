package io.worxbend.lodeember.client.sprite;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;

class SpriteTablesTest {
    @Test
    void everyGridParses() {
        SpriteTables.GRIDS.forEach((id, grid) -> assertDoesNotThrow(() -> GridSprite.of(id, grid)));
    }
}
