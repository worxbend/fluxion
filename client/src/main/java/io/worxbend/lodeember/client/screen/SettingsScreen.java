package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.Input.Keys;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.client.input.InputState;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Five tabs of rows. Everything applies at once and is saved when the screen closes. */
final class SettingsScreen extends UiScreen {
    private enum Tab {
        VIDEO("Video"), SOUND("Sound"), CONTROLS("Controls"), ACCESS("Accessibility"), ASSISTS("Assists");

        final String title;

        Tab(String title) {
            this.title = title;
        }
    }

    static final int[] RETICLES = {Palette.BONE[5], Palette.EMBER[5], Palette.FUNGUS[5], Palette.WATER[5], Palette.BLAST[4]};
    private static final String[] RETICLE_NAMES = {"Bone", "Ember", "Green", "Cyan", "Pink"};
    private static final String[] SIZES = {"Small", "Normal", "Large"};
    private static final int ROW = 14;
    /** From the right edge of a row to where its value begins, and the length of a bar. */
    private static final int VALUE = 110;
    private static final int BAR = 70;

    private Tab tab;
    /** The binding that waits for a key, or null. */
    private Action asking;
    private int askingSlot;
    /** The question has been open for a tick. */
    private boolean waited;
    private int left;
    private int width;
    private int next;

    SettingsScreen(Services services) {
        this(services, "VIDEO");
    }

    SettingsScreen(Services services, String tab) {
        super(services);
        this.tab = Tab.valueOf(tab);
        buttons.focus("tab." + this.tab);
    }

    @Override
    void layout(int w, int h) {
        width = Math.min(360, w - 28);
        left = (w - width) / 2;
        int tabX = left + 6;
        for (Tab t : Tab.values()) {
            int tabW = PixelFont.width(t.title) + (w < 400 ? 7 : 12);
            buttons.add("tab." + t, tabX, 30, tabW, 14, () -> choose(t)).plain().paint((c, x, y, on) -> {
                boolean open = t == tab;
                c.fill(x, y, tabW, 14, open ? Palette.BRASS[1] : Palette.INK[2], 1);
                c.text(t.title, x + (w < 400 ? 4 : 6), y + 4, open || on ? Palette.BONE[5] : Palette.BONE[3]);
                if (on) {
                    c.focus(x, y, tabW, 14);
                }
            });
            tabX += tabW + (w < 400 ? 2 : 4);
        }
        buttons.scroll(left + 6, 50, width - 16, h - 50 - 30, 0);
        next = 2;
        switch (tab) {
            case VIDEO -> video();
            case SOUND -> sound();
            case CONTROLS -> controls();
            case ACCESS -> accessibility();
            case ASSISTS -> assists();
        }
        buttons.still();
        buttons.text("back", "Back", left + 11, h - 22, this::back);
    }

    private void choose(Tab t) {
        if (tab != t) {
            tab = t;
            buttons.toTop();
        }
    }

    private void video() {
        Settings s = services.settings();
        toggle("Fullscreen (F11)", s.fullscreen, v -> s.fullscreen = v);
        toggle("Wait for the screen (vsync)", s.vsync, v -> s.vsync = v);
        toggle("Simple light, for slow machines", s.lowLight, v -> s.lowLight = v);
        percent("Screen shake", s.shake, 0, v -> s.shake = v);
        toggle("Damage numbers", s.damageNumbers, v -> s.damageNumbers = v);
        choice("Reticle size", SIZES, s.reticleSize, v -> s.reticleSize = v);
        choice("Reticle colour", RETICLE_NAMES, s.reticleColor, v -> s.reticleColor = v);
    }

    private void sound() {
        Settings s = services.settings();
        volume("Everything", s.volume, v -> s.volume = v, () -> 1);
        volume("Effects", s.effectsVolume, v -> s.effectsVolume = v, () -> 1);
        volume("Music", s.musicVolume, v -> s.musicVolume = v, () -> s.musicVolume / Math.max(0.05f, s.effectsVolume));
        volume("Ambience", s.ambienceVolume, v -> s.ambienceVolume = v, () -> s.ambienceVolume / Math.max(0.05f, s.effectsVolume));
        toggle("Same sound in both ears (mono)", s.mono, v -> s.mono = v);
        toggle("Captions for warning sounds", s.captions, v -> s.captions = v);
    }

