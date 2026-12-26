package io.worxbend.lodeember.client.screen;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.app.Services;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Glyph;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.client.gfx.PixelFont;
import io.worxbend.lodeember.core.api.RunSpec;
import io.worxbend.lodeember.core.gen.BiomeDef;
import io.worxbend.lodeember.core.gen.Biomes;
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

    final RunSpec spec;
    private final Services services;
    private final Texture strip;

    ContractCard(Services services, RunSpec spec) {
        this.services = services;
        this.spec = spec;
        BiomeDef biome = Biomes.BY_TIER.get(spec.tier());
        ResourceDef wanted = Resources.ALL.has(spec.resourceId()) ? Resources.ALL.get(spec.resourceId()) : null;
        strip = BiomeStrip.bake(biome, STRIP_W, STRIP_H, wanted == null ? 0 : wanted.ore(), spec.seed());
    }

    /** One sentence. */
    static String objective(RunSpec spec) {
        return switch (spec.contractId()) {
            case "msn.haul" -> "Bring together " + spec.target() + " " + Resources.ALL.get(spec.resourceId()).name().toLowerCase(Locale.ROOT);
            case "msn.crucible" -> "Pour " + spec.target() + " cells of molten gold into the crucible";
            case "msn.boilers" -> "Restart " + spec.target() + " boilers with coal and water, and hold them";
            default -> ContractTypes.ALL.get(spec.contractId()).about();
        };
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

        int ink = Palette.INK[1];
        int inner = w - 12;
        boolean roomy = h >= 150;
        float row = y + 7;
        c.image(services.sprites().icon(spec.contractId()), x + 6, row);
        String name = ContractTypes.ALL.get(spec.contractId()).name();
        List<String> title = PixelFont.wrap(name, inner - 20);
        for (int i = 0; i < title.size(); i++) {
            c.text(title.get(i), x + 26, row + (title.size() == 1 ? 1 : -2) + i * 9, ink);
        }
        if (title.size() == 1) {
            c.text(PixelFont.fit(Biomes.BY_TIER.get(spec.tier()).name(), inner - 20), x + 26, row + 11, Palette.LEATHER[3]);
        }
        row += 22;
        int stripH = roomy ? STRIP_H : 18;
        int stripW = Math.min(inner, STRIP_W);
        TextureRegion cut = new TextureRegion(strip, (STRIP_W - stripW) / 2, (STRIP_H - stripH) / 2, stripW, stripH);
        float stripX = x + (w - stripW) / 2f;
        c.frame(stripX - 1, row - 1, stripW + 2, stripH + 2, Palette.BONE[1]);
        c.image(cut, stripX, row);
        row += stripH + (roomy ? 7 : 4);
        for (String line : PixelFont.wrap(objective(spec), inner)) {
            c.text(line, x + 6, row, ink);
            row += roomy ? PixelFont.LINE : 9;
        }
        SideJob side = SideJob.of(spec);
        if (roomy && side != null) {
            row += 3;
            c.fill(x + 5, row - 2, 10, 10, Palette.BONE[1], 1);
            c.glyph(Glyph.ofResource(side.resourceId()), x + 6, row - 1);
            c.text("Side job: " + side.units() + " " + Resources.ALL.get(side.resourceId()).name().toLowerCase(Locale.ROOT), x + 18, row,
                    Palette.LEATHER[3]);
        } else if (roomy && spec.firstRun()) {
            c.text("With a guide", x + 6, row + 3, Palette.EMBER[2]);
        }
        float foot = y + h - (roomy ? 44 : 24);
        c.fill(x + 6, foot, inner, 1, Palette.BONE[2], 1);
        foot += roomy ? 6 : 3;
        if (roomy) {
            c.text("Pays", x + 6, foot, Palette.LEATHER[3]);
            seals(c, x + w - 6, foot);
            foot += 14;
        }
        float at = x + 6;
        for (Map.Entry<String, Integer> e : ContractTypes.reward(spec).units().entrySet()) {
            c.fill(at - 1, foot - 2, 10, 10, Palette.BONE[1], 1);
            c.glyph(Glyph.ofResource(e.getKey()), at, foot - 1);
            c.text(e.getValue().toString(), at + 11, foot, ink);
            at += 11 + PixelFont.width(e.getValue().toString()) + (roomy ? 7 : 4);
        }
        if (!roomy) {
            foot += 11;
            c.text("Tier " + spec.tier(), x + 6, foot, Palette.LEATHER[3]);
            seals(c, x + w - 6, foot);
        } else {
            foot += 13;
            c.text("Tier " + spec.tier(), x + 6, foot, Palette.LEATHER[3]);
            if (spec.hazard() > 1) {
                c.textRight("Hazard " + spec.hazard(), x + w - 6, foot, Palette.EMBER[2]);
            }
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
