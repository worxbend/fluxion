package io.worxbend.lodeember.client.app;

import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.InputState;

/** One full-screen state or overlay. Only the topmost screen is ticked. */
public interface Screen extends Disposable {
    void tick(InputState in);

    /** Off-screen drawing, before the canvas is open. */
    default void prepare() {}

    void draw(Canvas c);

    /** True if the screen below should still be drawn. */
    default boolean overlay() {
        return false;
    }

    @Override
    default void dispose() {}
}