    private void accessibility() {
        Settings s = services.settings();
        choice("Text size", new String[] {"Normal", "Large"}, s.largeText ? 1 : 0, v -> s.largeText = v == 1);
        toggle("Fewer flashes", s.reduceFlashes, v -> s.reduceFlashes = v);
        toggle("Less motion", s.reduceMotion, v -> s.reduceMotion = v);
        percent("Screen shake", s.shake, 0, v -> s.shake = v);
        toggle("Brighter caves", s.brighterCaves, v -> s.brighterCaves = v);
        toggle("Outline enemies", s.outlineEnemies, v -> s.outlineEnemies = v);
        toggle("Outline ore", s.outlineOre, v -> s.outlineOre = v);
        percent("Panel opacity", s.panelOpacity, 0.6f, v -> s.panelOpacity = v);
        press("Drill", s.drill, v -> s.drill = v);
        press("Jetpack", s.jetpack, v -> s.jetpack = v);
        press("Fire", s.fire, v -> s.fire = v);
        toggle("Captions for warning sounds", s.captions, v -> s.captions = v);
        toggle("Hints", s.hints, v -> s.hints = v);
        choice("Reticle size", SIZES, s.reticleSize, v -> s.reticleSize = v);
        choice("Reticle colour", RETICLE_NAMES, s.reticleColor, v -> s.reticleColor = v);
    }

    private void assists() {
        Settings s = services.settings();
        paragraph("Nothing is locked or lost by using these.", Palette.BRASS[4]);
        percent("Damage taken", s.damage(), Settings.LEAST_DAMAGE, 0.1f, v -> s.damageTaken = v);
        paragraph("From lava, fire, falls of rock and everything that bites. Counts from the next expedition.", Palette.BONE[3]);
        percent("Game speed", Math.max(Settings.LEAST_SPEED, s.gameSpeed), Settings.LEAST_SPEED, 0.1f, v -> s.gameSpeed = v);
        paragraph("Slows everything down, you as well. Counts at once.", Palette.BONE[3]);
    }

    private void paragraph(String text, int rgb) {
        for (String line : PixelFont.wrap(text, width - 28)) {
            buttons.note(left + 8, next, width - 20, PixelFont.LINE, (c, x, y, _) -> c.text(line, x + 4, y + 2, rgb));
            next += PixelFont.LINE;
        }
        next += 6;
    }

    private void press(String name, Settings.Press now, Consumer<Settings.Press> set) {
        choice(name, new String[] {"Hold", "Toggle"}, now.ordinal(), v -> set.accept(Settings.Press.values()[v]));
    }

    private void toggle(String name, boolean on, Consumer<Boolean> set) {
        row(name, () -> set.accept(!on), _ -> set.accept(!on), null, (c, x, y) -> {
            c.frame(x + 1, y + 2, 9, 9, Palette.BRASS[3]);
            if (on) {
                c.fill(x + 3, y + 4, 5, 5, Palette.EMBER[5], 1);
            }
            c.text(on ? "On" : "Off", x + 15, y + 3, on ? Palette.BONE[5] : Palette.BONE[3]);
        });
    }

    private void choice(String name, String[] values, int at, Consumer<Integer> set) {
        IntConsumer turn = d -> set.accept(Math.floorMod(at + d, values.length));
        row(name, () -> turn.accept(1), turn, (x, first) -> {
            // The arrow on the left goes back, everything else goes on.
            if (!first || x < -4 || x >= 9) {
                return false;
            }
            turn.accept(-1);
            services.audio().ui("sfx.ui_move");
            return true;
        }, (c, x, y) -> {
            c.text("<", x, y + 3, Palette.BRASS[4]);
            c.text(values[at], x + 10, y + 3, Palette.BONE[5]);
            c.text(">", x + 14 + PixelFont.width(values[at]), y + 3, Palette.BRASS[4]);
        });
    }

