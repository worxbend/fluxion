package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.client.render.GameRenderer;
import io.worxbend.lodeember.core.api.Command;
import io.worxbend.lodeember.core.api.Placement;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.StructureView;
import io.worxbend.lodeember.core.build.StructureDef;
import io.worxbend.lodeember.core.build.StructureTypes;
import java.util.List;

/** The fabricator: a strip of structures, a ghost under the pointer, one button to place and one to take back. */
final class BuildMode {
    private static final int CELL = 24;
    /** Holding the button places again this often. */
    private static final int REPEAT = 12;

    private final Services services;
    private final Run run;
    private final List<StructureDef> all = List.copyOf(StructureTypes.ALL.all());
    private boolean on;
    private int chosen;
    private int rotation;
    private int aimX;
    private int aimY;
    private int since;

    BuildMode(Services services, Run run) {
        this.services = services;
        this.run = run;
    }

    boolean on() {
        return on;
    }

    void toggle() {
        on = !on;
        services.audio().ui(on ? "sfx.ui_ok" : "sfx.ui_back");
    }

    void off() {
        on = false;
    }

    private boolean unlocked(StructureDef d) {
        return run.profile().level("bld.drafting") >= d.draftingLevel();
    }

    /** @param worldX where the pointer is in the world */
    void tick(InputState in, float worldX, float worldY) {
        since++;
        int digit = in.digit();
        if (digit > 0 && digit <= all.size()) {
            choose(digit - 1);
        }
        int turn = in.wheel() + (in.pressed(Action.NEXT_WEAPON) ? 1 : 0);
        if (turn != 0) {
            choose(Math.floorMod(chosen + Integer.signum(turn), all.size()));
        }
        if (in.pressed(Action.ROTATE)) {
            rotation ^= 1;
            services.audio().ui("sfx.ui_move");
        }
        StructureDef d = all.get(chosen);
        aimX = Math.round(worldX - width(d) / 2f);
        aimY = Math.round(worldY - height(d) / 2f);
        if (in.pressed(Action.DRILL)) {
            StructureView under = under(worldX, worldY);
            if (under == null) {
                services.audio().ui("sfx.ui_deny");
            } else {
                run.command(new Command.Dismantle(under.id()));
            }
        }
        boolean again = in.held(Action.FIRE) && since >= REPEAT;
        if (!in.pressed(Action.FIRE) && !again) {
            return;
        }
        since = 0;
        if (!unlocked(d) || plan().refusal() != null) {
            if (in.pressed(Action.FIRE)) {
                services.audio().ui("sfx.ui_deny");
            }
            return;
        }
        run.command(new Command.Build(d.id(), aimX, aimY, rotation));
    }

    private void choose(int n) {
        if (chosen != n) {
            chosen = n;
            rotation = 0;
            services.audio().ui("sfx.ui_move");
        }
    }

    private int width(StructureDef d) {
        return rotation == 0 ? d.w() : d.h();
    }

    private int height(StructureDef d) {
        return rotation == 0 ? d.h() : d.w();
    }

    private Placement plan() {
        return run.plan(all.get(chosen).id(), aimX, aimY, rotation);
    }

    private StructureView under(float x, float y) {
        for (StructureView s : run.structures()) {
            StructureDef d = StructureTypes.ALL.has(s.type()) ? StructureTypes.ALL.get(s.type()) : null;
            if (d != null) {
                int w = s.rotation() == 0 ? d.w() : d.h();
                int h = s.rotation() == 0 ? d.h() : d.w();
                if (x >= s.x() - 2 && x < s.x() + w + 2 && y >= s.y() - 2 && y < s.y() + h + 2) {
                    return s;
                }
            }
        }
        return null;
    }

    /** Ends at {@code bottom}. Returns the top edge of what it wrote. */
    int draw(Canvas c, GameRenderer view, int bottom) {
        StructureDef d = all.get(chosen);
        Placement plan = plan();
        boolean open = unlocked(d);
        String refusal = !open ? "Needs Drafting Hall level " + d.draftingLevel() : plan.refusal() == null ? null : Texts.message(plan.refusal());
        ghost(c, view, plan, refusal == null);
        int w = all.size() * (CELL + 2) - 2;
        // With large text the bag needs the right half; the tool slots make room.
        int left = c.w() < 400 ? 6 : (c.w() - w) / 2;
        int top = bottom - CELL;
        for (int i = 0; i < all.size(); i++) {
            cell(c, all.get(i), i, left + i * (CELL + 2), top);
        }
        String name = d.name() + "  ";
        int line = top - 13;
        int width = PixelFont.width(name) + 4 + (refusal != null ? PixelFont.width(refusal) : costWidth(plan));
        int x = (c.w() - width) / 2;
        c.label(name, x, line, Palette.BONE[5]);
        x += PixelFont.width(name) + 4;
        if (refusal != null) {
            c.label(refusal, x, line, Palette.FLESH[5]);
        } else {
            Rich.cost(c, plan.cost(), run.bag().contents(), x, line);
        }
        String keys = "{FIRE} place  {ROTATE} turn  {DRILL} take back  {BUILD} done";
        Rich.centered(c, services.bindings(), keys, c.w() / 2f, line - 14, Palette.BONE[4]);
        return line - 14;
    }

    private static int costWidth(Placement plan) {
        int w = 0;
        for (int n : plan.cost().units().values()) {
            w += 16 + PixelFont.width(Integer.toString(n));
        }
        return Math.max(0, w - 7);
    }

    private void cell(Canvas c, StructureDef d, int i, int x, int y) {
        boolean open = unlocked(d);
        c.panel(x, y, CELL, CELL);
        c.image(services.sprites().icon(d.id()), x + 4, y + 5, 16, 16, 0xffffff, open ? 1 : 0.3f);
        c.text(Integer.toString(i + 1), x + 2, y + 2, i == chosen ? Palette.EMBER[5] : Palette.BONE[3]);
        if (!open) {
            c.glyph(Glyph.LOCK, x + CELL - 8, y + CELL - 9);
        }
        if (i == chosen) {
            c.focus(x, y, CELL, CELL);
        }
    }

    /** Teal when it can stand there, a red hatch when it cannot. */
    private void ghost(Canvas c, GameRenderer view, Placement plan, boolean fits) {
        float zoom = c.zoom();
        float x = (plan.x() - view.worldX(0)) * zoom;
        float y = (plan.y() - view.worldY(0)) * zoom;
        float w = Math.max(2, plan.w() * zoom);
        float h = Math.max(2, plan.h() * zoom);
        int rgb = fits ? Palette.FUNGUS[4] : Palette.FLESH[4];
        c.fill(x, y, w, h, rgb, fits ? 0.35f : 0.18f);
        if (!fits) {
            for (int dy = 0; dy < h; dy++) {
                for (int dx = Math.floorMod(-dy, 4); dx < w; dx += 4) {
                    c.fill(x + dx, y + dy, 1, 1, rgb, 0.9f);
                }
            }
        }
        c.frame(x - 1, y - 1, w + 2, h + 2, rgb);
    }
}
