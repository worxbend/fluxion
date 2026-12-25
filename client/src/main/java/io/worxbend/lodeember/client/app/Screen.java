package io.worxbend.lodeember.client.app;

import com.badlogic.gdx.utils.Disposable;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.client.input.InputState;
import io.worxbend.lodeember.core.api.RunView;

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

    /** The run this screen plays, for tools; null for menus. */
    default RunView run() {
        return null;
    }

    /** World px at the left and top edge of the canvas, for tools that aim. */
    default float worldLeft() {
        return 0;
    }

    default float worldTop() {
        return 0;
    }

    @Override
    default void dispose() {}
}
