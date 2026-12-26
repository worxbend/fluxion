package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.client.render.MaterialColors;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.GateView;
import io.worxbend.lodeember.core.api.Marker;
import io.worxbend.lodeember.core.api.Prop;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.cell.Cell;
import io.worxbend.lodeember.core.cell.CellWorld;
import io.worxbend.lodeember.core.cell.Mat;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.gen.Variants;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.phys.Body;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;

/** What has been explored, one px for eight. Opened from a powered gate it is also where the journey goes. */
final class MapScreen extends UiScreen {
    static final int SCALE = 8;
    /** Map px within which the pointer means a thing. */
    private static final int SAME = 7;
    static final List<String> LEGEND = List.of("You", "Gate with power", "Gate asleep", "Contract", "New vein", "Home", "Cache", "Shrine",
            "Your mark");

    private final Run run;
    private final PlayScreen play;
    /** The gate the player stands on, or null for a look only. */
    private final String from;
    private final Texture picture;
    private final int mapW;
    private final int mapH;
    private int viewX;
    private int viewY;
    private int viewW;
    private int viewH;
    private float scroll;
    private float pointerX;
    private float pointerY;
    private boolean placed;

    /** @param travel to choose where the gate under the player leads, else only to look */
    MapScreen(Services services, PlayScreen play, boolean travel) {
        super(services);
        this.play = play;
        run = play.run();
        from = travel && run.focus() != null ? run.focus().ref() : null;
        mapW = run.world().w / SCALE;
        mapH = run.world().h / SCALE;
        picture = paintWorld(run.world(), play);
    }

    /** Something with a name on the map. @param dim nothing left to do there */
    record Thing(Glyph glyph, String name, int x, int y, boolean dim) {
        String said(int ground) {
            int depth = y - ground;
            return name + (depth <= 0 ? "" : ", " + depth + " m deep");
        }
    }

    /** The sign of a find, or null if the prop is none. */
    static Glyph sign(Prop p) {
        return switch (p.type()) {
            case "poi.cache" -> Glyph.CACHE;
            case "poi.shrine" -> Glyph.SHRINE;
            default -> null;
        };
    }

    static boolean used(Prop p) {
        return "open".equals(p.state());
    }

    /** Everything that is shown, in the order it is painted. */
    static List<Thing> things(RunView run, BiPredicate<Integer, Integer> explored) {
        List<Thing> all = new ArrayList<>();
        for (Prop p : run.props()) {
            if (sign(p) != null && explored.test(p.x(), p.y() - 4)) {
                String name = p.type().equals("poi.cache") ? "Cache" : "Shrine";
                all.add(new Thing(sign(p), used(p) ? name + ", used" : name, p.x(), p.y(), used(p)));
            }
        }
        for (GateView g : run.gates()) {
            if (visible(g, run)) {
                String name = g.id().equals("gate.base") ? "Gate at the base" : g.dead() ? "Gate, dead" : g.powered() ? "Gate with power" : "Gate asleep";
                all.add(new Thing(Glyph.GATE, name, g.x(), g.y(), g.dead()));
            }
        }
        for (Marker m : run.markers()) {
            all.add(switch (m.type()) {
                case "home" -> new Thing(Glyph.HOME, "Home, the Ascender", m.x(), m.y(), false);
                case "vein" -> new Thing(Glyph.VEIN, "New vein", m.x(), m.y(), false);
                default -> new Thing(Glyph.TARGET, "Contract", m.x(), m.y(), false);
            });
        }
        return all;
    }

