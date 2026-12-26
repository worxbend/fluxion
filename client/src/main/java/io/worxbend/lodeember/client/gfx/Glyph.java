package io.worxbend.lodeember.client.gfx;

import java.util.Map;

/**
 * Small pictures that sit in a line of text or in the HUD, at most 9 x 9 px. Letters pick a colour, see {@link #INKS};
 * lines of a grid are split by spaces.
 */
public enum Glyph {
    HEART(".rR.rR. rRRRRRr rRRRRRr .rRRRr. ..rRr.. ...r..."),
    FUEL("...e... ..ee... ..eyee. .eyyye. .eywye. ..eye.. ...e..."),
    AIR("..cc... .c..c.. .c..c.. ..cc.c. ....... .c..cc. ....cc."),
    SHIELD("sssssss sSSbSSs sSbbbSs sSSbSSs .sSSSs. ..sSs.. ...s..."),
    LOCK(".sss. s...s s...s BBBBB BBkBB BBkBB BBBBB"),
    CHECK("......g .....gg g...gg. gg.gg.. .ggg... ..g...."),
    CROSS("r...r rr.rr .rrr. rr.rr r...r"),
    SEAL("..eee.. .eEEEe. eEyEyEe eEEyEEe eEyEyEe .eEEEe. ..e.e.."),
    SKULL(".nnnnn. nnnnnnn nkknkkn nkknkkn nnnknnn .nnnnn. .n.n.n."),
    CLOCK("..nnn.. .n.n.n. n..n..n n..nn.n n.....n .n...n. ..nnn.."),
    HOME("...g... ..ggg.. .ggggg. ggggggg .gg.gg. .gg.gg. .gg.gg."),
    GATE("..ggg.. .g...g. g..G..g g.GGG.g g..G..g .g...g. ..ggg.."),
    VEIN("....... ..B.... .BBB.b. ..B.bBb ....bb. .bB.... ......."),
    TARGET("...e... ..eee.. .ee.ee. ee.e.ee .ee.ee. ..eee.. ...e..."),
    IRON("....... ..SSS.. .SSsss. SSsssso Ssoossk .kkkkk. ......."),
    COAL("....... ..dddd. .dqddd. .ddddd. dddqdd. ddddddd ......."),
    GOLD("....... ..NBB.. .NBBBb. NBBBBbb BBBBbbb .bbbbb. ......."),
    BLASTSPAR("...P... .P.P.p. ..PPp.. PPPPppp ..Ppp.. .p.p.p. ...p..."),
    RIMEGLASS("...i... ...Ii.. ..iIi.i i.iIiIi iiiIiIi .iiIii. ..iii.."),
    EMBER("...y... ..eye.. ..eye.. .eeyee. .eeyeE. ..eeE.. ...E..."),
    HEARTSTONE(".pP.pP. pPwPPPp pPPPPEp .pPPEp. ..pEp.. ...p... ......."),
    GLIMMER("...y... ...y... ..yyy.. yyywyyy ..yyy.. ...y... ...y..."),
    BURNING("...e... .e.ee.. .eeeye. eeyyye. eeywyee .eywye. ..eee.."),
    OILED("...d... ..ddd.. ..dqd.. .dddqd. .ddddd. .ddddd. ..ddd.."),
    WET("...c... ..cCc.. ..cCc.. .cCccc. .cCccc. .ccccc. ..ccc.."),
    CHILLED("...i... i..i..i .i.i.i. ..iIi.. .i.i.i. i..i..i ...i..."),
    CORRODED(".a..... .a..a.. ....a.. aaaaaaa .aAaAa. .aaaaa. ..aaa.."),
    MOUSE_LEFT(".eee.nnn. eeeennnnn eeeennnnn eeeennnnn n.......n n.......n n.......n .nnnnnnn."),
    MOUSE_RIGHT(".nnn.eee. nnnnneeee nnnnneeee nnnnneeee n.......n n.......n n.......n .nnnnnnn."),
    MOUSE_MIDDLE(".nnnnnnn. n..eee..n n..eee..n n..eee..n n.......n n.......n n.......n .nnnnnnn."),
    ARROW_RIGHT("ww..... wwww... wwwwww. wwwwwww wwwwww. wwww... ww....."),
    ARROW_DOWN_RIGHT("......w .....ww ....www ...wwww ..wwwww .wwwwww wwwwwww"),
    ARROW_DOWN("wwwwwww wwwwwww .wwwww. .wwwww. ..www.. ..www.. ...w..."),
    ARROW_DOWN_LEFT("w...... ww..... www.... wwww... wwwww.. wwwwww. wwwwwww"),
    ARROW_LEFT(".....ww ...wwww .wwwwww wwwwwww .wwwwww ...wwww .....ww"),
    ARROW_UP_LEFT("wwwwwww wwwwww. wwwww.. wwww... www.... ww..... w......"),
    ARROW_UP("...w... ..www.. ..www.. .wwwww. .wwwww. wwwwwww wwwwwww"),
    ARROW_UP_RIGHT("wwwwwww .wwwwww ..wwwww ...wwww ....www .....ww ......w"),
    CACHE("....... .bbbbb. bBBBBBb bbbNbbb bBBkBBb bBBBBBb bbbbbbb"),
    SHRINE("...y... ..eye.. ...e... .sssss. ..sSs.. ..sSs.. .sssss."),
    MARK(".cCCCc. .cCCCCC .cCCCc. .c..... .c..... .c..... .c.....");

