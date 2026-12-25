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

    /** True if it draws a pointer of its own instead of the system's. */
    default boolean ownPointer() {
        return false;
    }

    /** The window lost the focus or was hidden. */
    default void away() {}

    /** True if the screen below should still be drawn. */
    default boolean overlay() {
        return false;
    }

    @Override
    default void dispose() {}
}
