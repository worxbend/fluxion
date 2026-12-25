package io.worxbend.lodeember.client.gfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The game's own proportional 7 px font, as grids. No GL here, so tests can measure text. Rows 7 and 8 are descenders.
 * Pictures such as arrows and mouse buttons are in {@link Glyph}.
 */
public final class PixelFont {
    public static final int HEIGHT = 9;
    public static final int LINE = 11;
    private static final int SPACE = 3;
    private static final String[] MISSING = {"####", "#..#", "#..#", "#..#", "#..#", "#..#", "####"};
    private static final Map<Character, String[]> GLYPHS = new HashMap<>();

    static {
        strip("ABCDEFGHI", """
                .##. ###. .### ###. #### #### .### #..# ###
                #..# #..# #... #..# #... #... #... #..# .#.
                #..# #..# #... #..# #... #... #... #..# .#.
                #### ###. #... #..# ###. ###. #.## #### .#.
                #..# #..# #... #..# #... #... #..# #..# .#.
                #..# #..# #... #..# #... #... #..# #..# .#.
                #..# ###. .### ###. #### #... .### #..# ###""");
        strip("JKLMNOPQR", """
                ..## #..# #... #...# #..# .##. ###. .##. ###.
                ...# #..# #... ##.## ##.# #..# #..# #..# #..#
                ...# #.#. #... #.#.# ##.# #..# #..# #..# #..#
                ...# ##.. #... #.#.# #.## #..# ###. #..# ###.
                ...# #.#. #... #...# #.## #..# #... #..# #.#.
                #..# #..# #... #...# #..# #..# #... #.#. #..#
                .##. #..# #### #...# #..# .##. #... .#.# #..#""");
        strip("STUVWXYZ&", """
                .### ##### #..# #...# #...# #...# #...# #### .##..
                #... ..#.. #..# #...# #...# #...# #...# ...# #..#.
                #... ..#.. #..# #...# #...# .#.#. .#.#. ..#. #..#.
                .##. ..#.. #..# #...# #.#.# ..#.. ..#.. .#.. .##..
                ...# ..#.. #..# .#.#. #.#.# .#.#. ..#.. #... #..##
                ...# ..#.. #..# .#.#. ##.## #...# ..#.. #... #..#.
                ###. ..#.. .##. ..#.. #...# #...# ..#.. #### .##.#""");
        strip("abcdefghi", """
                .... #... .... ...# .... ..# .... #... #
                .... #... .... ...# .... .#. .... #... .
                .##. ###. .### .### .##. ### .### ###. #
                ...# #..# #... #..# #..# .#. #..# #..# #
                .### #..# #... #..# #### .#. #..# #..# #
                #..# #..# #... #..# #... .#. .### #..# #
                .### ###. .### .### .### .#. ...# #..# #
                .... .... .... .... .... ... ##.. .... .""");
        strip("jklmnopqrs", """
                .# #... # ..... .... .... .... .... ... ....
                .. #... # ..... .... .... .... .... ... ....
                .# #..# # ##.#. ###. .##. ###. .### #.# .###
                .# #.#. # #.#.# #..# #..# #..# #..# ##. #...
                .# ##.. # #.#.# #..# #..# #..# #..# #.. .##.
                .# #.#. # #.#.# #..# #..# ###. .### #.. ...#
                .# #..# # #.#.# #..# .##. #... ...# #.. ###.
                #. .... . ..... .... .... #... ...# ... ....""");
        strip("tuvwxyz", """
                .#. .... ..... ..... ... .... ....
                .#. .... ..... ..... ... .... ....
                ### #..# #...# #...# #.# #..# ####
                .#. #..# #...# #.#.# #.# #..# ..#.
                .#. #..# .#.#. #.#.# .#. #..# .#..
                .#. #..# .#.#. #.#.# #.# .### #...
                ..# .### ..#.. .#.#. #.# ...# ####
                ... .... ..... ..... ... ##.. ....""");
        strip("0123456789", """
                .##. .#. .##. ###. #..# #### .##. #### .##. .##.
                #..# ##. #..# ...# #..# #... #... ...# #..# #..#
                #..# .#. ...# ...# #..# ###. #... ...# #..# #..#
                #..# .#. ..#. .##. #### ...# ###. ..#. .##. .###
                #..# .#. .#.. ...# ...# ...# #..# ..#. #..# ...#
                #..# .#. #... ...# ...# #..# #..# .#.. #..# ...#
                .##. ### #### ###. ...# .##. .##. .#.. .##. .##.""");
        strip(".,:!?/-+'%()", """
                . .. . # .##. ...# ... ..... # #..# .# #.
                . .. . # #..# ...# ... ..... # ...# #. .#
                . .. # # ...# ..#. ... ..#.. . ..#. #. .#
                . .. . # ..#. ..#. ### .###. . ..#. #. .#
                . .. . # ..#. .#.. ... ..#.. . .#.. #. .#
                . .# # . .... #... ... ..... . #... #. .#
                # #. . # ..#. #... ... ..... . #..# .# #.""");
        strip("\";#=*<>[]_", """
                #.# . ..... ... ..... ...# #... ## ## ....
                #.# . .#.#. ... ..#.. ..#. .#.. #. .# ....
                ... # ##### ### #.#.# .#.. ..#. #. .# ....
                ... . .#.#. ... .###. #... ...# #. .# ....
                ... . ##### ### #.#.# .#.. ..#. #. .# ....
                ... # .#.#. ... ..#.. ..#. .#.. #. .# ....
                ... # ..... ... ..... ...# #... ## ## ####
                ... # ..... ... ..... .... .... .. .. ....""");
        strip("|~@^$`\\", """
                # ..... .###. .#. ..#.. #. #...
                # ..... #...# #.# .#### .# .#..
                # .#..# #.### ... #.#.. .. .#..
                # #.##. #.#.# ... .###. .. ..#.
                # ..... #.### ... ..#.# .. ..#.
                # ..... #.... ... ####. .. ...#
                # ..... .###. ... ..#.. .. ...#""");
    }

