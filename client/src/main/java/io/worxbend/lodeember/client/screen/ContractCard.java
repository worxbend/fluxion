package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.Cost;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
import io.worxbend.lodeember.core.gen.Variants;
import io.worxbend.lodeember.core.gen.Variants.Variant;
import io.worxbend.lodeember.core.meta.Conditions;
import io.worxbend.lodeember.core.meta.ContractTypes;
import io.worxbend.lodeember.core.meta.ResourceDef;
import io.worxbend.lodeember.core.meta.Resources;
import io.worxbend.lodeember.core.meta.SideJob;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A contract on paper: what to do, where, and what it pays. */
final class ContractCard implements Disposable {
    private static final int STRIP_W = 120;
    private static final int STRIP_H = 30;
    private static final int INK = Palette.INK[1];
    private static final int FAINT = Palette.LEATHER[3];

    final RunSpec spec;
    private final Services services;
    private final Texture strip;

    ContractCard(Services services, RunSpec spec) {
        this.services = services;
        this.spec = spec;
        BiomeDef biome = Biomes.BY_TIER.get(spec.tier());
        ResourceDef wanted = Resources.ALL.has(spec.resourceId()) ? Resources.ALL.get(spec.resourceId()) : null;
        Variant variant = Variants.of(spec, spec.tier());
        BiomeDef rock = new BiomeDef(biome.id(), biome.name(), biome.tier(), biome.y0(), biome.y1(), Variants.host(variant, biome.tier()),
                biome.openShare(), biome.veins());
        strip = BiomeStrip.bake(rock, STRIP_W, STRIP_H, wanted == null ? 0 : wanted.ore(), spec.seed());
    }

    /** One sentence. */
    static String objective(RunSpec spec) {
        return switch (spec.contractId()) {
            case "msn.haul" -> "Bring together " + spec.target() + " " + name(spec.resourceId());
            case "msn.crucible" -> "Fill the crucible with " + spec.target() + " cells of gold. Molten pays up to half more";
            case "msn.boilers" -> "Restart " + spec.target() + " boilers with coal and water";
            default -> ContractTypes.ALL.get(spec.contractId()).about();
        };
    }

    /** With what is good about it. */
    private static String promise(RunSpec spec) {
        return objective(spec) + (spec.contractId().equals("msn.haul") ? ". You keep the ore" : "");
    }

    /** The same in two or three words. */
    private static String brief(RunSpec spec) {
        return switch (spec.contractId()) {
            case "msn.haul" -> spec.target() + " " + name(spec.resourceId());
            case "msn.crucible" -> spec.target() + " molten gold";
            case "msn.boilers" -> spec.target() + " boilers";
            default -> "Kill her";
        };
    }

    private static String name(String resource) {
        return Resources.ALL.get(resource).name().toLowerCase(Locale.ROOT);
    }

    /** What kind of work it is. */
    private static String work(RunSpec spec) {
        return switch (spec.contractId()) {
            case "msn.haul" -> "Digging";
            case "msn.crucible" -> "Pouring";
            case "msn.boilers" -> "Defence";
            default -> "Boss";
        };
    }

    static Glyph mark(String condition) {
        return switch (condition) {
            case Conditions.GASSY -> Glyph.BURNING;
            case Conditions.FLOODED -> Glyph.WET;
            case Conditions.RICH -> Glyph.VEIN;
            case Conditions.QUIET -> Glyph.HEART;
            case Conditions.BROKEN_GATES -> Glyph.GATE;
            default -> Glyph.SKULL;
        };
    }

    /** What is different about a contract, or else what to do: one line for below the cards. */
    static String about(RunSpec spec) {
        Conditions.Condition c = Conditions.of(spec);
        return c == null ? promise(spec) : c.name() + ": " + c.about();
    }

    /** @param chosen shown with a lit edge */
    void draw(Canvas c, float x, float y, int w, int h, boolean focused, boolean chosen) {
        c.fill(x + 3, y + 3, w, h, Palette.INK[0], 0.6f);
        c.fill(x, y, w, h, focused || chosen ? Palette.BONE[4] : Palette.BONE[3], 1);
        c.frame(x, y, w, h, chosen ? Palette.EMBER[4] : Palette.BONE[2]);
        for (int i = 0; i < 3; i++) {
            // Worn corners.
            c.fill(x + w - 1 - i, y + h - 3 + i, 1 + i, 1, Palette.BONE[1], 1);
        }
        c.fill(x + w / 2f - 2, y - 2, 5, 5, Palette.EMBER[2], 1);
        c.fill(x + w / 2f - 1, y - 2, 3, 3, Palette.EMBER[4], 1);
        c.fill(x + w / 2f, y - 2, 1, 1, Palette.EMBER[6], 1);
        boolean roomy = h >= 150;
        int inner = w - (roomy ? 12 : 8);
        float left = x + (roomy ? 6 : 4);
        float row = title(c, left, y + 7, inner);
        if (roomy) {
            roomy(c, left, row, inner, y + h);
        } else {
            tight(c, left, row, inner, y + h);
        }
    }

