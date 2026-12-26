package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.Bonus;
import io.worxbend.lodeember.core.api.Stat;
import io.worxbend.lodeember.core.meta.BuildingDef;
import io.worxbend.lodeember.core.meta.Buildings;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Everything a new prospector asks, on four short pages. From the title and from the pause menu. */
final class HandbookScreen extends UiScreen {
    /** @param text may name keys as {@code {ACTION}} */
    record Entry(Glyph glyph, String title, String text) {}

    /** Stands for the share a recall costs, which the Gatehouse lowers. */
    private static final String RECALL = "[share]";

    enum Page {
        JOB("The job", List.of(
                new Entry(Glyph.VEIN, "Dig", "{DRILL} drills through anything. Ore glints: drill it and walk over the nuggets."),
                new Entry(Glyph.GATE, "Wake a gate", "Feed it 20 ore with {INTERACT}, or stay close and it cranks by itself, loudly. Then it takes "
                        + "you to the base and back."),
                new Entry(Glyph.HOME, "Bank it", "Step on the Vault pad. What is in the Vault is yours for good. What is in the bag is gone "
                        + "if you die."),
                new Entry(Glyph.CHECK, "Build up", "{INTERACT} at a building spends what is in the Vault. Upgrades work at once and stay for ever."),
                new Entry(Glyph.SKULL, "Wake the Deep", "Finishing the contract does it: gates lose their power and lava climbs after you. "
                        + "Finish when you are ready, not before."),
                new Entry(Glyph.SEAL, "Get out", "Start the Ascender at the base, hold out while it charges, then board it. Only that pays the "
                        + "reward and the Seals that raise your Hearth."),
                new Entry(Glyph.CLOCK, "One more vein?", "Later contracts have a side job: a little of another ore for three quarters more pay. "
                        + "Nobody makes you stay for it."))),
        SURVIVE("Staying alive", List.of(
                new Entry(Glyph.HEART, "Catch your breath", "Four seconds without a scratch, and health comes back up to one half. Break away before "
                        + "you are nearly dead."),
                new Entry(Glyph.HEART, "Heal", "Glow caps in the caves heal 20, a level 15, and the base heals all of it. The Medbay raises "
                        + "how much you have."),
                new Entry(Glyph.CLOCK, "Listen for the horn", "The swarm comes in waves. Top right shows when. Be in a tunnel, not in the "
                        + "middle of a cave: they can only come from two sides."),
                new Entry(Glyph.FUEL, "Fly less", "Fuel returns quickly on the ground and slowly in the air."),
                new Entry(Glyph.ARROW_UP, "Stuck?", "Hold {RECALL} to be pulled home. It costs " + RECALL + " the bag.")), Causes.HAZARDS),
        ORES("Ores", List.of(
                new Entry(Glyph.IRON, "Iron", "Harmless. Everything is built from it."),
                new Entry(Glyph.COAL, "Coal", "Burns, and so does everything beside it. Counts double as gate fuel."),
                new Entry(Glyph.GOLD, "Gold", "Melts in heat. It pays double if you siphon it while it runs."),
                new Entry(Glyph.BLASTSPAR, "Blastspar", "Explodes when the drill gets it hot. Tap, wait, tap again, or wet it first."),
                new Entry(Glyph.RIMEGLASS, "Rimeglass", "Shatters in fire. Blast it or drill it."),
                new Entry(Glyph.EMBER, "Ember", "Too hot to touch. Pour water on it, then drill."))),
        CREATURES("Creatures", Causes.CREATURES.stream().map(c -> new Entry(Glyph.SKULL, c.title(), c.text())).toList());

        final String title;
        final List<Entry> entries;

        Page(String title, List<Entry> entries) {
            this(title, entries, List.of());
        }

        /** @param more dangers that come after the entries */
        Page(String title, List<Entry> entries, List<Causes.Cause> more) {
            this.title = title;
            List<Entry> all = new ArrayList<>(entries);
            more.stream().filter(c -> c.title() != null).forEach(c -> all.add(new Entry(sign(c.id()), c.title(), c.text())));
            this.entries = List.copyOf(all);
        }

