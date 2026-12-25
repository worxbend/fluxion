package io.worxbend.lodeember.client.audio;

import java.util.ArrayList;
import java.util.List;

/** Decides which sounds may play at once, art-audio.md 10.1: a crowded moment should stay readable. */
final class VoicePool {
    static final int MAX = 32;
    static final int MAX_SAME = 3;
    /** Ticks before the same id may start again; 2 is about 30 ms. */
    static final int GAP = 2;

    /** @param ends tick after which it is over @param handle what the player needs to stop it */
    record Voice(String id, int priority, long started, long ends, Runnable stop) {}

    private final List<Voice> playing = new ArrayList<>();

    /** Makes room and says yes, or says no. A sound that has to give way is stopped here. */
    boolean admit(String id, int priority, long now) {
        playing.removeIf(v -> v.ends() <= now);
        Voice oldestSame = null;
        int same = 0;
        for (Voice v : playing) {
            if (v.id().equals(id)) {
                if (now - v.started() < GAP) {
                    return false;
                }
                same++;
                oldestSame = oldestSame == null || v.started() < oldestSame.started() ? v : oldestSame;
            }
        }
        if (same >= MAX_SAME) {
            drop(oldestSame);
        } else if (playing.size() >= MAX) {
            Voice weakest = playing.getFirst();
            for (Voice v : playing) {
                if (v.priority() > weakest.priority()
                        || v.priority() == weakest.priority() && v.started() < weakest.started()) {
                    weakest = v;
                }
            }
            if (weakest.priority() < priority) {
                return false;
            }
            drop(weakest);
        }
        return true;
    }

    void add(Voice voice) {
        playing.add(voice);
    }

    int size() {
        return playing.size();
    }

    private void drop(Voice voice) {
        voice.stop().run();
        playing.remove(voice);
    }
}
