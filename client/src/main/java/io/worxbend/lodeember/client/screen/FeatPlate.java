package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Feats.Feat;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.stream.Collectors;

/** The brass plate that names a feat the moment it is earned. Several come one after another. */
final class FeatPlate {
    static final String NOTICE = "msg.joy.feat.";
    private static final int WIDTH = 130;
    private static final int HEIGHT = 22;
    private static final int LEFT = 5;
    private static final int SLIDE = 8;
    private static final int STAY = 150;
    /** The same once the run is won: the summary lists them all, and the player wants to go on. */
    static final int STAY_WON = 60;
    static final int MEDAL = 11;

    private final Services services;
    private final Queue<Feat> waiting = new ArrayDeque<>();
    private Feat shown;
    private long since;
    /** The core rings once for all that come in the same tick; those that had to wait ring again. */
    private boolean late;
    private boolean won;

    FeatPlate(Services services) {
        this.services = services;
    }

    /** True if the notice is a feat, which then needs no line of its own. */
    boolean take(String notice) {
        if (!notice.startsWith(NOTICE)) {
            return false;
        }
        waiting.add(Feats.ALL.get(notice.substring("msg.joy.".length())));
        return true;
    }

    /**
     * @param tick of the interface
     * @param hold something larger is being said
     * @param bottom where it may reach down to
     * @param taken texts it must stay above: middle x and y, half width, half height
     */
    void draw(Canvas c, Profile profile, long tick, boolean hold, int bottom, List<float[]> taken) {
        advance(tick, hold, STAY);
        paint(c, profile, tick, bottom, taken);
    }

    /**
     * After a win, with nothing else to be said: one quickly after the other. Those told last come first, because they
     * were earned by winning. Returns how many are still to be seen.
     */
    int celebrate(long tick) {
        if (!won) {
            won = true;
            List<Feat> newest = new ArrayList<>(waiting).reversed();
            waiting.clear();
            waiting.addAll(newest);
        }
        advance(tick, false, STAY_WON);
        return waiting.size() + (shown == null ? 0 : 1);
    }

    /** The id of the one to be seen now, or null. */
    String shown() {
        return shown == null ? null : shown.id();
    }

    private void advance(long tick, boolean hold, int stay) {
        if (shown != null && tick - since >= stay) {
            shown = null;
            late = !waiting.isEmpty();
        }
        if (shown == null) {
            if (hold || waiting.isEmpty()) {
                late |= !waiting.isEmpty();
                return;
            }
            shown = waiting.remove();
            since = tick;
            if (late) {
                services.audio().ui("sfx.feat");
                late = false;
            }
        }
    }

    /** Draws the one that is shown, if any. */
    void paint(Canvas c, Profile profile, long tick, int bottom, List<float[]> taken) {
        if (shown == null) {
            return;
        }
        String name = "Feat: " + shown.name();
        String pay = pay(shown, profile);
        int w = Math.max(WIDTH, Math.max(PixelFont.width(name), PixelFont.width(pay)) + 25);
        int y = bottom - HEIGHT;
        for (float[] t : taken) {
            if (t[0] - t[2] < LEFT + w && t[1] + t[3] > c.h() / 2f) {
                y = Math.min(y, (int) (t[1] - t[3]) - HEIGHT - 2);
            }
        }
        float in = services.settings().reduceMotion ? 1 : Math.min(1, (tick - since + 1) / (float) SLIDE);
        // Fast at first, soft at the end.
        float x = LEFT - Math.round((1 - in) * (1 - in) * (w + LEFT + 2));
        c.panel(x, y, w, HEIGHT);
        c.frame(x, y, w, HEIGHT, Palette.BRASS[4]);
        medal(c, x + 6, y + 5, shown.grade(), true);
        c.text(name, x + 21, y + 3, Palette.EMBER[6]);
        c.text(pay, x + 21, y + 12, Palette.BONE[4]);
    }

    /** "+20 iron, 10 coal to the Vault": it is not in the bag. */
    static String pay(Feat f, Profile profile) {
        return "+" + Feats.pay(f, profile).units().entrySet().stream()
                .map(e -> e.getValue() + " " + Resources.ALL.get(e.getKey()).name().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")) + " to the Vault";
    }

    /** A coin with one, two or three studs, so that the grade is not told by its colour alone. */
    static void medal(Canvas c, float x, float y, Feats.Grade grade, boolean earned) {
        int rim = !earned ? Palette.STEEL[2] : switch (grade) {
            case BRONZE -> Palette.LEATHER[4];
            case SILVER -> Palette.STEEL[4];
            case GOLD -> Palette.BRASS[4];
        };
        int face = !earned ? Palette.INK[2] : switch (grade) {
            case BRONZE -> Palette.LEATHER[3];
            case SILVER -> Palette.STEEL[3];
            case GOLD -> Palette.BRASS[3];
        };
        for (int row = 0; row < MEDAL; row++) {
            int cut = Math.max(0, Math.max(3 - row, row - MEDAL + 4));
            c.fill(x + cut, y + row, MEDAL - 2 * cut, 1, rim, 1);
            if (row > 0 && row < MEDAL - 1) {
                c.fill(x + cut + 1, y + row, MEDAL - 2 * cut - 2, 1, face, 1);
            }
        }
        int studs = grade.ordinal() + 1;
        int stud = earned ? Palette.BONE[5] : Palette.BONE[2];
        for (int i = 0; i < studs; i++) {
            c.fill(x + 5 - (studs - 1) * 1.5f + i * 3 - 0.5f, y + 4, 2, 3, stud, 1);
        }
    }
}
