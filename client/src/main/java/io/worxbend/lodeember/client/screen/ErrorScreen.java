package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Gdx;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;

/** Something went wrong that the game can go on from: what, and two ways out. */
final class ErrorScreen extends UiScreen {
    private final String title;
    private final String text;
    private final String detail;
    private final Runnable retry;

    ErrorScreen(Services services, String title, String text, Throwable cause, Runnable retry) {
        super(services);
        this.title = title;
        this.text = text;
        this.retry = retry;
        Throwable root = cause;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        detail = root.getClass().getSimpleName() + (root.getMessage() == null ? "" : ": " + root.getMessage());
        cause.printStackTrace();
    }

    @Override
    void layout(int w, int h) {
        int x = w / 2 - 120;
        buttons.text("retry", "Try another mountain", x, h - 74, retry);
        buttons.text("title", "Back to the title", x, h - 56, this::back);
        buttons.text("quit", "Quit", x, h - 38, () -> Gdx.app.exit());
    }

    @Override
    void back() {
        services.screens().show(new TitleScreen(services));
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 1);
    }

    @Override
    void paint(Canvas c) {
        int x = c.w() / 2 - 120;
        c.text(title, x, 24, Palette.FLESH[5], 2);
        int y = 50;
        for (String line : PixelFont.wrap(text, 240)) {
            c.text(line, x, y, Palette.BONE[4]);
            y += PixelFont.LINE;
        }
        y += 6;
        for (String line : PixelFont.wrap(detail, 240)) {
            if (y < c.h() - 90) {
                c.text(PixelFont.fit(line, 240), x, y, Palette.BONE[3]);
            }
            y += PixelFont.LINE;
        }
    }
}
