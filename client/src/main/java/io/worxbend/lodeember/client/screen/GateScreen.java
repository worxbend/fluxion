package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.Resources;
import java.util.List;

/** An unpowered gate: pay with any ore at once, or go back and crank. */
final class GateScreen extends UiScreen {
    private static final int W = 240;

    private final PlayScreen play;
    private final String gate;
    private int left;
    private int top;
    private int height;

    GateScreen(Services services, PlayScreen play, String gate) {
        super(services);
        this.play = play;
        this.gate = gate;
    }

    /** Units a gate still takes. Coal counts double; what was cranked already counts too. */
    static int units(float fuel, float cranked, boolean coal) {
        return Math.max(1, (int) Math.ceil(fuel * (1 - cranked) / (coal ? 2 : 1) - 1e-4));
    }

    private float cranked() {
        for (GateView g : play.run().gates()) {
            if (g.id().equals(gate)) {
                return g.crank01();
            }
        }
        return 0;
    }

    private List<String> carried() {
        return play.run().bag().contents().keySet().stream().filter(id -> Resources.ALL.has(id) && !id.equals("res.heartstone")).toList();
    }

    @Override
    void layout(int w, int h) {
        List<String> ores = carried();
        height = 54 + Math.max(1, ores.size()) * 16 + 22;
        left = (w - W) / 2;
        top = Math.max(4, (h - height) / 2);
        float fuel = play.run().stats().get(Stat.GATE_FUEL);
        int y = top + 48;
        for (String id : ores) {
            int need = units(fuel, cranked(), id.equals("res.coal"));
            int have = play.run().bag().count(id);
            int rowW = W - 20;
            buttons.add(id, left + 10, y, rowW, 14, () -> feed(id)).enabled(have >= need).paint((c, x, by, on) -> {
                c.fill(x, by, rowW, 14, on ? Palette.INK[3] : Palette.INK[2], 1);
                c.glyph(Glyph.ofResource(id), x + 4, by + 3);
                c.text(need + " " + Resources.ALL.get(id).name(), x + 16, by + 3, have >= need ? Palette.BONE[5] : Palette.BONE[3]);
                String about = have >= need ? quota(play.run(), id, need) : "";
                c.textRight(about, x + rowW - 5 - PixelFont.width("of 000") - 6, by + 3, Palette.EMBER[5]);
                c.textRight(have >= need ? "of " + have : "-" + (need - have), x + rowW - 5, by + 3, have >= need ? Palette.BONE[3] : Palette.FLESH[5]);
            });
            y += 16;
        }
        int seconds = Math.round(play.run().stats().get(Stat.GATE_CRANK) * (1 - cranked()));
        int wide = W - 20;
        buttons.add("crank", left + 10, top + height - 22, wide, 14, this::back).paint((c, x, by, on) -> {
            c.fill(x, by, wide, 14, on ? Palette.INK[3] : Palette.INK[2], 1);
            c.text("Crank it instead: free, but loud", x + 5, by + 3, Palette.BONE[5]);
            c.textRight(seconds + " s", x + wide - 5, by + 3, Palette.BONE[3]);
        });
    }

    /** "Quota 122 > 102": what feeding this ore does to a haul, or an empty text where it does nothing to the contract. */
    static String quota(RunView run, String id, int units) {
        int done = run.mission().done();
        return run.spec().contractId().equals("msn.haul") && run.spec().resourceId().equals(id)
                ? "Quota " + done + " > " + Math.max(0, done - units) : "";
    }

    private void feed(String id) {
        play.command(new Command.FuelGate(gate, id));
        services.screens().pop();
    }

    @Override
    void back() {
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.35f);
    }

    @Override
    void paint(Canvas c) {
        c.panel(left, top, W, height);
        c.text("Gate without power", left + 10, top + 8, Palette.FUNGUS[5]);
        int y = top + 22;
        for (String line : PixelFont.wrap("Feed it ore from your bag and it opens at once.", W - 20)) {
            c.text(line, left + 10, y, Palette.BONE[4]);
            y += PixelFont.LINE;
        }
        if (carried().isEmpty()) {
            c.text("Your bag is empty", left + 10, top + 51, Palette.BONE[3]);
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