    private float title(Canvas c, float left, float row, int inner) {
        c.image(services.sprites().icon(spec.contractId()), left, row);
        List<String> title = titleLines(inner);
        for (int i = 0; i < title.size(); i++) {
            c.text(title.get(i), left + 20, row + (title.size() == 1 ? 1 : -2) + i * 9, INK);
        }
        if (title.size() == 1) {
            c.text(PixelFont.fit(Variants.title(spec, spec.tier()), inner - 20), left + 20, row + 11,
                    Variants.of(spec, spec.tier()) == Variant.PLAIN ? FAINT : Palette.EMBER[1]);
        }
        return row + 22;
    }

    private List<String> titleLines(int inner) {
        return PixelFont.wrap(ContractTypes.ALL.get(spec.contractId()).name(), inner - 20);
    }

    private void roomy(Canvas c, float left, float top, int inner, float bottom) {
        float row = top;
        int stripH = 20;
        int stripW = Math.min(inner, STRIP_W);
        TextureRegion cut = new TextureRegion(strip, (STRIP_W - stripW) / 2, (STRIP_H - stripH) / 2, stripW, stripH);
        float stripX = left + (inner - stripW) / 2f;
        c.frame(stripX - 1, row - 1, stripW + 2, stripH + 2, Palette.BONE[1]);
        c.image(cut, stripX, row);
        String work = work(spec);
        c.fill(stripX, row + stripH - 11, PixelFont.width(work) + 6, 11, Palette.BONE[4], 1);
        c.text(work, stripX + 3, row + stripH - 9, Palette.EMBER[1]);
        row += stripH + 5;
        row = lines(c, promise(spec), left, row, inner, INK);
        Conditions.Condition condition = Conditions.of(spec);
        if (condition != null) {
            row += 3;
            mark(c, mark(condition.id()), left, row);
            c.text(condition.name(), left + 12, row, Palette.EMBER[1]);
            row = lines(c, condition.about(), left, row + PixelFont.LINE, inner, FAINT);
        }
        SideJob side = SideJob.of(spec);
        if (side != null) {
            row += 3;
            c.text("Side job: " + side.units() + " " + name(side.resourceId()), left, row, INK);
            pay(c, side.pay(), "+", left + 6, row + PixelFont.LINE, 6);
        } else if (spec.firstRun()) {
            c.text("With a guide", left, row + 3, Palette.EMBER[2]);
        }
        float foot = bottom - 31;
        c.fill(left, foot, inner, 1, Palette.BONE[2], 1);
        c.text("Pays", left, foot + 6, FAINT);
        pay(c, ContractTypes.reward(spec), "", left + 27, foot + 6, 5);
        c.text("Tier " + spec.tier() + (spec.hazard() > 1 ? ", Hazard " + spec.hazard() : ""), left, foot + 19, FAINT);
        seals(c, left + inner, foot + 19);
    }

    /** For large text: names and numbers, the sentence stands below the cards. */
    private void tight(Canvas c, float left, float top, int inner, float bottom) {
        float row = top;
        if (titleLines(inner).size() > 1 && Variants.of(spec, spec.tier()) != Variant.PLAIN) {
            // No room for it below the title, and such a title says what to do.
            c.text(PixelFont.fit(Variants.title(spec, spec.tier()), inner), left, row, Palette.EMBER[1]);
        } else {
            c.text(PixelFont.fit(brief(spec), inner), left, row, INK);
        }
        row += PixelFont.LINE;
        Conditions.Condition condition = Conditions.of(spec);
        if (condition != null) {
            mark(c, mark(condition.id()), left, row);
            c.text(PixelFont.fit(condition.name(), inner - 11), left + 11, row, Palette.EMBER[1]);
        }
        row += PixelFont.LINE;
        SideJob side = SideJob.of(spec);
        if (side != null) {
            c.text("Side", left, row, FAINT);
            float at = left + PixelFont.width("Side") + 4;
            mark(c, Glyph.ofResource(side.resourceId()), at, row);
            c.text(Integer.toString(side.units()), at + 11, row, INK);
        }
        float foot = bottom - 25;
        c.fill(left, foot, inner, 1, Palette.BONE[2], 1);
        pay(c, ContractTypes.reward(spec), "", left, foot + 4, 3);
        c.text("T" + spec.tier() + " " + work(spec), left, foot + 15, FAINT);
        seals(c, left + inner, foot + 15);
    }

    private static float lines(Canvas c, String text, float x, float y, int width, int rgb) {
        float row = y;
        for (String line : PixelFont.wrap(text, width)) {
            c.text(line, x, row, rgb);
            row += PixelFont.LINE;
        }
        return row;
    }

    private static void mark(Canvas c, Glyph glyph, float x, float y) {
        c.fill(x - 1, y - 2, 10, 10, Palette.BONE[1], 1);
        c.glyph(glyph, x, y - 1);
    }

    private static void pay(Canvas c, Cost cost, String sign, float x, float y, int gap) {
        float at = x;
        for (Map.Entry<String, Integer> e : cost.units().entrySet()) {
            String n = sign + e.getValue();
            mark(c, Glyph.ofResource(e.getKey()), at, y);
            c.text(n, at + 10, y, INK);
            at += 10 + PixelFont.width(n) + gap;
        }
    }

    private void seals(Canvas c, float right, float y) {
        int n = ContractTypes.seals(spec);
        for (int i = 0; i < n; i++) {
            c.fill(right - 9 - i * 10, y - 2, 9, 9, Palette.BONE[1], 1);
            c.glyph(Glyph.SEAL, right - 8 - i * 10, y - 1);
        }
    }

    @Override
    public void dispose() {
        strip.dispose();
    }
}
