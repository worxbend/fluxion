package io.worxbend.lodeember.client.gfx;

import java.util.HashMap;
import java.util.Map;

/**
 * The game's own proportional 7 px font, as grids. No GL here, so tests can measure text. Rows 7 and 8 are descenders.
 * Glyphs still missing are listed in art-audio.md section 8.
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

    public static int width(String text) {
        int w = 0;
        for (int i = 0; i < text.length(); i++) {
            w += advance(text.charAt(i));
        }
        return Math.max(0, w - 1);
    }
}
