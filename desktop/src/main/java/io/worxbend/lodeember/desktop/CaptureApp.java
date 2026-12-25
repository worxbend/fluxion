package io.worxbend.lodeember.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.files.FileHandle;
import io.worxbend.lodeember.client.app.GameApp;
import io.worxbend.lodeember.client.input.Bindings;
import java.io.File;

/** Runs the game for a fixed number of frames, saves pictures and quits. Any GL error ends it with a stack trace. */
final class CaptureApp implements ApplicationListener {
    private final GameApp game;
    private final LaunchOptions options;
    private int frame;

    CaptureApp(GameApp game, LaunchOptions options) {
        this.game = game;
        this.options = options;
    }

    @Override
    public void create() {
        game.create();
        checkGl();
    }

    @Override
    public void render() {
        if (frame >= options.frames()) {
            return;
        }
        for (LaunchOptions.Press p : options.presses()) {
            if (p.frame() == frame) {
                int key = Bindings.read(p.key());
                if (key == Input.Keys.UNKNOWN) {
                    throw new IllegalArgumentException("Unknown key: " + p.key());
                }
                game.input().inject(key, p.ticks());
            }
        }
        game.render();
        checkGl();
        frame++;
        if (options.every() > 0 && frame % options.every() == 0) {
            save(options.screenshot().replaceFirst("(\\.png)?$", "-" + frame + ".png"));
        }
        if (frame == options.frames()) {
            save(options.screenshot());
            Gdx.app.exit();
        }
    }

    private static void save(String path) {
        Pixmap p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        PixmapIO.writePNG(new FileHandle(new File(path).getAbsoluteFile()), p, 6, true);
        p.dispose();
        System.out.println("Wrote " + path);
    }

    private static void checkGl() {
        int error = Gdx.gl.glGetError();
        if (error != GL20.GL_NO_ERROR) {
            throw new IllegalStateException("GL error 0x" + Integer.toHexString(error));
        }
    }

    @Override
    public void resize(int width, int height) {
        game.resize(width, height);
    }

    @Override
    public void pause() {}

    @Override
    public void resume() {}

    @Override
    public void dispose() {
        game.dispose();
    }
}
