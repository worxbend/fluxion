package io.worxbend.lodeember.client.input;

import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import java.util.EnumMap;
import java.util.Map;

/** Which codes trigger which action, up to two each. A mouse button is stored as a negative code. */
public final class Bindings {
    private final Map<Action, int[]> codes = new EnumMap<>(Action.class);

    public Bindings() {
        bind(Action.LEFT, Keys.A);
        bind(Action.RIGHT, Keys.D);
        bind(Action.JUMP, Keys.SPACE);
        bind(Action.DOWN, Keys.S);
        bind(Action.FIRE, mouse(Buttons.LEFT));
        bind(Action.DRILL, mouse(Buttons.RIGHT));
        bind(Action.UTILITY, Keys.F);
        bind(Action.SWAP_UTILITY, Keys.G);
        bind(Action.RELOAD, Keys.R);
        bind(Action.INTERACT, Keys.E);
        bind(Action.RECALL, Keys.H);
        bind(Action.WEAPON_1, Keys.NUM_1);
        bind(Action.WEAPON_2, Keys.NUM_2);
        bind(Action.NEXT_WEAPON, Keys.Q);
        bind(Action.BUILD, Keys.B);
        bind(Action.ROTATE, Keys.T);
        bind(Action.MAP, Keys.TAB);
        bind(Action.PAUSE, Keys.ESCAPE);
        bind(Action.MENU_UP, Keys.UP, Keys.W);
        bind(Action.MENU_DOWN, Keys.DOWN, Keys.S);
        bind(Action.MENU_LEFT, Keys.LEFT, Keys.A);
        bind(Action.MENU_RIGHT, Keys.RIGHT, Keys.D);
        bind(Action.CONFIRM, Keys.ENTER, Keys.SPACE);
        bind(Action.REROLL, Keys.R);
    }

    public static int mouse(int button) {
        return -1 - button;
    }

    public void bind(Action action, int... newCodes) {
        codes.put(action, newCodes);
    }

    public int[] codes(Action action) {
        return codes.get(action);
    }
}
