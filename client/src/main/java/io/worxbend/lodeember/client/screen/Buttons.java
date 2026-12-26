package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.audio.AudioOut;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * Everything on a screen that can be chosen, for keyboard and mouse alike. A screen lists its buttons again every tick
 * with {@link #begin} and {@code add}, so they always fit the present size of the canvas; the focus stays with the id.
 *
 * <p>Buttons added after {@link #scroll} live in a window that scrolls: their y counts from the top of the content.
 */
final class Buttons {
    /** Draws one button. The rectangle is where it is on screen now, lifted by 1 px while it has the focus. */
    interface Painter {
        void draw(Canvas c, float x, float y, boolean focused);
    }

    /** Takes a click or drag inside a button. */
    interface Pointer {
        /**
         * @param x from the left edge of the button; while dragging it may lie outside
         * @param first true for the click, false while the button is still held
         * @return on the click: false if there is nothing at this place, so that the button acts as usual
         */
        boolean at(float x, boolean first);
    }

    static final class Button {
        final String id;
        final int x;
        final int y;
        final int w;
        final int h;
        final Runnable action;
        Painter painter;
        boolean enabled = true;
        boolean scrolls;
        boolean framed = true;
        /** Only there to be seen: part of the scrolling content, never the focus. */
        boolean passive;
        /** Ticks to hold before it acts, 0 for at once. */
        int hold;
        /** Left and right on this button change a value instead of moving on. */
        IntConsumer adjust;
        /** Where on the button the mouse is matters. */
        Pointer pointer;

        private Button(String id, int x, int y, int w, int h, Runnable action) {
            this.id = id;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
        }

        Button paint(Painter p) {
            painter = p;
            return this;
        }

        Button enabled(boolean on) {
            enabled = on;
            return this;
        }

        Button hold(int ticks) {
            hold = ticks;
            return this;
        }

        Button adjust(IntConsumer change) {
            adjust = change;
            return this;
        }

        Button pointer(Pointer p) {
            pointer = p;
            return this;
        }

        /** No focus frame: the painter shows the focus itself. */
        Button plain() {
            framed = false;
            return this;
        }
    }

    private static final int WHEEL = 22;

    private final AudioOut audio;
    private List<Button> all = new ArrayList<>();
    private List<Button> before = List.of();
    private String focus;
    private float lastX = Float.NaN;
    private float lastY = Float.NaN;
    private int held;
    private boolean acted;
    private boolean scrolling;
    /** The button a drag began on, or null. */
    private String dragged;
    private int viewX;
    private int viewY;
    private int viewW;
    private int viewH;
    private int content;
    private int offset;

    Buttons(AudioOut audio) {
        this.audio = audio;
    }

    void begin() {
        before = all;
        all = new ArrayList<>();
        scrolling = false;
        content = 0;
    }

    Button add(String id, int x, int y, int w, int h, Runnable action) {
        Button b = new Button(id, x, y, w, h, action);
        b.scrolls = scrolling;
        if (scrolling) {
            content = Math.max(content, y + h + 2);
        }
        all.add(b);
        return b;
    }

    /** Content that scrolls along but cannot be chosen. */
    void note(int x, int y, int w, int h, Painter painter) {
        Button b = add("", x, y, w, h, () -> { }).paint(painter);
        b.passive = true;
    }

    /** A line of text to choose, as wide as the text. Returns the button. */
    Button text(String id, String text, int x, int y, Runnable action) {
        Button b = add(id, x - 5, y - 3, PixelFont.width(text) + 10, 13, action);
        return b.plain().paint((c, bx, by, on) -> {
            if (on) {
                c.fill(bx, by, b.w, b.h, Palette.INK[1], 0.84f);
                c.frame(bx, by, b.w, b.h, Palette.EMBER[5]);
            }
            c.label(text, bx + 5, by + 3, !b.enabled ? Palette.BONE[2] : on ? Palette.BONE[5] : Palette.BONE[3]);
        });
    }

    /** Like {@link #text}, for the one thing most people came for. */
    Button primary(String id, String text, int x, int y, Runnable action) {
        Button b = add(id, x - 6, y - 4, PixelFont.width(text) + 12, 15, action);
        return b.plain().paint((c, bx, by, on) -> {
            c.fill(bx - 1, by - 1, b.w + 2, b.h + 2, on ? Palette.EMBER[5] : Palette.INK[0], 1);
            c.fill(bx, by, b.w, b.h, on ? Palette.EMBER[2] : Palette.BRASS[1], 1);
            c.fill(bx, by, b.w, 1, on ? Palette.EMBER[4] : Palette.BRASS[3], 1);
            c.text(text, bx + 6, by + 4, Palette.BONE[5]);
        });
    }

    /** Buttons from here on are inside this window. @param extra content without buttons, in px from the top */
    void scroll(int x, int y, int w, int h, int extra) {
        scrolling = true;
        viewX = x;
        viewY = y;
        viewW = w;
        viewH = h;
        content = extra;
    }

    /** Back to buttons that stay put. */
    void still() {
        scrolling = false;
    }

    /** How far the content is scrolled. */
    int offset() {
        return offset;
    }

    void toTop() {
        offset = 0;
    }

    void focus(String id) {
        focus = id;
    }

    String focus() {
        return focus;
    }

    boolean has(String id) {
        return find(id) != null;
    }

    private Button find(String id) {
        for (Button b : all) {
            if (!b.passive && b.id.equals(id)) {
                return b;
            }
        }
        return null;
    }

    private int top(Button b) {
        return b.scrolls ? viewY + b.y - offset : b.y;
    }

    private boolean over(Button b, float mx, float my) {
        boolean inside = mx >= b.x && mx < b.x + b.w && my >= top(b) && my < top(b) + b.h;
        return inside && (!b.scrolls || my >= viewY && my < viewY + viewH);
    }

    /** Moves the focus and acts. Call after all buttons are added. */
    void tick(InputState in) {
        List<Button> active = active(all);
        if (active.isEmpty()) {
            return;
        }
        if (find(focus) == null) {
            // The one that had it is gone; its neighbour in the list is the best guess.
            List<Button> old = active(before);
            int at = 0;
            for (int i = 0; i < old.size(); i++) {
                at = old.get(i).id.equals(focus) ? i : at;
            }
            focus = active.get(Math.min(at, active.size() - 1)).id;
        }
        String was = focus;
        if (viewH > 0 && in.wheel() != 0) {
            offset += in.wheel() * WHEEL;
            lastX = Float.NaN;
        }
        offset = Math.clamp(offset, 0, Math.max(0, content - viewH));
        float mx = in.mouseX();
        float my = in.mouseY();
        // The mouse takes the focus only when it moves, or it would fight the keyboard.
        boolean moved = mx != lastX || my != lastY;
        boolean first = Float.isNaN(lastX) && in.wheel() == 0;
        lastX = mx;
        lastY = my;
        Button hover = null;
        for (Button b : all) {
            if (!b.passive && over(b, mx, my)) {
                hover = b;
            }
        }
        if (hover != null && moved && !first) {
            focus = hover.id;
        }
        if (drag(in)) {
            return;
        }
        Button now = find(focus);
        int side = (in.pressed(Action.MENU_RIGHT) ? 1 : 0) - (in.pressed(Action.MENU_LEFT) ? 1 : 0);
        int down = (in.pressed(Action.MENU_DOWN) ? 1 : 0) - (in.pressed(Action.MENU_UP) ? 1 : 0);
        if (side != 0 && now.adjust != null) {
            now.adjust.accept(side);
            audio.ui("sfx.ui_move");
        } else if (side != 0 || down != 0) {
            Button next = neighbour(now, side, down);
            focus = next.id;
            show(next);
        }
        if (!focus.equals(was)) {
            audio.ui("sfx.ui_move");
            held = 0;
            acted = false;
        }
        act(in, hover);
    }

    /** A drag goes on until the button is let go, wherever the mouse is. True while it does. */
    private boolean drag(InputState in) {
        Button b = dragged == null ? null : find(dragged);
        if (b == null || b.pointer == null || !in.mouseHeld()) {
            dragged = null;
            return false;
        }
        focus = dragged;
        b.pointer.at(in.mouseX() - b.x, false);
        return true;
    }

    private void act(InputState in, Button hover) {
        Button now = find(focus);
        boolean mouse = hover != null && hover == now;
        if (now.hold == 0) {
            if (mouse && in.clicked() && now.enabled && now.pointer != null && now.pointer.at(in.mouseX() - now.x, true)) {
                dragged = now.id;
            } else if (in.pressed(Action.CONFIRM) || mouse && in.clicked()) {
                fire(now);
            }
            return;
        }
        boolean down = in.held(Action.CONFIRM) || in.held(Action.INTERACT) || mouse && in.mouseHeld();
        held = down && !acted ? held + 1 : 0;
        acted &= down;
        if (down && !acted && !now.enabled) {
            acted = true;
            audio.ui("sfx.ui_deny");
        } else if (held >= now.hold) {
            acted = true;
            held = 0;
            now.action.run();
        }
    }

    private void fire(Button b) {
        audio.ui(b.enabled ? "sfx.ui_ok" : "sfx.ui_deny");
        if (b.enabled) {
            b.action.run();
        }
    }

    /** Runs a button as if it had been chosen. */
    void press(String id) {
        Button b = find(id);
        if (b != null) {
            focus = id;
            fire(b);
        }
    }

    /** How long the button with the focus has been held, 0 to 1. */
    float held01() {
        Button b = find(focus);
        return b == null || b.hold == 0 ? 0 : held / (float) b.hold;
    }

    /** The nearest button in a direction; around the corner, the first in the row or column again. */
    private Button neighbour(Button from, int side, int down) {
        Button best = null;
        Button wrapped = null;
        float bestCost = Float.MAX_VALUE;
        float wrappedCost = Float.MAX_VALUE;
        float fx = from.x + from.w / 2f;
        float fy = top(from) + from.h / 2f;
        for (Button b : all) {
            if (b == from || b.passive) {
                continue;
            }
            float dx = b.x + b.w / 2f - fx;
            float dy = top(b) + b.h / 2f - fy;
            // Columns are often as wide as a hand: what overlaps counts as straight ahead.
            float ahead = side != 0 ? dx * side : dy * down;
            float aside = side != 0 ? gap(top(b), b.h, top(from), from.h) : gap(b.x, b.w, from.x, from.w);
            float cost = Math.abs(ahead) + aside * 4 + (side != 0 ? Math.abs(dy) : Math.abs(dx)) * 0.1f;
            if (ahead > 1 && cost < bestCost) {
                best = b;
                bestCost = cost;
            }
            if (aside == 0 && ahead < wrappedCost && ahead < 0) {
                wrapped = b;
                wrappedCost = ahead;
            }
        }
        return best != null ? best : wrapped != null ? wrapped : from;
    }

    private static float gap(float a, float lengthA, float b, float lengthB) {
        return Math.max(0, Math.max(a - (b + lengthB), b - (a + lengthA)));
    }

    /** Scrolls so that a button can be seen, and with the first and last one also what is above and below them. */
    private void show(Button b) {
        if (!b.scrolls) {
            return;
        }
        int least = Math.max(0, b.y + b.h + 2 - viewH);
        int most = Math.max(0, b.y - 2);
        List<Button> column = active(all).stream().filter(o -> o.scrolls).toList();
        if (column.stream().noneMatch(o -> o.y < b.y)) {
            most = 0;
            least = Math.min(least, 0);
        } else if (column.stream().noneMatch(o -> o.y > b.y)) {
            least = Math.min(most, Math.max(0, content - viewH));
        }
        offset = Math.clamp(offset, Math.min(least, most), most);
    }

    private static List<Button> active(List<Button> from) {
        return from.stream().filter(b -> !b.passive).toList();
    }

    void draw(Canvas c) {
        for (Button b : all) {
            if (!b.scrolls) {
                draw(c, b);
            }
        }
        if (all.stream().noneMatch(b -> b.scrolls)) {
            return;
        }
        c.clip(viewX - 2, viewY, viewW + 4, viewH);
        for (Button b : all) {
            if (b.scrolls && top(b) + b.h > viewY && top(b) < viewY + viewH) {
                draw(c, b);
            }
        }
        c.unclip();
        scrollbar(c);
    }

    private void scrollbar(Canvas c) {
        if (content > viewH) {
            float share = viewH / (float) content;
            c.fill(viewX + viewW + 3, viewY, 2, viewH, Palette.INK[2], 1);
            c.fill(viewX + viewW + 3, viewY + offset * share, 2, viewH * share, Palette.BRASS[3], 1);
        }
    }

    private void draw(Canvas c, Button b) {
        boolean on = !b.passive && b.id.equals(focus);
        int y = top(b) - (on ? 1 : 0);
        if (b.painter != null) {
            b.painter.draw(c, b.x, y, on);
        }
        if (on && b.framed) {
            c.focus(b.x, y, b.w, b.h);
        }
    }
}
