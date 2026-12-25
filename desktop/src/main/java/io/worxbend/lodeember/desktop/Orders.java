package io.worxbend.lodeember.desktop;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.JsonValue;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.core.api.Command;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;

/** Turns names from an order into key codes and commands. Mistakes become {@link IllegalArgumentException}s that say so. */
final class Orders {
    private Orders() {}

    /** A libGDX key name such as {@code D}, {@code Space} or {@code Escape}, or LMB, RMB, MMB. */
    static int code(String name) {
        return switch (name) {
            case "LMB" -> Bindings.mouse(Input.Buttons.LEFT);
            case "RMB" -> Bindings.mouse(Input.Buttons.RIGHT);
            case "MMB" -> Bindings.mouse(Input.Buttons.MIDDLE);
            default -> {
                int key = Input.Keys.valueOf(name);
                if (key < 0) {
                    throw new IllegalArgumentException("Unknown key: " + name);
                }
                yield key;
            }
        };
    }

    /** Builds a {@link Command} from its record name and values in order. */
    static Command command(String name, JsonValue args) {
        Class<?> type = Arrays.stream(Command.class.getPermittedSubclasses()).filter(c -> c.getSimpleName().equals(name))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown command: " + name + ". Known: "
                        + Arrays.stream(Command.class.getPermittedSubclasses()).map(Orders::describe).toList()));
        RecordComponent[] parts = type.getRecordComponents();
        int given = args == null ? 0 : args.size;
        if (given != parts.length) {
            throw new IllegalArgumentException(describe(type) + " got " + given + " values");
        }
        Class<?>[] types = new Class<?>[parts.length];
        Object[] values = new Object[parts.length];
        for (int i = 0; i < parts.length; i++) {
            types[i] = parts[i].getType();
            JsonValue v = args.get(i);
            values[i] = types[i] == int.class ? (Object) v.asInt() : types[i] == boolean.class ? v.asBoolean() : v.asString();
        }
        try {
            return (Command) type.getDeclaredConstructor(types).newInstance(values);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("Cannot make " + describe(type), e);
        }
    }

    private static String describe(Class<?> type) {
        return type.getSimpleName() + Arrays.stream(type.getRecordComponents())
                .map(c -> c.getType().getSimpleName() + " " + c.getName()).toList();
    }
}
