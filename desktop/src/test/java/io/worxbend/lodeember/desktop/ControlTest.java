package io.worxbend.lodeember.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.util.List;
import org.junit.jupiter.api.Test;

class ControlTest {
    private static JsonValue json(String s) {
        return new JsonReader().parse(s);
    }

    @Test
    void writesJsonThatReadsBack() {
        JsonValue v = json(Json.write(Inspector.map("a \"b\"\n", List.of(1, 2.5f, true), "n", Float.NaN, "none", null,
                "card", new io.worxbend.lodeember.core.api.Card("up.x", 2))));
        assertEquals(2.5f, v.get("a \"b\"\n").getFloat(1));
        assertEquals("NaN", v.getString("n"));
        assertTrue(v.get("none").isNull());
        assertEquals(2, v.get("card").getInt("rank"));
    }

    @Test
    void buildsCommandsByName() {
        assertEquals(new Command.Equip(1, "wpn.x"), Orders.command("Equip", json("[1, \"wpn.x\"]")));
        assertEquals(new Command.Pause(true), Orders.command("Pause", json("[true]")));
        assertEquals(new Command.RerollCards(), Orders.command("RerollCards", null));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> Orders.command("Fly", null)).getMessage().contains("Equip"));
        assertThrows(IllegalArgumentException.class, () -> Orders.command("Equip", json("[1]")));
    }

    @Test
    void knowsKeysAndButtons() {
        assertEquals(-1, Orders.code("LMB"));
        assertTrue(Orders.code("D") > 0);
        assertThrows(IllegalArgumentException.class, () -> Orders.code("Banana"));
    }

    @Test
    void describesARunAndFindsProblems() {
        try (Run run = Scenarios.all().get("sandbox").start(1)) {
            for (int i = 0; i < 30; i++) {
                run.tick(PlayerInput.NONE);
            }
            assertEquals(List.of(), Inspector.problems(run));
            List<String> map = Inspector.map(run, 40, 20, 8);
            assertEquals(20, map.size());
            assertEquals('P', map.get(10).charAt(20));
            assertTrue(String.join("", map).contains("#"), "the ground");
            assertEquals(run.tick(), json(Json.write(Inspector.state(run))).getLong("tick"));
            run.player().body().x = Float.NaN;
            assertEquals(1, Inspector.problems(run).size());
        }
    }
}
