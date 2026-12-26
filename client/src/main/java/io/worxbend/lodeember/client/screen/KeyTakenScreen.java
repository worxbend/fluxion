package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import java.util.List;

/** A key somebody wants to use has a job already: what now? */
final class KeyTakenScreen extends UiScreen {
    private static final int W = 240;

    private final Action action;
    private final int slot;
    private final int code;
    private final Action other;
    private List<String> lines = List.of();
    private int left;
    private int top;
    private int height;

    KeyTakenScreen(Services services, Action action, int slot, int code, Action other) {
        super(services);
        this.action = action;
        this.slot = slot;
        this.code = code;
        this.other = other;
        buttons.focus(services.bindings().canSwap(action, slot, other) ? "swap" : "both");
    }

    @Override
    void layout(int w, int h) {
        lines = PixelFont.wrap(question(), W - 20);
        height = 14 + lines.size() * PixelFont.LINE + 26;
        left = (w - W) / 2;
        top = (h - height) / 2;
        int y = top + height - 17;
        int x = left + 15;
        if (services.bindings().canSwap(action, slot, other)) {
            buttons.text("swap", "Swap", x, y, () -> done(() -> services.bindings().swap(action, slot, code, other)));
            x += PixelFont.width("Swap") + 24;
        }
        buttons.text("both", "Keep both", x, y, () -> done(() -> services.bindings().set(action, slot, code)));
        buttons.text("cancel", "Cancel", left + W - 15 - PixelFont.width("Cancel"), y, this::back);
    }

    private String question() {
        String now = Bindings.name(code) + " is " + other.title + ". ";
        return now + (services.bindings().canSwap(action, slot, other) ? "Swap, keep both or cancel?" : "It has no other key. Keep both or cancel?");
    }

    private void done(Runnable change) {
        change.run();
        services.screens().pop();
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
        for (int i = 0; i < lines.size(); i++) {
            c.text(lines.get(i), left + 10, top + 11 + i * PixelFont.LINE, Palette.BONE[5]);
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
