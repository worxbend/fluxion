package io.worxbend.lodeember.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Window;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.GdxNativesLoader;
import io.worxbend.lodeember.client.gfx.Palette;
import java.io.File;
import java.nio.ByteBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;

/** The picture in the task bar: a lump of ember in split rock, drawn at 16 px and scaled up in whole steps. */
final class WindowIcon {
    /** k outline, d to l rock from dark to light, r to w ember from dark to bright. */
    private static final String[] ART = {
            "......kkkk......",
            "....kkllllkk....",
            "...kllllmmmmk...",
            "..kllmmmmkmmdk..",
            ".kllmmkkroymddk.",
            ".klmmkroooyrkdk.",
            "klmmkrooyyyorkdk",
            "klmkrooyywyyorkk",
            "kmmkrooywwwyorkk",
            "kmmkkrooywyyorkk",
            "kmdmkkrooyyorkdk",
            ".kmddkkrooorkdk.",
            ".kmdmmdkrrkkddk.",
            "..kddmmddkkddk..",
            "...kkdddddddk...",
            ".....kkkkkkk....",
    };
    private static final int[] SIZES = {16, 32, 48, 128};

    private WindowIcon() {}

    private static int color(char c) {
        return switch (c) {
            case 'k' -> Palette.INK[0];
            case 'd' -> Palette.SLATE[1];
            case 'm' -> Palette.SLATE[2];
            case 'l' -> Palette.SLATE[4];
            case 'r' -> Palette.EMBER[2];
            case 'o' -> Palette.EMBER[4];
            case 'y' -> Palette.EMBER[5];
            case 'w' -> Palette.EMBER[6];
            default -> -1;
        };
    }

    /** @param size a multiple of 16 */
    private static Pixmap draw(int size) {
        Pixmap p = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        p.setBlending(Pixmap.Blending.None);
        int unit = size / 16;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int rgb = color(ART[y / unit].charAt(x / unit));
                p.drawPixel(x, y, rgb < 0 ? 0 : Palette.rgba(rgb, 255));
            }
        }
        return p;
    }

    /** For the packages, which want a file. */
    static void write(String path) {
        GdxNativesLoader.load();
        Pixmap p = draw(256);
        PixmapIO.writePNG(new FileHandle(new File(path).getAbsoluteFile()), p);
        p.dispose();
    }

    /** Wayland has no such thing: there the desktop entry names the icon. */
    static void set(Lwjgl3Window window) {
        if (GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_X11) {
            set(window.getWindowHandle());
        }
    }

    private static void set(long window) {
        Pixmap[] all = new Pixmap[SIZES.length];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GLFWImage.Buffer images = GLFWImage.malloc(all.length, stack);
            for (int i = 0; i < all.length; i++) {
                all[i] = draw(SIZES[i]);
                ByteBuffer pixels = all[i].getPixels();
                images.position(i).width(SIZES[i]).height(SIZES[i]).pixels(pixels);
            }
            GLFW.glfwSetWindowIcon(window, images.position(0));
        }
        for (Pixmap p : all) {
            p.dispose();
        }
    }
}
