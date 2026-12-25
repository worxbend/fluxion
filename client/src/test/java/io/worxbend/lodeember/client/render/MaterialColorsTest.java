package io.worxbend.lodeember.client.render;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.worxbend.lodeember.core.cell.Materials;
import org.junit.jupiter.api.Test;

class MaterialColorsTest {
    @Test
    void everyMaterialHasAColour() {
        MaterialColors colors = new MaterialColors();
        for (int m = 0; m < Materials.count(); m++) {
            assertTrue(colors.covers(m), Materials.id(m));
        }
    }
}
