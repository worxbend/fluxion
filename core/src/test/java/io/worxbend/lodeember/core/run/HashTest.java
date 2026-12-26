package io.worxbend.lodeember.core.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The hash of a run sees what decides its future, and does not depend on the number of threads. */
class HashTest {
    /** Prints the hashes of a few scenes. The number of threads is fixed for a whole process, so each count needs its own. */
    static final class Probe {
        private Probe() {}

        public static void main(String[] args) {
            for (String name : List.of("boilers", "crucible", "finale")) {
                Scenario scene = Scenarios.all().get(name);
                try (Expedition run = scene.start(5)) {
                    for (int i = 0; i < 1500; i++) {
                        run.tick(scene.script().input(run.tick(), run));
                        if (i % 500 == 499) {
                            System.out.println(name + " " + i + " " + run.hash());
                        }
                    }
                }
            }
        }
    }

    private static String probe(int threads) throws IOException, InterruptedException {
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dlodeember.threads=" + threads, "-cp", System.getProperty("java.class.path"), Probe.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, p.waitFor(), out);
        assertEquals(9, out.lines().count(), out);
        return out;
    }

    @Test
    void oneThreadAndFourGiveTheSameRun() throws IOException, InterruptedException {
        assertEquals(probe(1), probe(4));
    }

    @Test
    void theHashSeesAnOfferNobodyTookYet() {
        try (Expedition a = RunRules.scenario("boilers"); Expedition b = RunRules.scenario("boilers")) {
            for (Expedition run : List.of(a, b)) {
                RunRules.idle(run, 2);
                Prop boiler = run.props().stream().filter(p -> p.type().equals("prop.boiler")).findFirst().orElseThrow();
                run.player().teleport(boiler.x(), boiler.y());
                run.loot().empty();
                run.loot().stow("res.iron", 9);
                RunRules.idle(run, 1);
            }
            assertEquals(a.hash(), b.hash());
            RunRules.hold(a, PlayerInput.INTERACT, 1);
            RunRules.idle(b, 1);
            assertEquals(a.bag().contents(), b.bag().contents());
            assertNotEquals(a.hash(), b.hash());
        }
    }

    @Test
    void theHashSeesThePlansOfTheDirector() {
        try (Expedition a = RunRules.scenario("finale"); Expedition b = RunRules.scenario("finale")) {
            RunRules.idle(a, 5);
            RunRules.idle(b, 5);
            assertEquals(a.hash(), b.hash());
            a.director().act(3, 1);
            assertNotEquals(a.hash(), b.hash());
        }
    }
}
