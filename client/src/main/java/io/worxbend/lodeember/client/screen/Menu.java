package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import java.util.List;

/** A column of choices for keyboard and mouse. */
final class Menu {
    private static final int ROW = 14;

    record Item(String text, Runnable action) {}

    private final int x;
    private final int y;
    private final List<Item> items;
    private int focus;
    private float lastX = -1;
    private float lastY = -1;

    Menu(int x, int y, List<Item> items) {
        this.x = x;
        this.y = y;
        this.items = items;
    }

    void tick(InputState in) {
        if (in.pressed(Action.MENU_DOWN)) {
            focus = (focus + 1) % items.size();
        }
        if (in.pressed(Action.MENU_UP)) {
            focus = (focus + items.size() - 1) % items.size();
        }
        int over = Math.floorDiv(Math.round(in.mouseY()) - y + 3, ROW);
        boolean inside = over >= 0 && over < items.size() && in.mouseX() >= x - 6 && in.mouseX() < x + 130;
        // The mouse takes the focus only when it moves, or it would fight the keyboard.
        if (inside && (in.mouseX() != lastX || in.mouseY() != lastY)) {
            focus = over;
        }
        lastX = in.mouseX();
        lastY = in.mouseY();
        if (in.pressed(Action.CONFIRM) || inside && in.clicked()) {
            items.get(focus).action().run();
        }
    }

    void draw(Canvas c) {
        for (int i = 0; i < items.size(); i++) {
            boolean on = i == focus;
            int top = y + i * ROW - (on ? 1 : 0);
            if (on) {
                c.fill(x - 5, top - 3, PixelFont.width(items.get(i).text()) + 10, 13, Palette.INK[1], 0.84f);
                c.frame(x - 5, top - 3, PixelFont.width(items.get(i).text()) + 10, 13, Palette.EMBER[5]);
            }
            c.label(items.get(i).text(), x, top, on ? Palette.BONE[5] : Palette.BONE[3]);
        }
    }
}
