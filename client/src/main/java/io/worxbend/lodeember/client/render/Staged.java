package io.worxbend.lodeember.client.render;

import io.worxbend.lodeember.core.api.EnemyView;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.phys.Body;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Things added to the picture of a run, not to the run: for the scenarios of {@link RenderScenarios}, which show looks
 * that a normal run reaches only after long play. Other runs pass through untouched.
 */
final class Staged {
    private static final Map<RunView, Staged> ALL = new WeakHashMap<>();

    /** Answers that replace those of the run and of its player, by method name. */
    private final Map<String, Supplier<?>> run = new HashMap<>();
    private final Map<String, Supplier<?>> player = new HashMap<>();
    private final Map<Long, List<GameEvent>> events = new HashMap<>();
    private final List<EnemyView> enemies = new ArrayList<>();
    private Consumer<Long> everyTick = _ -> {};
    private RunView view;
    private long last = -1;

    private Staged() {}

    /** Begins staging a run, in the setup of a scenario. */
    static Staged begin(RunView real) {
        Staged s = new Staged();
        PlayerView p = proxy(PlayerView.class, real.player(), s.player);
        s.run.put("player", () -> p);
        s.view = proxy(RunView.class, real, s.run);
        ALL.put(real, s);
        return s;
    }

    static RunView of(RunView real) {
        Staged s = ALL.get(real);
        return s == null ? real : s.view;
    }

    /** Fires what the scene has planned for this tick. */
    static void cues(RunView real, Effects effects) {
        Staged s = ALL.get(real);
        if (s != null && real.tick() != s.last) {
            s.last = real.tick();
            s.everyTick.accept(s.last);
            s.events.getOrDefault(s.last, List.of()).forEach(effects::event);
        }
    }

    Staged with(String question, Supplier<?> answer) {
        run.put(question, answer);
        return this;
    }

    Staged player(String question, Supplier<?> answer) {
        player.put(question, answer);
        return this;
    }

    Staged at(long tick, GameEvent event) {
        events.computeIfAbsent(tick, _ -> new ArrayList<>()).add(event);
        return this;
    }

    Staged each(Consumer<Long> action) {
        everyTick = action;
        return this;
    }

    /** An enemy that stands still in one animation. */
    Staged enemy(String type, String anim, int variant, int x, int footY, boolean left, int upX, int upY, int status) {
        Body b = new Body(12, 8);
        if (type.equals("enm.lodeback")) {
            b = new Body(22, 14);
        } else if (type.equals("enm.rimeback")) {
            b = new Body(18, 20);
        }
        b.placeFeet(x, footY);
        if (upX != 0) {
            // Pressed against a wall, the box stays upright.
            b.x = upX > 0 ? x : x - b.w;
        }
        enemies.add(new Dummy(1000 + enemies.size(), type, b, status, anim, variant, left, upX, upY, view));
        run.put("enemies", () -> enemies);
        return this;
    }

    private record Dummy(int id, String type, Body body, int status, String anim, int variant, boolean facingLeft, int upX,
            int upY, RunView run) implements EnemyView {
        @Override
        public float health01() {
            return 1;
        }

        @Override
        public int animTick() {
            return (int) run.tick();
        }
    }

    private static <T> T proxy(Class<T> type, T real, Map<String, Supplier<?>> answers) {
        InvocationHandler handler = (_, method, args) -> {
            Supplier<?> answer = answers.get(method.getName());
            if (answer != null) {
                return answer.get();
            }
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        };
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
    }
}
