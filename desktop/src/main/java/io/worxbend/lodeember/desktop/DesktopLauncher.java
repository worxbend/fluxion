package io.worxbend.lodeember.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Window;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3WindowAdapter;
import io.worxbend.lodeember.client.app.GameApp;
import io.worxbend.lodeember.client.app.SettingsFile;
import io.worxbend.lodeember.client.audio.AudioEngine;
import io.worxbend.lodeember.client.gfx.Canvas;
import io.worxbend.lodeember.core.meta.Profile;
import io.worxbend.lodeember.core.meta.SaveStore;
import io.worxbend.lodeember.core.meta.SaveStores;
import io.worxbend.lodeember.core.scenario.Scenario;
import java.nio.file.Path;
import java.util.NoSuchElementException;
import org.lwjgl.glfw.GLFW;

public final class DesktopLauncher {
    private DesktopLauncher() {}

    public static void main(String[] args) {
        if (args.length == 2 && args[0].equals("--write-icon")) {
            WindowIcon.write(args[1]);
            return;
        }
        LaunchOptions options;
        Scenario scenario;
        try {
            options = LaunchOptions.parse(args);
            scenario = options.scenario() == null ? null : GameApp.scenarios().get(options.scenario());
        } catch (IllegalArgumentException | NoSuchElementException e) {
            System.err.println(e.getMessage() + "\n\n" + LaunchOptions.USAGE);
            System.exit(2);
            return;
        }
        if (options.list()) {
            GameApp.scenarios().all().forEach(s -> System.out.printf("%-22s %s%n", s.name(), s.about()));
            return;
        }
        boolean throwaway = options.capture() || scenario != null;
        SaveStore saves = throwaway ? SaveStores.memory(Profile.fresh(options.seed())) : SaveStores.standard();
        SettingsFile settings = options.capture() ? new SettingsFile(null) : SettingsFile.standard();
        GameApp game = new GameApp(new GameApp.Options(saves, settings, scenario, options.seed(), options.capture(),
                options.interactive()));
        ApplicationListener app = options.control() != null ? new ControlApp(game, Path.of(options.control()))
                : options.capture() ? new CaptureApp(game, options) : game;
        if (options.capture() || options.control() != null) {
            // Newer GLFW prefers Wayland, which would ignore the virtual screen and open on the real desktop.
            GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_X11);
        }
        try {
            new Lwjgl3Application(app, window(options, app));
        } catch (RuntimeException | LinkageError e) {
            e.printStackTrace();
            if (!options.capture() && options.control() == null) {
                CrashNote.show(e, CrashNote.advice(e));
            }
            System.exit(1);
        }
    }

    private static Lwjgl3ApplicationConfiguration window(LaunchOptions options, ApplicationListener app) {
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
            c.setWindowListener(new Lwjgl3WindowAdapter() {
                @Override
                public void created(Lwjgl3Window window) {
                    WindowIcon.set(window);
                }

                @Override
                public void focusLost() {
                    // Nobody should die because a message popped up.
                    app.pause();
                }
            });
            c.setAudioConfig(AudioEngine.SOURCES, 512, 9);
            c.useVsync(true);
            // Enough for the fastest screens, and a limit when vsync is off.
            c.setForegroundFPS(240);
            c.setIdleFPS(30);
        }
        return c;
    }
}
