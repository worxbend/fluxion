package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.core.api.Cost;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Text with keys drawn as caps: {@code "Press {INTERACT} to open"} shows whatever that action is bound to now. */
final class Rich {
    private Rich() {}

    /** Either words or a key. */
    private record Part(String text, int code) {}

    private static List<Part> parts(Bindings bindings, String text) {
        List<Part> out = new ArrayList<>();
        int at = 0;
        while (at < text.length()) {
            int open = text.indexOf('{', at);
            if (open < 0) {
                out.add(new Part(text.substring(at), 0));
                break;
            }
            if (open > at) {
                out.add(new Part(text.substring(at, open), 0));
            }
            int close = text.indexOf('}', open);
            out.add(new Part(null, bindings.codes(Action.valueOf(text.substring(open + 1, close)))[0]));
            at = close + 1;
        }
        return out;
    }

    static int width(Bindings bindings, String text) {
        int w = 0;
        for (Part p : parts(bindings, text)) {
            w += p.text() != null ? advance(p.text()) : capWidth(p.code()) + 2;
        }
        return w;
    }

    /** Up to the next letter, spaces at the end included. */
    private static int advance(String text) {
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            w += PixelFont.advance(text.charAt(i));
        }
        return w;
    }

    static void draw(Canvas c, Bindings bindings, String text, float x, float y, int rgb) {
        float at = x;
        for (Part p : parts(bindings, text)) {
            if (p.text() != null) {
                c.label(p.text(), at, y, rgb);
                at += advance(p.text());
            } else {
                cap(c, p.code(), at, y);
                at += capWidth(p.code()) + 2;
            }
        }
    }

    /** Lines no wider than asked, as far as single words allow. */
    static List<String> wrap(Bindings bindings, String text, int width) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String longer = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && width(bindings, longer) > width) {
                lines.add(line);
                line = word;
            } else {
                line = longer;
            }
        }
        lines.add(line);
        return lines;
    }

    static void centered(Canvas c, Bindings bindings, String text, float x, float y, int rgb) {
        draw(c, bindings, text, x - width(bindings, text) / 2f, y, rgb);
    }

    static int capWidth(int code) {
        return mouse(code) != null ? 11 : PixelFont.width(Bindings.name(code)) + 6;
    }

    /** One key, on the line of a text at y. */
    static void cap(Canvas c, int code, float x, float y) {
        Glyph mouse = mouse(code);
        if (mouse != null) {
            c.glyph(mouse, x + 1, y - 1);
            return;
        }
        int w = capWidth(code);
        c.fill(x, y - 2, w, 12, Palette.INK[0], 1);
        c.fill(x + 1, y - 2, w - 2, 11, Palette.STEEL[1], 1);
        c.fill(x, y - 1, w, 9, Palette.STEEL[1], 1);
        c.fill(x + 1, y - 2, w - 2, 1, Palette.STEEL[4], 1);
        c.fill(x + 1, y + 8, w - 2, 1, Palette.STEEL[2], 1);
        c.text(Bindings.name(code), x + 3, y, Palette.BONE[5]);
    }

    /** A key without its cap, for small corners. Long names are cut to what fits. */
    static void tag(Canvas c, int code, float x, float y, int width, int rgb) {
        Glyph mouse = mouse(code);
        if (mouse != null) {
            c.fill(x - 1, y - 1, 10, 10, Palette.INK[0], 0.85f);
            c.glyph(mouse, x, y);
        } else {
            c.text(PixelFont.fit(Bindings.name(code), width), x, y, rgb);
        }
    }

    private static Glyph mouse(int code) {
        return switch (code) {
            case -1 -> Glyph.MOUSE_LEFT;
            case -2 -> Glyph.MOUSE_RIGHT;
            case -3 -> Glyph.MOUSE_MIDDLE;
            default -> null;
        };
    }

    /** A price in one line, missing amounts in red with a minus. Returns its width. */
    static int cost(Canvas c, Cost cost, Map<String, Integer> stock, float x, float y) {
        float at = x;
        for (Map.Entry<String, Integer> e : cost.units().entrySet()) {
            int missing = e.getValue() - stock.getOrDefault(e.getKey(), 0);
            c.glyph(Glyph.ofResource(e.getKey()), at, y);
            String n = missing > 0 ? "-" + missing : Integer.toString(e.getValue());
            c.text(n, at + 9, y, missing > 0 ? Palette.FLESH[5] : Palette.BONE[4]);
            at += 9 + PixelFont.width(n) + 7;
        }
        return Math.round(at - x);
    }
}