        private static Glyph sign(String cause) {
            return switch (cause) {
                case "mat.lava", "mat.fire" -> Glyph.BURNING;
                case "mat.acid" -> Glyph.CORRODED;
                case "mat.water", "mat.methane" -> Glyph.AIR;
                case "mat.blastspar" -> Glyph.BLASTSPAR;
                default -> Glyph.SKULL;
            };
        }
    }

    private final boolean fromTitle;
    private Page page;
    private boolean forgotten;
    private final String recall;
    private int left;
    private int width;

    HandbookScreen(Services services, boolean fromTitle) {
        this(services, fromTitle, Page.JOB);
    }

    HandbookScreen(Services services, boolean fromTitle, Page page) {
        super(services);
        this.fromTitle = fromTitle;
        this.page = page;
        recall = Hints.recallCost(recallLoss());
        buttons.focus("page." + page);
    }

    private float recallLoss() {
        BuildingDef gatehouse = Buildings.ALL.get("bld.gatehouse");
        return gatehouse.bonuses(services.saves().load().profile().level(gatehouse.id())).stream().filter(b -> b.stat() == Stat.RECALL_LOSS)
                .findFirst().map(Bonus::amount).orElse(Stat.RECALL_LOSS.base);
    }

    @Override
    void layout(int w, int h) {
        width = Math.min(380, w - 20);
        left = (w - width) / 2;
        int x = left + 6;
        for (Page p : Page.values()) {
            int wide = PixelFont.width(p.title) + 10;
            buttons.add("page." + p, x, 30, wide, 14, () -> open(p)).plain().paint((c, bx, by, on) -> {
                c.fill(bx, by, wide, 14, p == page ? Palette.BRASS[1] : Palette.INK[2], 1);
                c.text(p.title, bx + 5, by + 4, p == page || on ? Palette.BONE[5] : Palette.BONE[3]);
                if (on) {
                    c.focus(bx, by, wide, 14);
                }
            });
            x += wide + 3;
        }
        buttons.scroll(left + 6, 50, width - 16, h - 50 - 30, 0);
        int y = 2;
        int column = width - 22;
        for (Entry e : page.entries) {
            List<String> lines = Rich.wrap(services.bindings(), e.text().replace(RECALL, recall), column - 26);
            int tall = 16 + lines.size() * 12;
            buttons.add("entry." + e.title(), left + 8, y, column, tall, () -> { }).plain().paint((c, bx, by, on) -> {
                c.fill(bx, by, column, tall, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
                c.glyph(e.glyph(), bx + 6, by + 5);
                c.text(e.title(), bx + 20, by + 4, Palette.EMBER[5]);
                for (int i = 0; i < lines.size(); i++) {
                    Rich.draw(c, services.bindings(), lines.get(i), bx + 20, by + 16 + i * 12, Palette.BONE[4]);
                }
            });
            y += tall + 2;
        }
        buttons.still();
        buttons.text("back", "Back", left + 11, h - 22, this::back);
        if (fromTitle) {
            String again = forgotten ? "All hints will show again" : "Show all hints again";
            buttons.text("hints", again, left + width - 11 - PixelFont.width(again), h - 22, this::forget).enabled(!forgotten);
        }
    }

    private void open(Page p) {
        if (page != p) {
            page = p;
            buttons.toTop();
        }
    }

    private void forget() {
        services.settings().hints = true;
        services.saveSettings();
        try {
            services.saves().save(services.saves().load().profile().withHints(Set.of()));
            forgotten = true;
        } catch (IOException e) {
            services.screens().push(new ConfirmScreen(services, "Not saved", Texts.message("msg.save_failed"), "Fine", () -> services.screens().pop()));
        }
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
        c.text("How to play", left + 2, 6, Palette.EMBER[5], 2);
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
