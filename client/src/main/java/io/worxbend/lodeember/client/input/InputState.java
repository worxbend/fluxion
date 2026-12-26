package io.worxbend.lodeember.client.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.utils.IntIntMap;
import com.badlogic.gdx.utils.IntSet;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.core.api.PlayerInput;

/**
 * Keys and mouse as screens see them during a tick. A press between two ticks is never lost: it stays "pressed" until
 * one tick has seen it.
 */
public final class InputState extends InputAdapter {
    private final Bindings bindings;
    private final IntSet held = new IntSet();
    private final IntSet pressed = new IntSet();
    /** Keys that a capture lets go again after some ticks. */
    private final IntIntMap injected = new IntIntMap();
    private float mouseX = Canvas.W / 2f;
    private float mouseY = Canvas.H / 2f;
    private int wheel;
    /** Held codes that count as released until they really are: what closed a menu must not fire a gun. */
    private final IntSet spent = new IntSet();
    private Settings settings = new Settings();
    private boolean drillOn;
    private boolean jetOn;
    private boolean fireOn;
    /** The code pressed last since the last tick, or 0. */
    private int fresh;

    public InputState(Bindings bindings) {
        this.bindings = bindings;
    }

    /** Where to look up whether fire, drill and jetpack are held or toggled. */
    public void obey(Settings newSettings) {
        settings = newSettings;
    }

    /** Reads the pointer; call once per frame. */
    public void poll(Canvas canvas) {
        mouseX = canvas.fromWindowX(Gdx.input.getX());
        mouseY = canvas.fromWindowY(Gdx.input.getY());
    }

    /** Forgets presses once a tick has seen them. */
    public void endTick() {
        pressed.clear();
        fresh = 0;
        wheel = 0;
        for (IntIntMap.Entry e : injected) {
            if (e.value <= 1) {
                held.remove(e.key);
                spent.remove(e.key);
            }
        }
        IntIntMap next = new IntIntMap();
        for (IntIntMap.Entry e : new IntIntMap.Entries(injected)) {
            if (e.value > 1) {
                next.put(e.key, e.value - 1);
            }
        }
        injected.clear();
        injected.putAll(next);
    }

    /** Presses a key for some ticks without a keyboard, for captures. */
    public void inject(int code, int ticks) {
        down(code);
        injected.put(code, ticks);
    }

    /** Holds a key or lets it go without a keyboard, until told otherwise. */
    public void hold(int code, boolean on) {
        if (on && !held.contains(code)) {
            down(code);
        } else if (!on && held.contains(code)) {
            up(code);
        }
    }

    /** Puts the pointer somewhere without a mouse, in interface px. Lasts until the next {@link #poll}. */
    public void point(float x, float y) {
        mouseX = x;
        mouseY = y;
    }

    /** Turns the wheel without a mouse. */
    public void turn(int notches) {
        wheel += notches;
    }

    public boolean held(Action action) {
        for (int code : bindings.codes(action)) {
            if (held.contains(code) && !spent.contains(code)) {
                return true;
            }
        }
        return false;
    }

    public boolean pressed(Action action) {
        return any(pressed, action) || fallback(action);
    }

    /** Arrows, Enter and Escape work in menus whatever is bound, so that nobody can lock themselves out. */
    private boolean fallback(Action action) {
        return switch (action) {
            case MENU_UP -> pressed.contains(Keys.UP);
            case MENU_DOWN -> pressed.contains(Keys.DOWN);
            case MENU_LEFT -> pressed.contains(Keys.LEFT);
            case MENU_RIGHT -> pressed.contains(Keys.RIGHT);
            case CONFIRM -> pressed.contains(Keys.ENTER) || pressed.contains(Keys.NUMPAD_ENTER);
            case PAUSE -> pressed.contains(Keys.ESCAPE);
            default -> false;
        };
    }

    /** A key by its code, whatever it is bound to. */
    public boolean pressedKey(int code) {
        return pressed.contains(code);
    }

    /** The key or button pressed last since the last tick, for binding it to something, or 0. */
    public int fresh() {
        return fresh;
    }

    /** The number key pressed, 1 to 9, or 0. */
    public int digit() {
        for (int n = 1; n <= 9; n++) {
            if (pressed.contains(Keys.NUM_0 + n) || pressed.contains(Keys.NUMPAD_0 + n)) {
                return n;
            }
        }
        return 0;
    }

