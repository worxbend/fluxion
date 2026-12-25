package io.worxbend.lodeember.client.app;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.InputState;
import java.util.ArrayList;
import java.util.List;

/** The stack of open screens. */
public final class Navigator {
    private final List<Screen> stack = new ArrayList<>();
    private boolean changed;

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
