package io.worxbend.lodeember.client.render;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.client.sprite.Sprites;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.RunView;

/** Draws a run without any interface. One instance per run; owns the camera, light and effects. */
public interface GameRenderer extends Disposable {
    /** The renderer the game uses. */
    static GameRenderer create(Sprites sprites, Settings settings) {
        return new LitRenderer(sprites, settings);
    }

    /** Called for every event of the tick that just ended, before {@link #tick}. */
    void event(GameEvent event);

    /** Called once after every simulation tick: camera, particles, shake. Animate from ticks, never from the clock. */
    void tick(RunView run);

    /** True while a hit-stop holds the simulation. Asked once per tick, before it. */
    boolean holdsTime();

    /** The finished 480 x 270 picture, in a buffer of its own. Painted only if something happened since the last call, or now and then. */
    TextureRegion draw(RunView run);

    /** True once the player has seen this spot, for the map. */
    boolean explored(int worldX, int worldY);

    /** World px under a canvas px, shake excluded, so that aiming stays steady. */
    float worldX(float canvasX);

    float worldY(float canvasY);
}
