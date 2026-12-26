package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.CommissionView;
import io.worxbend.lodeember.core.api.FeatView;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunPhase;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.api.RunSummary;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.Feats;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The end of a run on paper: what it brought and what it cost. Counts up, unless the player is in a hurry. */
public final class SummaryScreen extends UiScreen {
    /** A key skips the counting from here on. */
    private static final int DEAF = 30;
    private static final int LINE_TICKS = 9;
    private static final int STAMP_TICKS = 24;

    /**
     * All the screen needs, copied so that the run can go.
     *
     * @param lost what was in the bag of a failed run
     * @param damageTaken the assist, 1 for none
     * @param next what to buy or save for, see {@link Goals#next}, or null
     * @param crate the sealed crate is among the lost
     * @param own the one thing in hand that can hurt its owner, see {@link Causes#own}
     * @param goals commissions of the guild done in this run, by name
     * @param share how much of what {@code next} asks for is there, 0 to 1
     * @param feats as they stand now
     * @param marks numbers of the run, see {@link RunView#marks}
     */
    record Outcome(RunPhase end, RunSpec spec, RunSummary summary, Map<String, Integer> lost, Map<String, Integer> vault, long ticks,
            String own, String next, float damageTaken, boolean crate, List<String> goals, float share, List<FeatView> feats,
            Map<String, Integer> marks) {
        static Outcome of(Run run) {
            Map<String, Integer> gone = new HashMap<>();
            Map<String, Integer> crate = crateLost(run);
            if (run.phase() != RunPhase.EXTRACTED) {
                gone.putAll(run.bag().contents());
                crate.forEach((ore, n) -> gone.merge(ore, n, Integer::sum));
            }
            return new Outcome(run.phase(), run.spec(), run.summary(), Map.copyOf(gone), Map.copyOf(run.profile().bank()), run.tick(),
                    Causes.own(run.player()), Goals.next(run.profile()), run.damageTaken(), !crate.isEmpty(),
                    run.commissions().stream().filter(CommissionView::finished).map(CommissionView::name).toList(),
                    Goals.share(run.profile()), run.feats(), run.marks());
        }

        /** The sealed crate goes with whoever dies, or leaves from anywhere but the base. */
        static Map<String, Integer> crateLost(RunView run) {
            Body b = run.player().body();
            boolean safe = run.phase() == RunPhase.EXTRACTED || run.phase() == RunPhase.ABANDONED && run.layout().inBase(b.centerX(), b.footY());
            return safe ? Map.of() : run.crate();
        }

        /** Shown once the last thing in the mountain is dead on its hardest day. */
        boolean finale() {
            return end == RunPhase.EXTRACTED && spec.contractId().equals("msn.queen") && spec.hazard() >= 3;
        }
    }

    static final List<String> ORDER = Resources.ALL.all().stream().map(ResourceDef::id).toList();

    /** A feat this far along that the run moved is worth a word. */
    private static final float NEARLY = 0.6f;
    private static final int LINE = 11;

    /** @param best more than in any expedition before */
    private record Row(String name, int count, int rgb, boolean best) {}

    /** Something done in this run, or with a share something still to do. */
    private record Note(Glyph glyph, String text, int rgb, float share) {}

    private final Outcome out;
    private final List<Row> rows = new ArrayList<>();
    private int shown;

    SummaryScreen(Services services, Outcome out) {
        super(services);
        this.out = out;
        method("Drilled", "DRILLED");
        method("Melted", "MELTED");
        method("Blasted", "BLASTED");
        method("Bore rigs", "RIG");
        method("Shot loose", "SHOT");
        if (out.summary().unitsLost() > 0) {
            rows.add(new Row("Burnt or eaten", out.summary().unitsLost(), Palette.FLESH[3], false));
        }
        rows.add(new Row("Brought to the Vault", out.summary().banked(), Palette.FUNGUS[2], best("home")));
        rows.add(new Row("Kills", out.summary().kills(), Palette.INK[1], best("kills")));
        mark("Best chain", "chain");
        mark("Veins cleared", "veins");
        mark("Overtime shifts", "shifts");
        services.audio().music("mus.title", out.end() == RunPhase.EXTRACTED ? 1 : 0);
        services.audio().ambience(null);
    }

