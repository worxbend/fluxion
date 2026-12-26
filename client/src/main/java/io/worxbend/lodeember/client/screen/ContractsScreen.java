package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.meta.Commissions;
import io.worxbend.lodeember.core.meta.ContractBoard;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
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
    /** The commissions lie on top of the contracts. */
    private boolean guild;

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
        if (guild) {
            String back = "Back to the contracts";
            buttons.text("contracts", back, compact ? 12 : 21, h - (compact ? 13 : 20), this::tab);
            return;
        }
        int cardW = compact ? (w - 24) / 3 : 146;
        int cardH = compact ? 90 : 184;
        int gap = compact ? 5 : 9;
        int x = (w - cards.size() * cardW - (cards.size() - 1) * gap) / 2;
        int y = compact ? 28 : 34;
        for (int i = 0; i < cards.size(); i++) {
            int n = i;
            buttons.add("card." + i, x + i * (cardW + gap), y, cardW, cardH, () -> pick(n))
                    .paint((c, bx, by, on) -> cards.get(n).draw(c, bx, by, cardW, cardH, on, n == chosen));
        }
        int row = y + cardH + (compact ? 21 : 9);
        int left = compact ? 12 : 21;
        int top = Math.min(4, profile.level("bld.hearth"));
        if (top > 1 && cards.size() > 1) {
            String text = "Last card  < " + (tier == 0 ? "any tier" : "tier " + tier) + " >";
            buttons.text("tier", text, left, row, () -> tier(1)).adjust(this::tier);
        }
        if (profile.hazardUnlocked() > 1) {
            buttons.text("hazard", "Hazard  < " + hazard + " >", compact ? left : left + 130, compact ? row + 13 : row, () -> hazard(1))
                    .adjust(this::hazard);
        }
        String jobs = "Commissions " + Commissions.finished(profile) + " of " + Commissions.ALL.all().size();
        buttons.text("guild", jobs, compact ? 118 : left, compact ? row + 13 : row + 14, this::tab);
        String go = "Start the expedition";
        buttons.primary("start", go, w - left - PixelFont.width(go), row, this::start);
        buttons.text("back", "Back", w - left - PixelFont.width("Back"), row + (compact ? 13 : 15), this::back);
    }

    /** Opens with the commissions on top, for scenarios. */
    ContractsScreen onGuild() {
        tab();
        return this;
    }

    private void tab() {
        guild = !guild;
        buttons.focus(guild ? "contracts" : "guild");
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
        if (guild) {
            tab();
            return;
        }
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
        int edge = compact ? 12 : 21;
        c.text(guild ? "Commissions" : "Contracts", edge, compact ? 6 : 8, Palette.EMBER[5], 2);
        String seals = "Seals " + profile.seals();
        c.textRight(seals, c.w() - edge, compact ? 5 : 8, Palette.BRASS[4]);
        vault(c, c.w() - edge, compact ? 16 : 20);
        String seed = "Seed " + cards.get(chosen).spec.seed();
        float room = c.w() - 2 * edge - PixelFont.width("Commissions") * 2 - PixelFont.width(seals) - 20;
        if (PixelFont.width(seed) <= room) {
            c.textRight(seed, c.w() - edge - PixelFont.width(seals) - 10, compact ? 5 : 8, Palette.BONE[3]);
        }
        if (guild) {
            guild(c, edge, compact);
            return;
        }
        if (compact) {
            c.textCentered(PixelFont.fit(ContractCard.about(cards.get(chosen).spec), c.w() - 16), c.w() / 2f, 123, Palette.BONE[4], 1);
        }
        String goal = NextGoal.text(profile);
        if (goal != null) {
            c.text(PixelFont.fit(goal, c.w() - 2 * edge - 40), edge, c.h() - (compact ? 13 : 13), Palette.BRASS[4]);
        }
    }

    /** What the guild would like now, and what comes of doing it often. */
    private void guild(Canvas c, int edge, boolean compact) {
        int w = c.w() - 2 * edge;
        int h = compact ? 31 : 40;
        int y = compact ? 28 : 38;
        String pay = "Each pays ";
        for (Commissions.Commission m : Commissions.active(profile)) {
            c.fill(edge + 2, y + 2, w, h, Palette.INK[0], 0.6f);
            c.fill(edge, y, w, h, Palette.BONE[4], 1);
            c.frame(edge, y, w, h, Palette.BONE[2]);
            c.fill(edge + 5, y + (compact ? 5 : 9), 9, 9, Palette.BONE[1], 1);
            c.glyph(Glyph.TARGET, edge + 6, y + (compact ? 6 : 10));
            c.text(m.name(), edge + 20, y + (compact ? 6 : 10), Palette.INK[1]);
            if (m.id().equals("com.conditions")) {
                c.textRight(Commissions.conditions(profile) + " of " + m.target(), edge + w - 6, y + (compact ? 6 : 10), Palette.EMBER[1]);
            }
            c.text(PixelFont.fit(m.about(), w - 26), edge + 20, y + (compact ? 18 : 23), Palette.LEATHER[3]);
            y += h + (compact ? 4 : 8);
        }
        int done = Commissions.finished(profile);
        if (done == Commissions.ALL.all().size()) {
            c.text("The guild has nothing left to ask", edge, y + 4, Palette.BONE[4]);
        } else {
            c.text(pay, edge, y + 2, Palette.BONE[4]);
            Rich.cost(c, Commissions.pay(profile), Commissions.pay(profile).units(), edge + PixelFont.width(pay), y + 2);
        }
        int left = Commissions.REROLL_AFTER - done;
        int more = Commissions.CARD_AFTER - done;
        c.text(done + " done. " + (left > 0 ? left + " more: one reroll more in every expedition" : more > 0
                ? more + " more: a free card at the start of every expedition" : "A reroll more and a free card, every time"), edge, y + 14,
                Palette.BRASS[4]);
    }

    /** What the Vault holds, ending at {@code right}. */
    private void vault(Canvas c, float right, float y) {
        float at = right;
        for (ResourceDef r : List.copyOf(Resources.ALL.all()).reversed()) {
            int n = profile.banked(r.id());
            if (n > 0) {
                String text = Integer.toString(n);
                at -= PixelFont.width(text);
                c.text(text, at, y, Palette.BONE[4]);
                at -= 10;
                c.glyph(Glyph.ofResource(r.id()), at, y - 1);
                at -= 6;
            }
        }
    }

    @Override
    public void dispose() {
        cards.forEach(ContractCard::dispose);
    }
}