    /** A volume lets itself be heard. @param loud gain that makes an effect as loud as what the row is about */
    private void volume(String name, float now, Consumer<Float> set, Supplier<Number> loud) {
        percent(name, now, 0, v -> {
            if (Math.abs(v - now) > 1e-4) {
                set.accept(v);
                services.audio().play("sfx.pickup", Math.min(1, loud.get().floatValue()), 0, 1);
            }
        });
    }

    private void percent(String name, float now, float least, Consumer<Float> set) {
        percent(name, now, least, 0.05f, set);
    }

    /** Keys go in steps of a tenth between {@code least} and 1, the mouse sets the value under it in steps of {@code fine}. */
    private void percent(String name, float now, float least, float fine, Consumer<Float> set) {
        row(name, () -> set.accept(now >= 0.999f ? least : step(now, 1, least)), d -> set.accept(step(now, d, least)), (x, first) -> {
            if (first && (x < -4 || x > BAR + 6)) {
                return false;
            }
            float v = onBar(x, least, fine);
            if (Math.abs(v - now) > 1e-4) {
                set.accept(v);
            }
            return true;
        }, (c, x, y) -> {
            c.fill(x, y + 5, 70, 4, Palette.INK[2], 1);
            c.fill(x, y + 5, 70 * (now - least) / (1 - least), 4, Palette.EMBER[4], 1);
            c.fill(x + 69 * (now - least) / (1 - least), y + 3, 2, 8, Palette.BONE[5], 1);
            c.text(Math.round(now * 100) + "%", x + 77, y + 3, Palette.BONE[5]);
        });
    }

    /** The value at a place on a bar, in whole steps. */
    static float onBar(float x, float least, float fine) {
        float v = least + Math.clamp(x / BAR, 0, 1) * (1 - least);
        return Math.clamp(Math.round(v / fine) * fine, least, 1);
    }

    static float step(float now, int by, float least) {
        return Math.clamp((Math.round(now * 10) + by) / 10f, least, 1);
    }

    private interface Value {
        void draw(Canvas c, float x, float y);
    }

    /** @param pointer gets x from where the value is drawn; may be null */
    private void row(String name, Runnable act, IntConsumer adjust, Buttons.Pointer pointer, Value value) {
        int w = width - 20;
        Buttons.Pointer inside = pointer == null ? null : (x, first) -> pointer.at(x - (w - VALUE), first);
        buttons.add(tab + "." + name, left + 8, next, w, ROW, act).adjust(adjust).pointer(inside).paint((c, x, y, on) -> {
            c.fill(x, y, w, ROW, on ? Palette.INK[3] : Palette.INK[2], on ? 1 : 0.4f);
            c.text(name, x + 4, y + 3, on ? Palette.BONE[5] : Palette.BONE[4]);
            value.draw(c, x + w - VALUE, y);
        });
        next += ROW + 2;
    }

