package io.worxbend.lodeember.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import io.worxbend.lodeember.client.app.GameApp;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.scenario.Scenario;
import org.lwjgl.glfw.GLFW;

public final class DesktopLauncher {
    private DesktopLauncher() {}

    public static void main(String[] args) {
        LaunchOptions options;
        Scenario scenario;
        try {
            options = LaunchOptions.parse(args);
            scenario = options.scenario() == null ? null : GameApp.scenarios().get(options.scenario());
        } catch (IllegalArgumentException | java.util.NoSuchElementException e) {
            System.err.println(e.getMessage() + "\n\n" + LaunchOptions.USAGE);
            System.exit(2);
            return;
        }
        if (options.list()) {
            GameApp.scenarios().all().forEach(s -> System.out.printf("%-14s %s%n", s.name(), s.about()));
            return;
        }
        boolean throwaway = options.capture() || scenario != null;
        SaveStore saves = throwaway ? SaveStores.memory(io.worxbend.lodeember.core.meta.Profile.fresh(options.seed()))
                : SaveStores.standard();
        GameApp game = new GameApp(new GameApp.Options(saves, scenario, options.seed(), options.capture(),
                options.interactive()));
        ApplicationListener app = options.control() != null ? new ControlApp(game, java.nio.file.Path.of(options.control()))
                : options.capture() ? new CaptureApp(game, options) : game;
        if (options.capture() || options.control() != null) {
            // Newer GLFW prefers Wayland, which would ignore the virtual screen and open on the real desktop.
            GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_X11);
        }
        new Lwjgl3Application(app, window(options));
    }

    private static Lwjgl3ApplicationConfiguration window(LaunchOptions options) {
        Lwjgl3ApplicationConfiguration c = new Lwjgl3ApplicationConfiguration();
        c.setTitle("Lode & Ember");
        c.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 2);
        c.setWindowedMode(Canvas.W * options.scale(), Canvas.H * options.scale());
        c.setWindowSizeLimits(Canvas.W, Canvas.H, -1, -1);
        if (options.capture()) {
            c.disableAudio(true);
            c.useVsync(false);
            c.setForegroundFPS(0);
        } else if (options.control() != null) {
            // The control mode paces itself, and vsync would slow down stepping.
            c.useVsync(false);
            c.setForegroundFPS(0);
        } else {
            c.useVsync(true);
        }
        return c;
    }
}
