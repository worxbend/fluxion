package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.Feats.Feat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Everything a prospector can be proud of, the nearly done first. From the title and from the pause menu. */
final class FeatsScreen extends UiScreen {
    private static final int NEAR = 3;
    private static final int TEXT = 21;
    private static final int GAP = 4;

    private final List<FeatView> all;
    private int left;
    private int width;

    FeatsScreen(Services services, List<FeatView> all) {
        super(services);
        this.all = all;
    }

    /** "Feats 7 of 35", for the menus. */
    static String title(List<FeatView> all) {
        return "Feats " + earned(all) + " of " + all.size();
    }

    private static long earned(List<FeatView> all) {
        return all.stream().filter(FeatView::finished).count();
    }

    /** "1,240 of 2,500" */
    static String count(FeatView v) {
        return String.format(Locale.ROOT, "%,d of %,d", v.done(), v.target());
    }

    /** Those that have been begun, the nearest to done first. Secret ones stay out: that would tell. */
    static List<FeatView> nearest(List<FeatView> all) {
        return all.stream().filter(v -> !v.finished() && v.done() > 0 && !Feats.ALL.get(v.id()).secret())
                .sorted(Comparator.comparingDouble(v -> -v.share())).toList();
    }

    @Override
    void layout(int w, int h) {
        width = Math.min(440, w - 20);
        left = (w - width) / 2;
        buttons.scroll(left + 6, 30, width - 18, h - 30 - 30, 0);
        int y = section("Nearly there", "near.", nearest(all).stream().limit(NEAR).toList(), 2);
        String group = null;
        List<FeatView> some = new ArrayList<>();
        for (FeatView v : all) {
            String its = Feats.ALL.get(v.id()).group();
            if (!its.equals(group)) {
                y = section(group, "", some, y);
                some.clear();
                group = its;
            }
            some.add(v);
        }
        section(group, "", some, y);
        buttons.still();
        buttons.text("back", "Back", left + 11, h - 22, this::back);
    }

    /** A heading and its feats. Returns where it ends. */
    private int section(String title, String prefix, List<FeatView> some, int top) {
        if (some.isEmpty()) {
            return top;
        }
        int column = width - 22;
        int columns = width < 380 ? 1 : 2;
        int cell = (column - GAP * (columns - 1)) / columns;
        buttons.note(left + 8, top, column, 13, (c, x, y, on) -> {
            c.text(title, x + 2, y + 3, Palette.EMBER[5]);
            int from = PixelFont.width(title) + 8;
            c.fill(x + from, y + 7, column - from, 1, Palette.BRASS[1], 1);
        });
        int y = top + 15;
        for (int i = 0; i < some.size(); i += columns) {
            List<FeatView> row = some.subList(i, Math.min(some.size(), i + columns));
            int lines = row.stream().mapToInt(v -> PixelFont.wrap(about(v), cell - TEXT - 5).size()).max().orElse(1);
            int tall = (row.stream().allMatch(v -> v.finished() || hidden(v)) ? 18 : 25) + lines * 10;
            for (int k = 0; k < row.size(); k++) {
                FeatView v = row.get(k);
                buttons.add(prefix + v.id(), left + 8 + k * (cell + GAP), y, cell, tall, () -> { })
                        .paint((c, x, by, on) -> feat(c, v, x, by, cell, tall, on));
            }
            y += tall + GAP;
        }
        return y + 2;
    }

    private static boolean hidden(FeatView v) {
        return Feats.ALL.get(v.id()).secret() && !v.finished();
    }

    private static String about(FeatView v) {
        Feat f = Feats.ALL.get(v.id());
        return hidden(v) ? f.clue() : f.about();
    }

    private static void feat(Canvas c, FeatView v, float x, float y, int w, int h, boolean on) {
        Feat f = Feats.ALL.get(v.id());
        c.fill(x, y, w, h, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
        if (v.finished()) {
            c.frame(x, y, w, h, Palette.BRASS[3]);
            c.glyph(Glyph.CHECK, x + w - 13, y + 5);
        }
        FeatPlate.medal(c, x + 5, y + 5, f.grade(), v.finished());
        c.text(hidden(v) ? "???" : f.name(), x + TEXT, y + 4, v.finished() ? Palette.BRASS[5] : Palette.BONE[5]);
        List<String> lines = PixelFont.wrap(about(v), w - TEXT - 5);
        for (int i = 0; i < lines.size(); i++) {
            c.text(lines.get(i), x + TEXT, y + 15 + i * 10, Palette.BONE[4]);
        }
        if (v.finished() || hidden(v)) {
            return;
        }
        String count = count(v);
        int room = w - TEXT - 6;
        c.text(count, x + w - 5 - PixelFont.width(count), y + h - 10, Palette.BONE[3]);
        c.bar(x + TEXT, y + h - 7, room - PixelFont.width(count) - 5, 3, v.share(), Palette.EMBER);
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.75f);
    }

    @Override
    void paint(Canvas c) {
        c.panel(left, 26, width, c.h() - 26 - 28);
        c.text("Feats", left + 2, 6, Palette.EMBER[5], 2);
        c.textRight(earned(all) + " of " + all.size() + " earned", left + width - 2, 12, Palette.BONE[4]);
        c.textRight("Each pays once", left + width - 2, c.h() - 22, Palette.BONE[3]);
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