    /** Everything that is down now, except for walking, counts as up until it is pressed again. For when screens change. */
    public void spend() {
        pressed.clear();
        spent.addAll(held);
        for (Action walk : new Action[] {Action.LEFT, Action.RIGHT}) {
            for (int code : bindings.codes(walk)) {
                spent.remove(code);
            }
        }
        fresh = 0;
        wheel = 0;
        drillOn = false;
        fireOn = false;
    }

    private boolean any(IntSet set, Action action) {
        for (int code : bindings.codes(action)) {
            if (set.contains(code)) {
                return true;
            }
        }
        return false;
    }

    /** Interface px. */
    public float mouseX() {
        return mouseX;
    }

    public float mouseY() {
        return mouseY;
    }

    /** Wheel notches since the last tick, down is positive. */
    public int wheel() {
        return wheel;
    }

    public boolean clicked() {
        return pressed.contains(Bindings.mouse(Buttons.LEFT));
    }

    public boolean mouseHeld() {
        int left = Bindings.mouse(Buttons.LEFT);
        return held.contains(left) && !spent.contains(left);
    }

    /** The tick's input for the simulation, with everything held rather than toggled. */
    public PlayerInput toPlayer(float aimX, float aimY) {
        return toPlayer(aimX, aimY, true, true);
    }

    /**
     * @param standing true with firm ground under the feet, which ends a toggled flight
     * @param armed false while the hands build: fire and drill do nothing, and a toggle neither turns on nor stays on
     */
    public PlayerInput toPlayer(float aimX, float aimY, boolean standing, boolean armed) {
        drillOn = armed && settings.drill == Settings.Press.TOGGLE && drillOn != pressed(Action.DRILL);
        fireOn = armed && settings.fire == Settings.Press.TOGGLE && fireOn != pressed(Action.FIRE);
        boolean jumped = pressed(Action.JUMP);
        jetOn = settings.jetpack == Settings.Press.TOGGLE && (jumped ? !jetOn : jetOn && !standing);
        int b = 0;
        b |= held(Action.LEFT) ? PlayerInput.LEFT : 0;
        b |= held(Action.RIGHT) ? PlayerInput.RIGHT : 0;
        b |= held(Action.JUMP) || jumped || jetOn ? PlayerInput.JUMP : 0;
        b |= held(Action.DOWN) ? PlayerInput.DOWN : 0;
        b |= armed && (held(Action.FIRE) || pressed(Action.FIRE) || fireOn) ? PlayerInput.FIRE : 0;
        b |= armed && (held(Action.DRILL) || drillOn) ? PlayerInput.DRILL : 0;
        b |= held(Action.UTILITY) || pressed(Action.UTILITY) ? PlayerInput.UTILITY : 0;
        b |= held(Action.INTERACT) || pressed(Action.INTERACT) ? PlayerInput.INTERACT : 0;
        b |= pressed(Action.RELOAD) ? PlayerInput.RELOAD : 0;
        b |= held(Action.RECALL) ? PlayerInput.RECALL : 0;
        return new PlayerInput(b, aimX, aimY);
    }

    private void down(int code) {
        held.add(code);
        spent.remove(code);
        pressed.add(code);
        fresh = code;
    }

    private void up(int code) {
        held.remove(code);
        spent.remove(code);
    }

    @Override
    public boolean keyDown(int keycode) {
        down(keycode);
        return true;
    }

    @Override
    public boolean keyUp(int keycode) {
        up(keycode);
        return true;
    }

    @Override
    public boolean touchDown(int x, int y, int pointer, int button) {
        down(Bindings.mouse(button));
        return true;
    }

    @Override
    public boolean touchUp(int x, int y, int pointer, int button) {
        up(Bindings.mouse(button));
        return true;
    }

    @Override
    public boolean scrolled(float dx, float dy) {
        wheel += Math.round(dy);
        return true;
    }

    /** Lets go of everything, for when the window loses focus. */
    public void releaseAll() {
        held.clear();
        spent.clear();
        pressed.clear();
        drillOn = false;
        fireOn = false;
        jetOn = false;
        injected.clear();
    }
}
