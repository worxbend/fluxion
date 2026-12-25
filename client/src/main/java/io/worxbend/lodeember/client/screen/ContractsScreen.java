package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.ContractBoard;
import io.worxbend.lodeember.core.meta.Profile;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** The board: pick a contract, set Hazard and the tier of the last one, go. */
public final class ContractsScreen extends UiScreen {
    private final Profile profile;
    /** Contracts for the tier asked for. */
    private final IntFunction<List<RunSpec>> board;
    private final List<ContractCard> cards = new ArrayList<>();
    private int chosen;
    private int hazard = 1;
    /** Tier asked for on the last card, 0 for whatever the board likes. */
    private int tier;

    public ContractsScreen(Services services, Profile profile) {
        this(services, profile, wanted -> ContractBoard.offers(profile, wanted));
    }

    ContractsScreen(Services services, Profile profile, IntFunction<List<RunSpec>> board) {
        super(services);
        this.profile = profile;
        this.board = board;
        deal();
        buttons.focus("card.0");
        services.audio().music("mus.base", 1);
        services.audio().ambience("biome.surface");
    }

    private void deal() {
        cards.forEach(ContractCard::dispose);
        cards.clear();
        for (RunSpec s : board.apply(tier)) {
            cards.add(new ContractCard(services, s.withHazard(hazard)));
        }
        chosen = Math.min(chosen, cards.size() - 1);
    }

    @Override
    void layout(int w, int h) {
        boolean compact = w < 400;
        int cardW = compact ? (w - 28) / 3 : 132;
        int cardH = compact ? h - 72 : 170;
        int gap = compact ? 6 : 18;
        int x = (w - cards.size() * cardW - (cards.size() - 1) * gap) / 2;
        int y = compact ? 28 : 44;
        for (int i = 0; i < cards.size(); i++) {
            int n = i;
            buttons.add("card." + i, x + i * (cardW + gap), y, cardW, cardH, () -> pick(n))
                    .paint((c, bx, by, on) -> cards.get(n).draw(c, bx, by, cardW, cardH, on, n == chosen));
        }
        int row = y + cardH + (compact ? 9 : 12);
        int left = compact ? 12 : 29;
        int top = Math.min(4, profile.level("bld.hearth"));
        if (top > 1 && cards.size() > 1) {
            String text = "Last card  < " + (tier == 0 ? "any tier" : "tier " + tier) + " >";
            buttons.text("tier", text, left, row, () -> tier(1)).adjust(this::tier);
        }
        if (profile.hazardUnlocked() > 1) {
            buttons.text("hazard", "Hazard  < " + hazard + " >", compact ? left : left + 130, compact ? row + 17 : row, () -> hazard(1))
                    .adjust(this::hazard);
        }
        String go = "Start the expedition";
        buttons.primary("start", go, w - left - PixelFont.width(go), row + (compact ? 1 : 0), this::start);
        buttons.text("back", "Back", w - left - PixelFont.width("Back"), row + 17, this::back);
    }

    private void pick(int n) {
        if (chosen == n) {
            buttons.focus("start");
        }
        chosen = n;
    }

    private void tier(int by) {
        tier = Math.floorMod(tier + by, Math.min(4, profile.level("bld.hearth")) + 1);
        deal();
    }

    private void hazard(int by) {
        hazard = Math.floorMod(hazard - 1 + by, profile.hazardUnlocked()) + 1;
        deal();
    }

    private void start() {
        services.screens().show(new LoadingScreen(services, cards.get(chosen).spec, profile));
    }

    @Override
    void back() {
        services.audio().ui("sfx.ui_back");
        services.screens().show(new TitleScreen(services));
    }

    @Override
    void backdrop(Canvas c) {
        // The timber wall the board hangs on.
        c.dim(Palette.TIMBER[1], 1);
        for (int y = 0; y < c.h(); y += 18) {
            c.fill(0, y, c.w() + 1, 1, Palette.TIMBER[0], 1);
            c.fill(0, y + 1, c.w() + 1, 1, Palette.TIMBER[2], 0.5f);
            for (int x = y / 18 % 2 * 60 + 30; x < c.w(); x += 120) {
                c.fill(x, y, 1, 18, Palette.TIMBER[0], 1);
                c.fill(x + 3, y + 5, 1, 1, Palette.TIMBER[3], 1);
            }
        }
    }

    @Override
    void paint(Canvas c) {
        boolean compact = c.w() < 400;
        c.text("Contracts", compact ? 12 : 24, compact ? 8 : 14, Palette.EMBER[5], 2);
        c.textRight("Seals " + profile.seals(), c.w() - (compact ? 12 : 24), compact ? 6 : 12, Palette.BRASS[4]);
        c.textRight("Seed " + cards.get(chosen).spec.seed(), c.w() - (compact ? 12 : 24), compact ? 16 : 24, Palette.BONE[3]);
    }

    @Override
    public void dispose() {
        cards.forEach(ContractCard::dispose);
    }
}
