package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;

/** What menus have in common: a list of buttons laid out anew every tick, a way back, and a short rise when opened. */
abstract class UiScreen implements Screen {
    private static final float OPEN_TICKS = 6;

    protected final Services services;
    protected final Buttons buttons;
    /** Ticks since it was opened. */
    protected int age;
    private boolean laidOut;

    UiScreen(Services services) {
        this.services = services;
        buttons = new Buttons(services.audio());
    }

    /** Adds the buttons. Called every tick, with the size of the canvas. */
    abstract void layout(int w, int h);

    /** What is behind the panels; does not rise. */
    void backdrop(Canvas c) {}

    /** Panels and text, before the buttons. */
    abstract void paint(Canvas c);

    /** On top of the buttons. */
    void paintOver(Canvas c) {}

    /** Escape. */
    abstract void back();

    /** Anything besides buttons. Called after them, unless the screen was left. */
    void update(InputState in) {}

    /** Closes this screen and shows the one below. */
    void close() {
        services.audio().ui("sfx.ui_back");
        services.screens().pop();
    }

    @Override
    public void tick(InputState in) {
        age++;
        if (in.pressed(Action.PAUSE) && !takesAllKeys()) {
            back();
            return;
        }
        arrange();
        if (!takesAllKeys()) {
            buttons.tick(in);
        }
        if (services.screens().top() == this) {
            update(in);
        }
    }

    /** True while the next key means itself and not what it is bound to. */
    boolean takesAllKeys() {
        return false;
    }

    private void arrange() {
        buttons.begin();
        layout(services.canvas().w(), services.canvas().h());
        laidOut = true;
    }

    @Override
    public void draw(Canvas c) {
        if (!laidOut) {
            arrange();
        }
        backdrop(c);
        if (services.screens().top() != this) {
            // Below another menu only its backdrop shows: two lists of words over each other read as neither.
            return;
        }
        float open = services.settings().reduceMotion ? 1 : Math.min(1, (age + 1) / OPEN_TICKS);
        c.ease(open, Math.round((1 - open) * 4));
        paint(c);
        buttons.draw(c);
        paintOver(c);
    }
}
