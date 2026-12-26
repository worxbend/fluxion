package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.Run;

/** The contract of this run once more, from the board at the base. */
final class BriefingScreen extends UiScreen {
    private final Run run;
    private final ContractCard card;

    BriefingScreen(Services services, Run run) {
        super(services);
        this.run = run;
        card = new ContractCard(services, run.spec());
    }

    @Override
    void layout(int w, int h) {
        buttons.text("back", "Back to work", w / 2 - PixelFont.width("Back to work") / 2, h - 20, this::back);
    }

    @Override
    void update(InputState in) {
        if (in.pressed(Action.INTERACT)) {
            back();
        }
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.6f);
    }

    @Override
    void paint(Canvas c) {
        boolean compact = c.w() < 400;
        int w = compact ? 110 : 146;
        int h = compact ? 90 : 184;
        int y = Math.max(14, (c.h() - h) / 2 - 16);
        card.draw(c, (c.w() - w) / 2f, y, w, h, true, false);
        if (compact && run.spec().condition() != null) {
            c.labelCentered(PixelFont.fit(ContractCard.about(run.spec()), c.w() - 12), c.w() / 2f, y + h + 23, Palette.BONE[4], 1);
        }
        c.labelCentered(PixelFont.fit(run.mission().task(), c.w() - 20), c.w() / 2f, y + h + 10, Palette.EMBER[5], 1);
    }

    @Override
    public boolean overlay() {
        return true;
    }

    @Override
    public void dispose() {
        card.dispose();
    }
}