    private PixelFont() {}

    /** Adds a row of glyphs drawn side by side, separated by spaces. */
    private static void strip(String chars, String art) {
        String[] rows = art.split("\n");
        for (int i = 0; i < chars.length(); i++) {
            GLYPHS.put(chars.charAt(i), new String[rows.length]);
        }
        for (int r = 0; r < rows.length; r++) {
            String[] parts = rows[r].trim().split(" +");
            if (parts.length != chars.length()) {
                throw new IllegalStateException("Font strip " + chars + ", row " + r + ": " + parts.length + " glyphs");
            }
            for (int i = 0; i < parts.length; i++) {
                GLYPHS.get(chars.charAt(i))[r] = parts[i];
            }
        }
    }

    public static boolean has(char c) {
        return c == ' ' || GLYPHS.containsKey(c);
    }

    /** Rows of '#' and '.', or an empty box for a character the font does not have. */
    public static String[] glyph(char c) {
        return GLYPHS.getOrDefault(c, MISSING);
    }

    /** Pixels to the start of the next character. */
    public static int advance(char c) {
        return c == ' ' ? SPACE : glyph(c)[0].length() + 1;
    }

    /** Breaks text into lines no wider than this. A single word that is too long gets a line of its own. */
    public static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && width(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        lines.add(line.toString());
        return lines;
    }

    /** The text, or its start and two dots if it does not fit. */
    public static String fit(String text, int width) {
        if (width(text) <= width) {
            return text;
        }
        int n = text.length();
        while (n > 0 && width(text.substring(0, n).stripTrailing() + "..") > width) {
            n--;
        }
        return text.substring(0, n).stripTrailing() + "..";
    }

    public static int width(String text) {
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            w += advance(text.charAt(i));
        }
        return Math.max(0, w - 1);
    }
}