    private static final Map<Character, Integer> INKS = Map.ofEntries(
            Map.entry('k', Palette.INK[0]), Map.entry('w', Palette.BONE[5]), Map.entry('n', Palette.BONE[3]),
            Map.entry('r', Palette.HEALTH[2]), Map.entry('R', Palette.HEALTH[4]),
            Map.entry('e', Palette.EMBER[4]), Map.entry('E', Palette.EMBER[3]), Map.entry('y', Palette.EMBER[6]),
            Map.entry('s', Palette.STEEL[4]), Map.entry('S', Palette.STEEL[6]), Map.entry('o', 0xb0522c),
            Map.entry('b', Palette.BRASS[3]), Map.entry('B', Palette.BRASS[4]), Map.entry('N', Palette.BRASS[6]),
            Map.entry('d', Palette.STEEL[2]), Map.entry('q', Palette.STEEL[5]),
            Map.entry('g', Palette.FUNGUS[4]), Map.entry('G', Palette.FUNGUS[5]),
            Map.entry('c', Palette.WATER[4]), Map.entry('C', Palette.WATER[6]),
            Map.entry('i', Palette.RIME[3]), Map.entry('I', Palette.RIME[5]),
            Map.entry('p', Palette.BLAST[2]), Map.entry('P', Palette.BLAST[4]),
            Map.entry('a', Palette.ACID[3]), Map.entry('A', Palette.ACID[5]));

    private static final Glyph[] ROSE = {ARROW_RIGHT, ARROW_DOWN_RIGHT, ARROW_DOWN, ARROW_DOWN_LEFT, ARROW_LEFT, ARROW_UP_LEFT, ARROW_UP,
            ARROW_UP_RIGHT};

    public final int w;
    public final int h;
    private final String[] rows;

    Glyph(String grid) {
        rows = grid.split(" ");
        w = rows[0].length();
        h = rows.length;
        for (String row : rows) {
            if (row.length() != w) {
                throw new IllegalArgumentException(name() + ": rows differ in width");
            }
        }
    }

    /** 0xRRGGBB, or -1 where nothing is drawn. */
    int pixel(int x, int y) {
        char c = rows[y].charAt(x);
        if (c == '.') {
            return -1;
        }
        Integer rgb = INKS.get(c);
        if (rgb == null) {
            throw new IllegalArgumentException(name() + ": unknown letter " + c);
        }
        return rgb;
    }

    /** The arrow that points this way; y down. */
    public static Glyph arrow(float dx, float dy) {
        return ROSE[Math.floorMod(Math.round((float) (Math.atan2(dy, dx) / (Math.PI / 4))), 8)];
    }

    /** For a resource, or null if it has none. */
    public static Glyph ofResource(String resourceId) {
        return switch (resourceId) {
            case "res.iron" -> IRON;
            case "res.coal" -> COAL;
            case "res.gold" -> GOLD;
            case "res.blastspar" -> BLASTSPAR;
            case "res.rimeglass" -> RIMEGLASS;
            case "res.ember" -> EMBER;
            case "res.heartstone" -> HEARTSTONE;
            case "res.glimmer" -> GLIMMER;
            case "res.seal" -> SEAL;
            default -> null;
        };
    }
}
