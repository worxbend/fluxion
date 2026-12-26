package io.worxbend.lodeember.client.input;

import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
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

    /** Replaces both codes. */
    public void bind(Action action, int... newCodes) {
        codes.put(action, newCodes.clone());
    }

    public int[] codes(Action action) {
        return codes.get(action);
    }

    /**
     * Puts a code into the first or second place of an action. A code the action has already moves there.
     *
     * @param slot 0 or 1
     */
    public void set(Action action, int slot, int code) {
        int[] old = codes.get(action);
        int other = old.length > 1 - slot ? old[1 - slot] : code;
        if (other == code) {
            bind(action, code);
        } else {
            bind(action, slot == 0 ? new int[] {code, other} : new int[] {other, code});
        }
    }

    /** Empties a place. The last code of an action stays: an action nobody can trigger helps nobody. */
    public boolean clear(Action action, int slot) {
        int[] old = codes.get(action);
        if (old.length < 2) {
            return false;
        }
        bind(action, old[1 - slot]);
        return true;
    }

    /** The other actions of the same kind, game or menu, that this action shares a code with. */
    public List<Action> conflicts(Action action) {
        List<Action> found = new ArrayList<>();
        for (Action other : Action.values()) {
            if (other != action && other.menu == action.menu && shares(action, other)) {
                found.add(other);
            }
        }
        return found;
    }

    /** The other actions of the same kind that a code already triggers. */
    public List<Action> others(Action action, int code) {
        List<Action> found = new ArrayList<>();
        for (Action other : Action.values()) {
            if (other != action && other.menu == action.menu && Arrays.stream(codes.get(other)).anyMatch(c -> c == code)) {
                found.add(other);
            }
        }
        return found;
    }

    /** False if a swap would leave the other action without any key. */
    public boolean canSwap(Action action, int slot, Action other) {
        return slot < codes.get(action).length || codes.get(other).length > 1;
    }

    /** Takes a code away from another action, which gets what was in the place before, if anything. */
    public void swap(Action action, int slot, int code, Action other) {
        if (!canSwap(action, slot, other)) {
            return;
        }
        int[] mine = codes.get(action);
        int[] theirs = codes.get(other);
        int at = theirs[0] == code ? 0 : 1;
        if (slot < mine.length && mine[slot] != code) {
            set(other, at, mine[slot]);
        } else {
            clear(other, at);
        }
        set(action, slot, code);
    }

    private boolean shares(Action a, Action b) {
        for (int x : codes.get(a)) {
            for (int y : codes.get(b)) {
                if (x == y) {
                    return true;
                }
            }
        }
        return false;
    }

    /** As a new player finds them. */
    public void reset() {
        Bindings fresh = new Bindings();
        codes.putAll(fresh.codes);
    }

    /** What to show on a key cap, short. */
    public static String name(int code) {
        return switch (code) {
            case Keys.ESCAPE -> "Esc";
            case Keys.SHIFT_LEFT -> "Shift";
            case Keys.SHIFT_RIGHT -> "R Shift";
            case Keys.CONTROL_LEFT -> "Ctrl";
            case Keys.CONTROL_RIGHT -> "R Ctrl";
            case Keys.ALT_LEFT -> "Alt";
            case Keys.ALT_RIGHT -> "R Alt";
            case Keys.BACKSPACE -> "Backspace";
            case -1 -> "LMB";
            case -2 -> "RMB";
            case -3 -> "MMB";
            default -> code < 0 ? "Mouse " + -code : Keys.toString(code) == null ? "Key " + code : Keys.toString(code);
        };
    }

    /** Text for the settings file. Mouse buttons are {@code Mouse1} and so on. */
    static String write(int code) {
        return code < 0 ? "Mouse" + -code : Keys.toString(code);
    }

    /** @return {@link Keys#UNKNOWN} for text that names nothing */
    public static int read(String text) {
        if (text.matches("Mouse[1-9]")) {
            return -(text.charAt(5) - '0');
        }
        int code = Keys.valueOf(text);
        return code < 0 ? Keys.UNKNOWN : code;
    }

    /** Names of the codes of every action, for saving. */
    public Map<String, List<String>> toNames() {
        Map<String, List<String>> out = new LinkedHashMap<>();
        codes.forEach((action, list) -> out.put(action.name(), Arrays.stream(list).mapToObj(Bindings::write).toList()));
        return out;
    }

    /** Takes over what makes sense; actions that are missing or damaged keep what they have. */
    public void fromNames(Map<String, List<String>> names) {
        for (Action action : Action.values()) {
            int[] list = names.getOrDefault(action.name(), List.of()).stream().mapToInt(Bindings::read)
                    .filter(c -> c != Keys.UNKNOWN).distinct().limit(2).toArray();
            if (list.length > 0) {
                bind(action, list);
            }
        }
    }
}
