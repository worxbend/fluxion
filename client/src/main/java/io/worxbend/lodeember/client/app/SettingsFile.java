package io.worxbend.lodeember.client.app;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import io.worxbend.lodeember.client.input.Bindings;
import java.io.IOException;
import java.io.StringWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code settings.json}, next to the profile but on its own, so a damaged profile never costs anyone their key
 * bindings. Whatever cannot be read keeps its default: bad settings must never stop the game from starting.
 */
public final class SettingsFile {
    private static final int VERSION = 1;

    private final Path file;

    /** @param file null keeps nothing, for captures and tests */
    public SettingsFile(Path file) {
        this.file = file;
    }

    /** Under {@code $XDG_DATA_HOME/lode-and-ember}. */
    public static SettingsFile standard() {
        String data = System.getenv("XDG_DATA_HOME");
        // The XDG rules say to ignore a path that is not absolute.
        Path base = data != null && Path.of(data).isAbsolute() ? Path.of(data)
                : Path.of(System.getProperty("user.home"), ".local", "share");
        return new SettingsFile(base.resolve("lode-and-ember").resolve("settings.json"));
    }

    /** False if there was nothing usable. */
    public boolean load(Settings settings, Bindings bindings) {
        if (file == null || !Files.isRegularFile(file)) {
            return false;
        }
        try {
            read(Files.readString(file), settings, bindings);
            return true;
        } catch (IOException | RuntimeException e) {
            System.err.println("Settings ignored, " + file + ": " + e.getMessage());
            return false;
        }
    }

    public void save(Settings settings, Bindings bindings) {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, write(settings, bindings), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("Settings not saved, " + file + ": " + e.getMessage());
        }
    }

    static String write(Settings settings, Bindings bindings) throws IOException {
        StringWriter text = new StringWriter();
        try (JsonWriter json = new JsonWriter(text)) {
            json.setOutputType(JsonWriter.OutputType.json);
            json.object().set("format", "lode-ember-settings").set("version", VERSION);
            json.object("settings");
            for (Field f : fields()) {
                Object value = get(f, settings);
                json.set(f.getName(), value instanceof Enum<?> e ? e.name() : value);
            }
            json.pop().object("bindings");
            for (Map.Entry<String, List<String>> e : bindings.toNames().entrySet()) {
                json.array(e.getKey());
                for (String name : e.getValue()) {
                    json.value(name);
                }
                json.pop();
            }
            json.pop().pop();
        }
        return text.toString();
    }

    static void read(String text, Settings settings, Bindings bindings) {
        JsonValue root = new JsonReader().parse(text);
        JsonValue values = root == null ? null : root.get("settings");
        for (Field f : fields()) {
            JsonValue v = values == null ? null : values.get(f.getName());
            if (v != null) {
                set(f, settings, v);
            }
        }
        JsonValue keys = root == null ? null : root.get("bindings");
        if (keys != null) {
            Map<String, List<String>> names = new LinkedHashMap<>();
            for (JsonValue action : keys) {
                names.put(action.name, action.isArray() ? List.of(action.asStringArray()) : List.of());
            }
            bindings.fromNames(names);
        }
    }

    private static List<Field> fields() {
        List<Field> out = new ArrayList<>();
        for (Field f : Settings.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers())) {
                out.add(f);
            }
        }
        return out;
    }

    private static Object get(Field f, Settings from) {
        try {
            return f.get(from);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Values of the wrong kind or out of range are skipped. */
    private static void set(Field f, Settings into, JsonValue v) {
        try {
            if (f.getType() == boolean.class && v.isBoolean()) {
                f.setBoolean(into, v.asBoolean());
            } else if (f.getType() == float.class && v.isNumber() && v.asFloat() >= 0 && v.asFloat() <= 1) {
                f.setFloat(into, v.asFloat());
            } else if (f.getType() == int.class && v.isNumber() && v.asInt() >= 0 && v.asInt() < 5) {
                f.setInt(into, v.asInt());
            } else if (f.getType() == Settings.Press.class && v.isString()) {
                for (Settings.Press p : Settings.Press.values()) {
                    if (p.name().equals(v.asString())) {
                        f.set(into, p);
                    }
                }
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
