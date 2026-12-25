package io.worxbend.lodeember.client.audio;

import java.util.ArrayList;
import java.util.List;

/** What the important sounds mean, in words, for players who do not hear them. The HUD draws the list. */
public final class Captions {
    /** Ticks a line stays. */
    public static final int LIFE = 150;
    private static final int MAX = 3;

    /** @param toX direction from the player, 0, 0 for no arrow */
    public record Line(String text, float toX, float toY, int age) {}

    private final List<Line> lines = new ArrayList<>();

    void say(String text, float toX, float toY) {
        lines.removeIf(l -> l.text().equals(text));
        lines.addFirst(new Line(text, toX, toY, 0));
        while (lines.size() > MAX) {
            lines.removeLast();
        }
    }

    void tick() {
        lines.replaceAll(l -> new Line(l.text(), l.toX(), l.toY(), l.age() + 1));
        lines.removeIf(l -> l.age() >= LIFE);
    }

    /** Newest first. */
    public List<Line> lines() {
        return lines;
    }
}
