package io.worxbend.lodeember.client.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.utils.IntIntMap;
import com.badlogic.gdx.utils.IntSet;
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

    public InputState(Bindings bindings) {
        this.bindings = bindings;
    }

    /** Reads the pointer; call once per frame. */
    public void poll(Canvas canvas) {
        mouseX = canvas.fromWindowX(Gdx.input.getX());
        mouseY = canvas.fromWindowY(Gdx.input.getY());
    }

    /** Forgets presses once a tick has seen them. */
    public void endTick() {
        pressed.clear();
        wheel = 0;
        for (IntIntMap.Entry e : injected) {
            if (e.value <= 1) {
                held.remove(e.key);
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

    /** Puts the pointer somewhere without a mouse, in canvas px. Lasts until the next {@link #poll}. */
    public void point(float x, float y) {
        mouseX = x;
        mouseY = y;
    }

    /** Turns the wheel without a mouse. */
    public void turn(int notches) {
        wheel += notches;
    }

    public boolean held(Action action) {
        return any(held, action);
    }

    public boolean pressed(Action action) {
        return any(pressed, action);
    }

    private boolean any(IntSet set, Action action) {
        for (int code : bindings.codes(action)) {
            if (set.contains(code)) {
                return true;
            }
        }
        return false;
    }

    /** Canvas px. */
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
        return pressed.contains(Bindings.mouse(com.badlogic.gdx.Input.Buttons.LEFT));
    }

    /** The tick's input for the simulation. */
    public PlayerInput toPlayer(float aimX, float aimY) {
        int b = 0;
        b |= held(Action.LEFT) ? PlayerInput.LEFT : 0;
        b |= held(Action.RIGHT) ? PlayerInput.RIGHT : 0;
        b |= held(Action.JUMP) || pressed(Action.JUMP) ? PlayerInput.JUMP : 0;
        b |= held(Action.DOWN) ? PlayerInput.DOWN : 0;
        b |= held(Action.FIRE) || pressed(Action.FIRE) ? PlayerInput.FIRE : 0;
        b |= held(Action.DRILL) ? PlayerInput.DRILL : 0;
        b |= held(Action.UTILITY) || pressed(Action.UTILITY) ? PlayerInput.UTILITY : 0;
        b |= held(Action.INTERACT) || pressed(Action.INTERACT) ? PlayerInput.INTERACT : 0;
        b |= pressed(Action.RELOAD) ? PlayerInput.RELOAD : 0;
        b |= held(Action.RECALL) ? PlayerInput.RECALL : 0;
        return new PlayerInput(b, aimX, aimY);
    }

    private void down(int code) {
        held.add(code);
        pressed.add(code);
    }

    @Override
    public boolean keyDown(int keycode) {
        down(keycode);
        return true;
    }

    @Override
    public boolean keyUp(int keycode) {
        held.remove(keycode);
        return true;
    }

    @Override
    public boolean touchDown(int x, int y, int pointer, int button) {
        down(Bindings.mouse(button));
        return true;
    }

    @Override
    public boolean touchUp(int x, int y, int pointer, int button) {
        held.remove(Bindings.mouse(button));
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
        pressed.clear();
        injected.clear();
    }
}