    private boolean best(String mark) {
        return out.marks().containsKey("best." + mark);
    }

    private void mark(String name, String key) {
        int n = out.marks().getOrDefault(key, 0);
        if (n > 0) {
            rows.add(new Row(name, n, Palette.INK[1], best(key)));
        }
    }

    private void method(String name, String key) {
        int n = out.summary().unitsByMethod().getOrDefault(key, 0);
        if (n > 0) {
            rows.add(new Row(name, n, Palette.INK[1], false));
        }
    }

    private boolean counted() {
        return shown > rows.size() * LINE_TICKS + out.summary().seals() * STAMP_TICKS + 10;
    }

    @Override
    void layout(int w, int h) {
        if (counted()) {
            boolean compact = w < 400;
            int y = h - (compact ? 14 : 22);
            String go = out.finale() ? "Go home" : "Next contract";
            buttons.primary("next", go, w / 2 + 14, y, () -> services.screens().show(out.finale() ? new EndingScreen(services, out.ticks())
                    : TitleScreen.play(services)));
            buttons.text("title", "Title", w / 2 - 14 - PixelFont.width("Title"), y, this::back);
            if (buttons.focus() == null) {
                buttons.focus("next");
            }
        }
    }

    @Override
    void back() {
        if (counted()) {
            services.screens().show(new TitleScreen(services));
        }
    }

    @Override
    public void tick(InputState in) {
        shown++;
        if (!counted()) {
            if (shown > DEAF && in.fresh() != 0) {
                shown = 100_000;
                in.spend();
            } else {
                sounds();
            }
        }
        super.tick(in);
    }

