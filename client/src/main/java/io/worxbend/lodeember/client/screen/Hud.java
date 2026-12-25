package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.gfx.Palette;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.MissionView;
import io.worxbend.lodeember.core.api.PlayerView;
import io.worxbend.lodeember.core.api.RunView;

/** Baseline HUD: vitals, contract and bag at the places of art-audio.md 9.1. */
final class Hud {
    private final RunView run;

    Hud(RunView run) {
        this.run = run;
    }

    void event(GameEvent event) {}

    void draw(Canvas c) {
        PlayerView p = run.player();
        c.bar(0, 0, Canvas.W, 3, run.xp01(), Palette.EMBER);
        c.bar(17, 9, 74, 5, p.health() / p.maxHealth(), Palette.HEALTH);
        c.label(Integer.toString((int) Math.ceil(p.health())), 95, 8, Palette.BONE[5]);
        c.bar(17, 19, 58, 5, p.fuel(), p.fuel() < 0.2f ? Palette.FLESH : Palette.EMBER);
        c.label("Lv " + run.level(), 5, 29, Palette.EMBER[5]);

        MissionView m = run.mission();
        c.panel(329, 6, 146, 33);
        c.text(m.title(), 334, 10, Palette.BONE[5]);
        c.textRight(m.done() + "/" + m.target(), 470, 10, Palette.EMBER[5]);
        c.bar(334, 21, 136, 2, m.progress01(), Palette.EMBER);
        int depth = Math.max(0, Math.round(p.body().footY()) - run.layout().groundY());
        c.textRight(depth + " m", 470, 27, Palette.WATER[5]);

        c.panel(385, 250, 90, 15);
        c.text("Bag", 390, 254, Palette.BONE[3]);
        c.textRight(run.bag().used() + "/" + run.bag().capacity(), 470, 254, Palette.EMBER[5]);
    }
}
