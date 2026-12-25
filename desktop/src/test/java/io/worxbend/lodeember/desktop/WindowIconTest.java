package io.worxbend.lodeember.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WindowIconTest {
    @Test
    void theIconFileIsAPictureWithClearCorners(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("icon.png");
        WindowIcon.write(file.toString());
        BufferedImage p = ImageIO.read(file.toFile());
        assertEquals(256, p.getWidth());
        assertEquals(256, p.getHeight());
        assertEquals(0, p.getRGB(0, 0) >>> 24);
        assertEquals(255, p.getRGB(140, 130) >>> 24);
    }

    @Test
    void crashesAreExplainedInPlainWords() {
        assertTrue(CrashNote.advice(new RuntimeException("Couldn't create window")).contains("graphics driver"));
        assertTrue(CrashNote.advice(new IllegalStateException("x")).contains("is saved"));
    }
}