    private void sounds() {
        int counting = rows.size() * LINE_TICKS;
        if (shown <= counting && shown % LINE_TICKS == 0) {
            services.audio().ui("sfx.bank_tick");
        } else if (shown > counting && (shown - counting) % STAMP_TICKS == 0 && (shown - counting) / STAMP_TICKS <= out.summary().seals()) {
            services.audio().ui("sfx.stamp");
        }
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 1);
        c.dim(out.end() == RunPhase.EXTRACTED ? Palette.EMBER[1] : Palette.SLATE[1], 0.35f);
    }

    @Override
    void paint(Canvas c) {
        boolean compact = c.w() < 400;
        String title = switch (out.end()) {
            case EXTRACTED -> "Contract fulfilled";
            case FAILED -> "Lost in the deep";
            default -> "Expedition left";
        };
        c.labelCentered(title, c.w() / 2f, compact ? 5 : 12, out.end() == RunPhase.EXTRACTED ? Palette.EMBER[5] : Palette.BONE[4], 2);
        int w = Math.min(330, c.w() - 16);
        int x = (c.w() - w) / 2;
        int y = compact ? 26 : 38;
        int h = c.h() - y - (compact ? 23 : 34);
        c.fill(x + 3, y + 3, w, h, Palette.INK[0], 0.6f);
        c.fill(x, y, w, h, Palette.BONE[4], 1);
        c.frame(x, y, w, h, Palette.BONE[2]);
        c.text(ContractTypes.ALL.get(out.spec().contractId()).name() + ", tier " + out.spec().tier()
                + (out.spec().hazard() > 1 ? ", Hazard " + out.spec().hazard() : ""), x + 8, y + 6, Palette.LEATHER[3]);
        c.textRight(Texts.clock(out.ticks() / 60f), x + w - 8, y + 6, Palette.LEATHER[3]);
        c.fill(x + 8, y + 17, w - 16, 1, Palette.BONE[2], 1);
        int column = w / 2 - 14;
        int step = compact ? 10 : 12;
        boolean won = out.end() == RunPhase.EXTRACTED;
        boolean dead = out.summary().killedBy() != null;
        // What comes next, or what the end came from, always has its place, if need be instead of how the ore was won.
        int kept = won ? advised(column).size() * 10 + 7 : dead ? causeHeight(column) : 0;
        int room = (h - 18 - kept - 25) / step;
        List<Row> table = shown(compact, room);
        for (int i = 0; i < table.size(); i++) {
            float progress = Math.clamp((shown - i * LINE_TICKS) / (float) LINE_TICKS, 0, 1);
            if (progress > 0) {
                Row r = table.get(i);
                c.text(r.name(), x + 8, y + 23 + i * step, Palette.INK[1]);
                String count = Integer.toString(Math.round(r.count() * progress));
                c.textRight(count, x + 8 + column, y + 23 + i * step, r.rgb());
                if (r.best() && progress == 1) {
                    best(c, x + 8 + column - PixelFont.width(count) - 6, y + 23 + i * step);
                }
            }
        }
        int right = x + w / 2 + 8;
        int row = y + 23;
        if (won) {
            row = list(c, "Reward", out.summary().reward().units(), right, row, x + w - 8, Palette.FUNGUS[2]) + 5;
        } else if (!out.lost().isEmpty()) {
            row = list(c, out.crate() ? "Lost: the bag and the crate" : "Lost with the bag", out.lost(), right, row, x + w - 8, Palette.FLESH[3]) + 5;
        }
        row = list(c, won ? "In the Vault" : "Safe in the Vault", out.vault(), right, row, x + w - 8, Palette.INK[1]);
        int floor = y + h - (won ? compact ? 28 : 34 : 5);
        if (!won) {
            floor = next(c, right, row, floor, x + w - 8 - right);
        }
        boolean noted = notes(c, right, row + (compact ? 0 : 5), x + w - 8 - right, floor);
        int y1 = y + 25 + (counted() ? table.size() : 0) * step;
        if (counted() && dead) {
            y1 = cause(c, x + 8, y1, column);
        }
        String assist = assist(out.damageTaken(), services.settings().speed());
        String seed = "Seed " + out.spec().seed();
        String foot = assist == null ? seed : seed + "   " + assist;
        c.text(PixelFont.width(foot) > column ? PixelFont.fit(assist == null ? seed : assist, column) : foot, x + 8, y + h - 13, Palette.LEATHER[3]);
        if (counted()) {
            List<String> lines = advised(column);
            int line = y + h - 18 - lines.size() * 10;
            // A cause of death says more than general advice.
            boolean advise = line >= y1 && !lines.isEmpty();
            if (!noted && !won && !advise) {
                // Large text after a loss: the right side is full, but something may fit below the cause.
                notes(c, x + 8, y1 + 2, column, y + h - 15);
            }
            for (String l : advise ? lines : List.<String>of()) {
                c.text(l, x + 8, line, Palette.EMBER[2]);
                line += 10;
            }
            if (won && out.next() != null) {
                progress(c, x + 8, y + h - 18, column, out.share());
            }
        }
        stamps(c, right, y + h - (compact ? 28 : 34));
    }

    /** The next goal, at the bottom, for a run that did not end well. Returns where it begins. */
    private int next(Canvas c, int x, int above, int bottom, int width) {
        List<String> lines = out.next() == null ? List.of() : PixelFont.wrap(out.next(), width);
        int top = bottom - lines.size() * 10 - 4;
        if (lines.isEmpty() || top < above) {
            return bottom;
        }
        for (int i = 0; i < lines.size(); i++) {
            c.text(lines.get(i), x, top + i * 10, Palette.EMBER[2]);
        }
        progress(c, x, bottom - 4, width, out.share());
        return top - 2;
    }

    /** Commissions and feats of this run, then the feat that is nearly done, as far as there is room. True if there was any. */
    private boolean notes(Canvas c, int x, int top, int width, int bottom) {
        int y = top;
        for (Note n : notes(out)) {
            if (y + (n.share() > 0 ? LINE + 1 : 9) > bottom) {
                break;
            }
            if (n.glyph() != null) {
                c.glyph(n.glyph(), x, y);
            }
            int from = n.glyph() == null ? 0 : 11;
            // The mark says what it is, if there is no room for the word.
            String text = PixelFont.width(n.text()) > width - from && n.share() == 0 ? n.text().substring(n.text().indexOf(' ') + 1) : n.text();
            c.text(PixelFont.fit(text, width - from), x + from, y, n.rgb());
            if (n.share() > 0) {
                progress(c, x, y + 10, width, n.share());
            }
            y += LINE;
        }
        return y > top;
    }

    private static List<Note> notes(Outcome out) {
        List<Note> all = new ArrayList<>();
        out.goals().stream().limit(3).forEach(g -> all.add(new Note(Glyph.CHECK, "Commission: " + g, Palette.FUNGUS[2], 0)));
        // The proudest first: there may be more than there is room for.
        List<FeatView> fresh = out.feats().stream().filter(FeatView::fresh)
                .sorted(Comparator.comparing((FeatView v) -> Feats.ALL.get(v.id()).grade()).reversed()).toList();
        int named = fresh.size() > 3 ? 2 : fresh.size();
        fresh.subList(0, named).forEach(v -> all.add(new Note(Glyph.SEAL, "Feat: " + Feats.ALL.get(v.id()).name(), Palette.FUNGUS[2], 0)));
        if (named < fresh.size()) {
            all.add(new Note(Glyph.SEAL, fresh.size() - named + " more feats", Palette.FUNGUS[2], 0));
        }
        FeatView near = nearly(out.feats());
        if (near != null) {
            all.add(new Note(null, Feats.ALL.get(near.id()).name() + ": " + FeatsScreen.count(near), Palette.LEATHER[3], near.share()));
        }
        return all;
    }

    /** The feat nearest to done that this run brought closer, or null. */
    static FeatView nearly(List<FeatView> feats) {
        return FeatsScreen.nearest(feats).stream().filter(v -> v.moved() && v.share() >= NEARLY).findFirst().orElse(null);
    }

    /** A thin bar on paper. */
    private static void progress(Canvas c, int x, int y, int w, float share) {
        c.fill(x, y, w, 2, Palette.BONE[2], 1);
        c.fill(x, y, Math.round(w * Math.clamp(share, 0, 1)), 2, Palette.EMBER[3], 1);
    }

    /** The stamp beside a number that no earlier expedition reached, ending at x. */
    private static void best(Canvas c, int x, int y) {
        int w = PixelFont.width("Best") + 6;
        c.fill(x - w, y - 2, w, 11, Palette.FUNGUS[2], 1);
        c.text("Best", x - w + 3, y, Palette.BONE[5]);
    }

    /** "Assist: damage 50%, speed 80%", or null if none was used. */
    static String assist(float damage, float speed) {
        List<String> parts = new ArrayList<>();
        if (damage < 0.995f) {
            parts.add("damage " + Math.round(damage * 100) + "%");
        }
        if (speed < 0.995f) {
            parts.add("speed " + Math.round(speed * 100) + "%");
        }
        return parts.isEmpty() ? null : "Assist: " + String.join(", ", parts);
    }

    /** The last ones that fit: what was brought home and killed, and the marks. With large text a death leaves room for no more than one mark. */
    private List<Row> shown(boolean compact, int room) {
        List<Row> some = rows;
        if (compact) {
            int marks = rows.size() - marksFrom();
            Row extra = marks == 0 ? null : rows.subList(marksFrom(), rows.size()).stream().filter(Row::best).findFirst().orElse(rows.get(marksFrom()));
            some = new ArrayList<>(rows.subList(0, marksFrom()));
            if (extra != null && room > 2) {
                some.add(extra);
            }
        }
        int most = Math.max(2, room);
        return some.subList(Math.max(0, some.size() - most), some.size());
    }

    private int marksFrom() {
        int i = 0;
        while (!rows.get(i++).name().equals("Kills")) {
            // Kills are always there.
        }
        return i;
    }

    private List<String> advised(int column) {
        String advice = advice(out);
        // After a loss the next goal stands on the right already.
        boolean told = advice != null && out.end() != RunPhase.EXTRACTED && out.next() != null && advice.startsWith(out.next());
        return advice == null || told ? List.of() : PixelFont.wrap(advice, column);
    }

    /** What did it, what helps against it, and what hurt most. Returns where it ends. */
    private int cause(Canvas c, int x, int y, int width) {
        String by = out.summary().killedBy();
        int row = y;
        for (String l : PixelFont.wrap(Causes.death(by, out.own()), width)) {
            c.text(l, x, row, Palette.FLESH[3]);
            row += 10;
        }
        for (String l : PixelFont.wrap(Causes.of(by).counter(), width)) {
            c.text(l, x, row, Palette.INK[1]);
            row += 10;
        }
        row += 2;
        for (String l : PixelFont.wrap("Most damage: " + Causes.most(out.summary().hurtBy(), 3), width)) {
            c.text(l, x, row, Palette.LEATHER[3]);
            row += 10;
        }
        return row;
    }

    private int causeHeight(int width) {
        String by = out.summary().killedBy();
        return 12 + 10 * (PixelFont.wrap(Causes.death(by, out.own()), width).size() + PixelFont.wrap(Causes.of(by).counter(), width).size()
                + PixelFont.wrap("Most damage: " + Causes.most(out.summary().hurtBy(), 3), width).size());
    }

    private static String advice(Outcome out) {
        return advice(out.end(), out.spec(), out.summary().banked(), out.next(), out.lost().values().stream().mapToInt(i -> i).sum());
    }

    /** One thing to do differently, or to do next. Null after a win with nothing left to build. */
    static String advice(RunPhase end, RunSpec spec, int banked, String next, int lost) {
        if (end == RunPhase.EXTRACTED) {
            return spec.firstRun() && next != null ? "Well done. " + next : next;
        }
        if (banked == 0) {
            return lost == 0 ? "Stay close to the shaft at first. The contract waits for you."
                    : "Bank earlier: at 40 ore wake a gate, go home and step on the Vault pad.";
        }
        return next != null && next.startsWith("You can afford") ? next + ". Buy it first thing next time." : "Every banked bag makes the next run easier.";
    }

    /** Amounts in a grid of three columns. Returns where it ends. */
    private static int list(Canvas c, String title, Map<String, Integer> units, int x, int y, int right, int rgb) {
        c.text(title, x, y, Palette.LEATHER[3]);
        int row = y + 11;
        List<Map.Entry<String, Integer>> held = units.entrySet().stream().filter(e -> e.getValue() > 0 && Resources.ALL.has(e.getKey()))
                .sorted(Comparator.comparingInt(e -> ORDER.indexOf(e.getKey()))).toList();
        if (held.isEmpty()) {
            c.text("Nothing", x, row, Palette.LEATHER[3]);
            return row + 11;
        }
        int column = (right - x) / 3;
        for (int i = 0; i < held.size(); i++) {
            int at = x + i % 3 * column;
            int line = row + i / 3 * 11;
            c.fill(at - 1, line - 1, 9, 9, Palette.BONE[1], 1);
            c.glyph(Glyph.ofResource(held.get(i).getKey()), at, line);
            c.text(held.get(i).getValue().toString(), at + 11, line, rgb);
        }
        return row + (held.size() + 2) / 3 * 11;
    }

    /** Guild Seals come down one by one, large at first. */
    private void stamps(Canvas c, int x, int y) {
        int counting = rows.size() * LINE_TICKS;
        for (int i = 0; i < out.summary().seals(); i++) {
            int since = shown - counting - (i + 1) * STAMP_TICKS + 5;
            if (since < 0) {
                continue;
            }
            int size = services.settings().reduceMotion || since > 5 ? 0 : 5 - since;
            int cx = x + 14 + i * 32;
            int cy = y + 12;
            int r = 12 + size;
            for (int dy = -r; dy <= r; dy++) {
                int half = (int) Math.sqrt(r * r - dy * dy);
                c.fill(cx - half, cy + dy, 2 * half + 1, 1, Math.abs(dy) > r - 2 ? Palette.EMBER[2] : Palette.EMBER[3], 1);
            }
            c.fill(cx - r + 3, cy, 2 * r - 5, 1, Palette.EMBER[2], 1);
            c.fill(cx - 5, cy - 5, 11, 11, Palette.EMBER[2], 1);
            c.glyph(Glyph.SEAL, cx - 3, cy - 3);
        }
    }
}