    private void controls() {
        int w = width - 20;
        int cell = 72;
        Bindings bindings = services.bindings();
        for (Action a : Action.values()) {
            if (a == Action.MENU_UP) {
                heading("In menus. Arrows, Enter and Esc always work");
            }
            int y0 = next;
            List<Action> clash = bindings.conflicts(a);
            buttons.note(left + 8, y0, w, ROW, (c, x, y, _) -> {
                c.fill(x, y, w, ROW, Palette.INK[2], 0.4f);
                c.text(PixelFont.fit(a.title, w - 2 * cell - 14), x + 4, y + 3, clash.isEmpty() ? Palette.BONE[4] : Palette.FLESH[5]);
            });
            if (!clash.isEmpty()) {
                String same = "Same key as " + clash.stream().map(SettingsScreen::brief).collect(Collectors.joining(", "));
                buttons.note(left + 8, y0 + ROW, w, 11, (c, x, y, _) -> c.text(PixelFont.fit(same, w - 14), x + 10, y + 1, Palette.FLESH[5]));
            }
            for (int slot = 0; slot < 2; slot++) {
                int s = slot;
                int[] codes = bindings.codes(a);
                boolean waits = asking == a && askingSlot == s;
                buttons.add(a + "." + s, left + 8 + w - (2 - s) * (cell + 2), y0, cell, ROW, () -> ask(a, s)).paint((c, x, y, on) -> {
                    c.fill(x, y, cell, ROW, on ? Palette.INK[3] : Palette.INK[2], 1);
                    if (waits) {
                        c.text("Press a key", x + 5, y + 3, Palette.EMBER[5]);
                    } else if (s < codes.length) {
                        Rich.cap(c, codes[s], x + 5, y + 3);
                    } else {
                        c.text("-", x + 5, y + 3, Palette.BONE[2]);
                    }
                });
            }
            next += ROW + 2 + (clash.isEmpty() ? 0 : 11);
        }
        next += 4;
        buttons.add("reset", left + 8, next, w, ROW, bindings::reset).paint((c, x, y, on) -> {
            c.fill(x, y, w, ROW, on ? Palette.INK[3] : Palette.INK[2], 1);
            c.text("Back to the standard controls", x + 4, y + 3, on ? Palette.BONE[5] : Palette.BONE[4]);
        });
        next += ROW + 2;
    }

    /** "Jump" for "Jump, jetpack". */
    private static String brief(Action a) {
        return a.title.split(",")[0];
    }

    private void heading(String text) {
        buttons.note(left + 8, next + 4, width - 20, ROW, (c, x, y, _) -> c.text(text, x, y + 3, Palette.BRASS[4]));
        next += ROW + 6;
    }

    private void ask(Action a, int slot) {
        asking = a;
        askingSlot = slot;
    }

    @Override
    boolean takesAllKeys() {
        return asking != null;
    }

    @Override
    void update(InputState in) {
        if (asking != null) {
            int code = in.fresh();
            // In the first tick the key that opened the question is still the fresh one.
            if (code != 0 && waited) {
                bind(code);
            }
            waited = asking != null;
            return;
        }
        String at = buttons.focus();
        if ((in.pressedKey(Keys.FORWARD_DEL) || in.pressedKey(Keys.BACKSPACE)) && tab == Tab.CONTROLS && at != null && at.contains(".")) {
            for (Action a : Action.values()) {
                for (int slot = 0; slot < 2; slot++) {
                    if (at.equals(a + "." + slot)) {
                        services.audio().ui(services.bindings().clear(a, slot) ? "sfx.ui_ok" : "sfx.ui_deny");
                    }
                }
            }
        }
    }

    private void bind(int code) {
        if (code != Keys.ESCAPE || asking == Action.PAUSE) {
            Action a = asking;
            int slot = askingSlot;
            List<Action> others = services.bindings().others(a, code);
            if (others.isEmpty()) {
                services.bindings().set(a, slot, code);
                services.audio().ui("sfx.ui_ok");
            } else {
                services.audio().ui("sfx.ui_deny");
                services.screens().push(new KeyTakenScreen(services, a, slot, code, others.getFirst()));
            }
        } else {
            services.audio().ui("sfx.ui_back");
        }
        asking = null;
    }

    @Override
    void back() {
        services.saveSettings();
        close();
    }

    @Override
    void backdrop(Canvas c) {
        c.dim(Palette.INK[0], 0.7f);
    }

    @Override
    void paint(Canvas c) {
        c.panel(left, 24, width, c.h() - 24 - 28);
        c.text("Settings", left + 2, 4, Palette.EMBER[5], 2);
        if (tab == Tab.CONTROLS) {
            String help = asking != null ? "Esc keeps the old key" : "Delete empties a place";
            c.textRight(help, left + width - 2, c.h() - 22, Palette.BONE[3]);
        }
    }

    @Override
    public boolean overlay() {
        return true;
    }
}