    private static Texture paintWorld(CellWorld world, PlayScreen eyes) {
        MaterialColors colors = new MaterialColors();
        int w = world.w / SCALE;
        int h = world.h / SCALE;
        Pixmap p = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        p.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int wx = x * SCALE;
                int wy = y * SCALE;
                if (!eyes.explored(wx + SCALE / 2, wy + SCALE / 2)) {
                    p.drawPixel(x, y, Palette.rgba(Palette.INK[0], 255));
                    continue;
                }
                int cell = tell(world, wx, wy);
                int mat = Cell.mat(cell);
                int rgb;
                if (mat == Mat.AIR) {
                    rgb = Palette.mix(Palette.INK[2], Palette.SLATE[1], 0.4f);
                } else {
                    boolean top = Cell.mat(world.get(wx + 4, wy - 4)) == Mat.AIR;
                    rgb = colors.of(mat, Cell.shade(cell), Resources.ofOre(mat) != null ? 1 : top ? 1.4f : 0.2f);
                }
                p.drawPixel(x, y, Palette.rgba(rgb, 255));
            }
        }
        Texture t = new Texture(p);
        p.dispose();
        return t;
    }

    /** The most telling of a few cells: ore before anything else, then what is in the middle. */
    private static int tell(CellWorld world, int x, int y) {
        for (int dy = 1; dy < SCALE; dy += 3) {
            for (int dx = 1; dx < SCALE; dx += 3) {
                int cell = world.get(x + dx, y + dy);
                if (Resources.ofOre(Cell.mat(cell)) != null) {
                    return cell;
                }
            }
        }
        return world.get(x + SCALE / 2, y + SCALE / 2);
    }

    /** Gates the player may see: those found, and with a better Gatehouse also those nearby. */
    static boolean visible(GateView g, RunView run) {
        if (g.found()) {
            return true;
        }
        float dx = g.x() - run.player().body().centerX();
        float dy = g.y() - run.player().body().centerY();
        return run.profile().level("bld.gatehouse") >= 2 && dx * dx + dy * dy <= 600 * 600;
    }

    @Override
    void layout(int w, int h) {
        viewW = Math.min(mapW, 256);
        viewH = Math.min(mapH, h - 40);
        viewX = (w - viewW) / 2 + (w < 400 ? 24 : 0);
        viewY = 20;
        if (!placed) {
            placed = true;
            scroll = run.player().body().centerY() / SCALE - viewH / 2f;
        }
        scroll = Math.clamp(scroll, 0, mapH - viewH);
        if (from == null) {
            return;
        }
        for (GateView g : run.gates()) {
            int x = viewX + g.x() / SCALE;
            int y = viewY + g.y() / SCALE - Math.round(scroll);
            boolean open = g.powered() && !g.dead() && !g.id().equals(from);
            if (visible(g, run) && open) {
                buttons.add(g.id(), x - 7, y - 11, 14, 14, () -> travel(g.id())).plain();
            }
        }
    }

    private boolean inMap() {
        return pointerX >= viewX && pointerX < viewX + viewW && pointerY >= viewY && pointerY < viewY + viewH;
    }

    private int worldX() {
        return Math.round((pointerX - viewX) * SCALE);
    }

    private int worldY() {
        return Math.round((pointerY - viewY + Math.round(scroll)) * SCALE);
    }

    /** What the pointer is on, or null. */
    private String pointed() {
        if (!inMap()) {
            return null;
        }
        int ground = run.layout().groundY();
        Waypoint mark = play.waypoint();
        if (mark.isSet() && Math.hypot(mark.x() - worldX(), mark.y() - worldY()) <= SAME * SCALE) {
            return new Thing(Glyph.MARK, "Your mark", mark.x(), mark.y(), false).said(ground);
        }
        Body b = run.player().body();
        Thing best = new Thing(Glyph.HEART, "You", Math.round(b.centerX()), Math.round(b.centerY()), false);
        double least = Math.hypot(best.x() - worldX(), best.y() - worldY());
        for (Thing t : things(run, play::explored)) {
            // The signs stand on their places.
            double d = Math.hypot(t.x() - worldX(), t.y() - 4 * SCALE - worldY());
            if (d < least) {
                least = d;
                best = t;
            }
        }
        return least <= SAME * SCALE ? best.said(ground) : null;
    }

    private void travel(String gate) {
        play.command(new Command.Teleport(gate));
        services.screens().pop();
    }

    @Override
    void update(InputState in) {
        float before = scroll;
        scroll += in.wheel() * 24;
        pointerX = in.mouseX();
        pointerY = in.mouseY();
        if (from == null && (in.clicked() || in.pressed(Action.CONFIRM)) && inMap()) {
            Waypoint mark = play.waypoint();
            boolean was = mark.isSet();
            mark.toggle(worldX(), worldY(), SAME * SCALE);
            services.audio().ui(was && !mark.isSet() ? "sfx.ui_move" : "sfx.ui_ok");
        }
        if (from == null || buttons.focus() == null) {
            scroll += (in.held(Action.MENU_DOWN) ? 3 : 0) - (in.held(Action.MENU_UP) ? 3 : 0);
            if (in.pressed(Action.MAP) || in.pressed(Action.INTERACT)) {
                back();
            }
        } else if (before == scroll) {
            // Follow the gate that has the focus.
            for (GateView g : run.gates()) {
                if (g.id().equals(buttons.focus())) {
                    float y = g.y() / (float) SCALE - scroll;
                    float goal = y < 30 ? y - 30 : y > viewH - 30 ? y - viewH + 30 : 0;
                    scroll += goal * 0.25f;
                }
            }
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
        c.panel(viewX - 2, viewY - 2, viewW + 4, viewH + 4);
        int top = Math.round(scroll);
        c.image(new TextureRegion(picture, 0, top, viewW, viewH), viewX, viewY);
        for (BiomeDef b : Biomes.BY_TIER) {
            int y = viewY + b.y0() / SCALE - top;
            int end = Math.min(viewY + viewH, viewY + b.y1() / SCALE - top);
            if (b.y0() / SCALE >= mapH || end - Math.max(y, viewY) < 12) {
                continue;
            }
            if (y > viewY) {
                c.fill(viewX, y, viewW, 1, Palette.BONE[2], 0.35f);
            }
            c.textRight(Variants.title(run.layout().variant(b.tier()), b.tier()), viewX - 7, Math.min(Math.max(y + 4, viewY + 2), end - 11), Palette.BONE[3]);
        }
        c.clip(viewX, viewY, viewW, viewH);
        if (run.tideY() != Integer.MAX_VALUE) {
            int y = viewY + run.tideY() / SCALE - top;
            c.fill(viewX, y, viewW, viewH, Palette.EMBER[3], 0.55f);
            c.fill(viewX, y, viewW, 1, Palette.EMBER[6], 1);
        }
        for (GateView g : run.gates()) {
            if (visible(g, run)) {
                gate(c, g, viewX + g.x() / SCALE, viewY + g.y() / SCALE - top);
            }
        }
        for (Thing t : things(run, play::explored)) {
            if (t.glyph() != Glyph.GATE) {
                sign(c, t.glyph(), viewX + t.x() / SCALE - 3, viewY + t.y() / SCALE - top - 7, t.dim());
            }
        }
        Waypoint mark = play.waypoint();
        if (mark.isSet()) {
            sign(c, Glyph.MARK, viewX + mark.x() / SCALE - 1, viewY + mark.y() / SCALE - top - 6, false);
        }
        float px = viewX + run.player().body().centerX() / SCALE;
        float py = viewY + run.player().body().centerY() / SCALE - top;
        int wide = services.settings().reduceMotion ? 6 : 4 + age / 8 % 5;
        ring(c, Math.round(px), Math.round(py), wide + 1, Palette.INK[0]);
        ring(c, Math.round(px), Math.round(py), wide, Palette.EMBER[6]);
        c.fill(px - 2, py - 2, 5, 5, Palette.INK[0], 1);
        c.fill(px - 1, py - 1, 3, 3, age / 16 % 2 == 0 ? Palette.EMBER[6] : Palette.EMBER[4], 1);
        c.unclip();
        if (c.w() - viewX - viewW > 80) {
            legend(c, viewX + viewW + 9, viewY + 2);
        }
    }

    /** On dark ground, so that small signs read on any rock. */
    private static void sign(Canvas c, Glyph glyph, int x, int y, boolean dim) {
        c.fill(x - 1, y - 1, glyph.w + 2, glyph.h + 2, Palette.INK[0], 0.7f);
        c.glyph(glyph, x, y);
        if (dim) {
            c.fill(x - 1, y - 1, glyph.w + 2, glyph.h + 2, Palette.INK[0], 0.6f);
        }
    }

    /** What the signs mean, in the free margin; with large text there is none, but the pointer names things. */
    private void legend(Canvas c, int x, int y) {
        c.fill(x + 2, y + 2, 3, 3, Palette.EMBER[6], 1);
        ring(c, x + 3, y + 3, 4, Palette.EMBER[6]);
        ring(c, x + 3, y + 16, 4, Palette.FUNGUS[4]);
        c.fill(x + 2, y + 15, 3, 3, Palette.FUNGUS[5], 1);
        ring(c, x + 3, y + 29, 4, Palette.STEEL[4]);
        Glyph[] signs = {Glyph.TARGET, Glyph.VEIN, Glyph.HOME, Glyph.CACHE, Glyph.SHRINE, Glyph.MARK};
        for (int i = 0; i < signs.length; i++) {
            c.glyph(signs[i], x, y + 39 + i * 13);
        }
        for (int i = 0; i < LEGEND.size(); i++) {
            c.label(LEGEND.get(i), x + 13, y + i * 13, Palette.BONE[4]);
        }
    }

    private void gate(Canvas c, GateView g, int x, int y) {
        int rgb = g.dead() ? Palette.STEEL[2] : g.powered() ? Palette.FUNGUS[4] : Palette.STEEL[4];
        ring(c, x, y - 5, 5, Palette.INK[0]);
        ring(c, x, y - 5, 4, rgb);
        if (g.powered()) {
            c.fill(x - 1, y - 6, 3, 3, Palette.FUNGUS[5], 1);
        }
        if (g.id().equals(from)) {
            ring(c, x, y - 5, 6, Palette.BONE[5]);
        }
        if (from != null && g.id().equals(buttons.focus())) {
            ring(c, x, y - 5, 6 + age / 12 % 2, Palette.EMBER[5]);
        }
    }

    /** An eight-sided outline. */
    private static void ring(Canvas c, int x, int y, int r, int rgb) {
        int flat = r / 2;
        c.fill(x - flat, y - r, 2 * flat + 1, 1, rgb, 1);
        c.fill(x - flat, y + r, 2 * flat + 1, 1, rgb, 1);
        c.fill(x - r, y - flat, 1, 2 * flat + 1, rgb, 1);
        c.fill(x + r, y - flat, 1, 2 * flat + 1, rgb, 1);
        for (int i = 1; i < r - flat; i++) {
            for (int s = 0; s < 4; s++) {
                int sx = s % 2 == 0 ? 1 : -1;
                int sy = s < 2 ? 1 : -1;
                c.fill(x + sx * (flat + i), y + sy * (r - i), 1, 1, rgb, 1);
            }
        }
    }

    /** Where the chosen gate stands. */
    private String place() {
        for (GateView g : run.gates()) {
            if (g.id().equals(buttons.focus())) {
                int depth = g.y() - run.layout().groundY();
                int tier = run.layout().tierAt(g.x(), g.y() - 8);
                return depth <= 0 ? "The base" : Variants.title(run.layout().variant(tier), tier) + ", " + depth + " m deep";
            }
        }
        return "Choose a gate";
    }

    @Override
    void paintOver(Canvas c) {
        long open = run.gates().stream().filter(g -> g.powered() && !g.dead() && !g.id().equals(from)).count();
        String under = pointed();
        String help = from == null ? under != null ? under : c.w() < 400 ? "{CONFIRM} marks a place, {MAP} closes"
                : "{MENU_UP} {MENU_DOWN} scroll, {CONFIRM} or a click marks a place, {MAP} closes"
                : open == 0 ? "No other gate has power. {PAUSE} closes" : place() + ". {CONFIRM} travels, {PAUSE} stays";
        Rich.centered(c, services.bindings(), help, c.w() / 2f, c.h() - 13, Palette.BONE[4]);
        c.label(from == null ? "Map" : "Where to?", 8, 6, Palette.EMBER[5]);
    }

    @Override
    public boolean overlay() {
        return true;
    }

    @Override
    public void dispose() {
        picture.dispose();
    }
}
