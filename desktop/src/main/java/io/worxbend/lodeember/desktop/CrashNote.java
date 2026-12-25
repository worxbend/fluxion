package io.worxbend.lodeember.desktop;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Tells a player what went wrong when there is no game to say it in. */
final class CrashNote {
    private CrashNote() {}

    /** What may help, in plain words. */
    static String advice(Throwable e) {
        String all = trace(e);
        if (all.contains("GLFW") || all.contains("OpenGL") || all.contains("Couldn't create window")) {
            return "No window could be opened. Lode & Ember needs a desktop session and a graphics driver with OpenGL 3.2.";
        }
        return "Lode & Ember has stopped because of an error. What was banked is saved.";
    }

    static String trace(Throwable e) {
        StringWriter text = new StringWriter();
        e.printStackTrace(new PrintWriter(text, true));
        return text.toString();
    }

    /** Leaves the details in a file and, if nobody watches a terminal, opens a message box with the desktop's own tool. */
    static void show(Throwable e, String advice) {
        String text = advice;
        Path file = Path.of(System.getProperty("java.io.tmpdir"), "lode-and-ember-error-" + ProcessHandle.current().pid() + ".txt");
        try {
            Files.writeString(file, trace(e));
            text += "\n\nDetails: " + file;
        } catch (IOException unwritable) {
            System.err.println("No error file: " + unwritable.getMessage());
        }
        System.err.println(text);
        if (System.getenv("DISPLAY") == null && System.getenv("WAYLAND_DISPLAY") == null || System.console() != null) {
            return;
        }
        for (List<String> box : List.of(List.of("zenity", "--error", "--no-markup", "--title=Lode & Ember", "--text=" + text),
                List.of("kdialog", "--title", "Lode & Ember", "--error", text))) {
            try {
                new ProcessBuilder(box).inheritIO().start().waitFor(10, TimeUnit.MINUTES);
                return;
            } catch (IOException notInstalled) {
                // Try the next one.
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
