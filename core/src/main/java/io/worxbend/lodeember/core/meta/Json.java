package io.worxbend.lodeember.core.meta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Just enough JSON for save files: objects as sorted maps, arrays, strings, whole numbers, booleans and null. Written
 * without spaces and with sorted keys, so the same data is always the same text.
 */
final class Json {
    private static final int MAX_DEPTH = 32;

    /** The text is not JSON, or JSON this reader does not take. */
    static final class BadJson extends Exception {
        private static final long serialVersionUID = 1;

        BadJson(String message) {
            super(message);
        }
    }

    private final String text;
    private int at;

    private Json(String text) {
        this.text = text;
    }

    static Object parse(String text) throws BadJson {
        Json j = new Json(text);
        Object value = j.value(0);
        j.blanks();
        if (j.at < text.length()) {
            throw j.bad("text after the end");
        }
        return value;
    }

    static String write(Object value) {
        StringBuilder out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        switch (value) {
            case null -> out.append("null");
            case String s -> quote(s, out);
            case Boolean b -> out.append(b);
            case Number n -> out.append(n.longValue());
            case Map<?, ?> map -> {
                out.append('{');
                Map<String, Object> sorted = new TreeMap<>();
                map.forEach((k, v) -> sorted.put((String) k, v));
                String gap = "";
                for (Map.Entry<String, Object> e : sorted.entrySet()) {
                    out.append(gap);
                    quote(e.getKey(), out);
                    out.append(':');
                    write(e.getValue(), out);
                    gap = ",";
                }
                out.append('}');
            }
            case Iterable<?> list -> {
                out.append('[');
                String gap = "";
                for (Object item : list) {
                    out.append(gap);
                    write(item, out);
                    gap = ",";
                }
                out.append(']');
            }
            default -> throw new IllegalArgumentException("Cannot write " + value.getClass());
        }
    }

    private static void quote(String s, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < 0x20) {
                out.append(String.format("\\u%04x", (int) c));
            } else {
                out.append(c);
            }
        }
        out.append('"');
    }

    private Object value(int depth) throws BadJson {
        if (depth > MAX_DEPTH) {
            throw bad("nested too deep");
        }
        blanks();
        char c = peek();
        return switch (c) {
            case '{' -> object(depth);
            case '[' -> array(depth);
            case '"' -> string();
            case 't' -> word("true", Boolean.TRUE);
            case 'f' -> word("false", Boolean.FALSE);
            case 'n' -> word("null", null);
            default -> number();
        };
    }

    private Map<String, Object> object(int depth) throws BadJson {
        Map<String, Object> map = new TreeMap<>();
        at++;
        blanks();
        if (peek() == '}') {
            at++;
            return map;
        }
        while (true) {
            blanks();
            String key = string();
            blanks();
            expect(':');
            map.put(key, value(depth + 1));
            blanks();
            if (peek() == '}') {
                at++;
                return map;
            }
            expect(',');
        }
    }

    private List<Object> array(int depth) throws BadJson {
        List<Object> list = new ArrayList<>();
        at++;
        blanks();
        if (peek() == ']') {
            at++;
            return list;
        }
        while (true) {
            list.add(value(depth + 1));
            blanks();
            if (peek() == ']') {
                at++;
                return list;
            }
            expect(',');
        }
    }

    private String string() throws BadJson {
        expect('"');
        StringBuilder out = new StringBuilder();
        while (peek() != '"') {
            char c = text.charAt(at++);
            if (c != '\\') {
                out.append(c);
                continue;
            }
            char escaped = peek();
            at++;
            switch (escaped) {
                case '"', '\\', '/' -> out.append(escaped);
                case 'n' -> out.append('\n');
                case 't' -> out.append('\t');
                case 'r' -> out.append('\r');
                case 'b' -> out.append('\b');
                case 'f' -> out.append('\f');
                case 'u' -> {
                    if (at + 4 > text.length()) {
                        throw bad("cut off");
                    }
                    try {
                        out.append((char) Integer.parseInt(text.substring(at, at + 4), 16));
                    } catch (NumberFormatException e) {
                        throw bad("bad escape");
                    }
                    at += 4;
                }
                default -> throw bad("bad escape");
            }
        }
        at++;
        return out.toString();
    }

    private Long number() throws BadJson {
        int start = at;
        while (at < text.length() && (Character.isDigit(text.charAt(at)) || text.charAt(at) == '-')) {
            at++;
        }
        try {
            return Long.parseLong(text.substring(start, at));
        } catch (NumberFormatException e) {
            throw bad("no value");
        }
    }

    private Object word(String word, Object value) throws BadJson {
        if (!text.startsWith(word, at)) {
            throw bad("no value");
        }
        at += word.length();
        return value;
    }

    private void blanks() {
        while (at < text.length() && " \n\r\t".indexOf(text.charAt(at)) >= 0) {
            at++;
        }
    }

    private char peek() throws BadJson {
        if (at >= text.length()) {
            throw bad("cut off");
        }
        return text.charAt(at);
    }

    private void expect(char c) throws BadJson {
        if (peek() != c) {
            throw bad("wanted " + c);
        }
        at++;
    }

    private BadJson bad(String what) {
        return new BadJson(what + " at " + at);
    }
}
