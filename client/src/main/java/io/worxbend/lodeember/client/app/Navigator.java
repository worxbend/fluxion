package io.worxbend.lodeember.client.app;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.GameEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The stack of open screens. */
public final class Navigator {
    private final List<Screen> stack = new ArrayList<>();
    private boolean changed;
    private Consumer<GameEvent> listener = _ -> {};

    /** Passes on every event of a run, for tools. Screens that drain a run call {@link #report}. */
    public void listen(Consumer<GameEvent> newListener) {
        listener = newListener;
    }

    public void report(GameEvent event) {
        listener.accept(event);
    }

    /** From the bottom to the top. */
    public List<Screen> open() {
        return List.copyOf(stack);
    }

    public void push(Screen screen) {
        stack.add(screen);
        changed = true;
    }

    /** Closes the top screen. */
    public void pop() {
        stack.removeLast().dispose();
        changed = true;
    }

    /** Closes everything and opens this. */
    public void show(Screen screen) {
        closeAll();
        push(screen);
    }

    public Screen top() {
        return stack.getLast();
    }

    public void tick(InputState in) {
        top().tick(in);
        if (changed) {
            // The key that opened or closed a screen belongs to the old one.
            in.spend();
            changed = false;
        }
    }

    public void draw(Canvas canvas) {
        int first = stack.size() - 1;
        while (first > 0 && stack.get(first).overlay()) {
            first--;
        }
        List<Screen> visible = List.copyOf(stack.subList(first, stack.size()));
        visible.forEach(Screen::prepare);
        canvas.begin();
        for (Screen s : visible) {
            s.draw(canvas);
            canvas.ease(1, 0);
        }
        canvas.end();
    }

    public void closeAll() {
        while (!stack.isEmpty()) {
            pop();
        }
    }
}
