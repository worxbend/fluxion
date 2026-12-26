package io.worxbend.lodeember.client.screen;

import io.worxbend.lodeember.client.gfx.Palette;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** The short lines of news at the top of the HUD: which stand there now, and which have to wait or go. */
final class Notices {
    /** Ticks a line stays, and how many stand there at once. */
    private static final int STAY = 150;
    private static final int LINES = 2;
    /** Praise that may wait for its turn. */
    private static final int WAITING = 2;

    /** What goes first when there is not room for all. */
    enum Rank { WARNING, NEWS, PRAISE }

    static final class Line {
        private final String text;
        private final int rgb;
        private final Rank rank;
        private int age;

        private Line(String text, int rgb, Rank rank) {
            this.text = text;
            this.rgb = rgb;
            this.rank = rank;
        }

        String text() {
            return text;
        }

        /** Fades at the end. */
        int color() {
            return age < STAY - 20 ? rgb : Palette.mix(rgb, Palette.INK[1], (age - STAY + 20) / 25f);
        }
    }

    private final List<Line> shown = new ArrayList<>();
    private final Deque<Line> praise = new ArrayDeque<>();

    static Rank rank(String id) {
        if (id.startsWith("msg.siege_") || id.startsWith("msg.wave_") || id.equals("msg.wake_warning")) {
            return Rank.WARNING;
        }
        // What a layer or a glutton is about has to be known now; the rest of the good news can wait.
        return id.startsWith("msg.joy.") && !id.startsWith("msg.joy.layer_") && !id.equals("msg.joy.glutton") ? Rank.PRAISE : Rank.NEWS;
    }

    /** Warnings first, and they push praise out. Of praise one line at a time: the next waits, and what is too much is dropped. */
    void say(String text, int rgb, Rank rank) {
        Line line = new Line(text, rgb, rank);
        if (rank == Rank.PRAISE) {
            if (praise.size() < WAITING && !has(praise, text) && !has(shown, text)) {
                praise.add(line);
            }
            cheer();
            return;
        }
        if (rank == Rank.WARNING) {
            praise.clear();
            shown.removeIf(l -> l.rank == Rank.PRAISE);
        }
        shown.removeIf(l -> l.text.equals(text));
        int at = 0;
        while (at < shown.size() && shown.get(at).rank.compareTo(rank) < 0) {
            at++;
        }
        shown.add(at, line);
        while (shown.size() > LINES) {
            shown.removeLast();
        }
    }

    private static boolean has(Iterable<Line> lines, String text) {
        for (Line l : lines) {
            if (l.text.equals(text)) {
                return true;
            }
        }
        return false;
    }

    /** Lets the next praise in when there is room for it and nothing to warn of. */
    private void cheer() {
        if (!praise.isEmpty() && shown.size() < LINES && shown.stream().allMatch(l -> l.rank == Rank.NEWS)) {
            shown.add(praise.remove());
        }
    }

    void tick() {
        shown.forEach(l -> l.age++);
        shown.removeIf(l -> l.age > STAY);
        cheer();
    }

    List<Line> shown() {
        return Collections.unmodifiableList(shown);
    }
}
