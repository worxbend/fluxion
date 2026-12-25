package io.worxbend.lodeember.desktop;

import java.lang.reflect.RecordComponent;
import java.util.Locale;
import java.util.Map;

/** Writes maps, lists, records and plain values as JSON on one line. */
final class Json {
    private Json() {}

    static String write(Object value) {
        StringBuilder out = new StringBuilder();
        append(out, value);
        return out.toString();
    }

    private static void append(StringBuilder out, Object value) {
        switch (value) {
            case null -> out.append("null");
            case Boolean b -> out.append(b);
            // A broken number is what a tester looks for, and JSON has no word for it.
            case Float f when !Float.isFinite(f) -> quote(out, f.toString());
            case Double d when !Double.isFinite(d) -> quote(out, d.toString());
            case Float f -> out.append(String.format(Locale.ROOT, "%.2f", f));
            case Double d -> out.append(String.format(Locale.ROOT, "%.3f", d));
            case Number n -> out.append(n);
            case Map<?, ?> map -> {
                char next = '{';
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    out.append(next);
                    quote(out, String.valueOf(e.getKey()));
                    out.append(':');
                    append(out, e.getValue());
                    next = ',';
                }
                out.append(map.isEmpty() ? "{}" : "}");
            }
            case Iterable<?> list -> {
                out.append('[');
                String next = "";
                for (Object o : list) {
                    out.append(next);
                    append(out, o);
                    next = ",";
                }
                out.append(']');
            }
            case Record r -> append(out, fields(r));
            default -> quote(out, value.toString());
        }
    }

    static Map<String, Object> fields(Record r) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (RecordComponent c : r.getClass().getRecordComponents()) {
            try {
                out.put(c.getName(), c.getAccessor().invoke(r));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return out;
    }

    private static void quote(StringBuilder out, String s) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < ' ') {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        out.append('"');
    }
}
