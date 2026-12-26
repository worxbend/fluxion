package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import java.util.List;

/** A question before something that cannot be undone. The safe answer has the focus. */
final class ConfirmScreen extends UiScreen {
    private static final int W = 240;

    private final String title;
    private final String text;
    private final String yes;
    private final String no;
    private final Runnable action;
    private List<String> lines = List.of();
    private int left;
    private int top;
    private int height;

    ConfirmScreen(Services services, String title, String text, String yes, Runnable action) {
        this(services, title, text, yes, "Stay", action);
    }

    ConfirmScreen(Services services, String title, String text, String yes, String no, Runnable action) {
        super(services);
        this.no = no;
        this.title = title;
        this.text = text;
        this.yes = yes;
        this.action = action;
        buttons.focus("no");
    }

    @Override
    void layout(int w, int h) {
        lines = PixelFont.wrap(text, W - 20);
        height = 44 + lines.size() * PixelFont.LINE + 20;
        left = (w - W) / 2;
        top = (h - height) / 2;
        int y = top + height - 17;
        buttons.text("no", no, left + 15, y, this::back);
        buttons.text("yes", yes, left + W - 15 - PixelFont.width(yes), y, action);
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.5f);
    }

    @Override
    void paint(Canvas c) {
        c.panel(left, top, W, height);
        c.text(title, left + 10, top + 10, Palette.EMBER[5], 2);
        for (int i = 0; i < lines.size(); i++) {
            c.text(lines.get(i), left + 10, top + 34 + i * PixelFont.LINE, Palette.BONE[4]);
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
