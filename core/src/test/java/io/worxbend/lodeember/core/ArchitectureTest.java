package io.worxbend.lodeember.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Core stays headless and repeatable. */
class ArchitectureTest {
    private static final Pattern FORBIDDEN = Pattern.compile(
            "com\\.badlogic|java\\.awt|java\\.util\\.Random|Math\\.random|currentTimeMillis|[^t]Math\\.(sin|cos|atan2|hypot)\\(");

    @Test
    void coreAvoidsWhatBreaksReplaysOrNeedsAScreen() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            List<String> bad = files.filter(f -> f.toString().endsWith(".java")).filter(f -> {
                try {
                    return FORBIDDEN.matcher(Files.readString(f)).find();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }).map(Path::toString).toList();
            assertEquals(List.of(), bad);
        }
    }
}
