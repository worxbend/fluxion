package io.worxbend.lodeember.client.audio;

import com.badlogic.gdx.Audio;
import com.badlogic.gdx.audio.AudioDevice;
import com.badlogic.gdx.audio.Sound;
import io.worxbend.lodeember.client.app.Settings;
import io.worxbend.lodeember.core.util.Rng;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The real thing: renders the sound table in the background, hands it to libGDX, and streams music and ambience from a
 * thread of its own. Sounds asked for before they are ready are skipped.
 */
public final class AudioEngine implements AudioOut {
    /** Sources the backend has to offer: voices, loops and the music stream. */
    public static final int SOURCES = 48;

    private static final int BLOCK = 1024;
    private static final int HAND_OVER_PER_TICK = 6;
    private static final int KEPT_TRACKS = 3;
    private static final float DIP = 0.5f;

    private record Take(SoundDef def, short[] samples) {}

    private record Loaded(SoundDef def, List<Sound> takes, List<Integer> ticks) {}

    private static final class Loop {
        final Sound sound;
        final long voice;
        float level;
        float gain;
        float pan;
        float pitch;
        boolean asked;

        Loop(Sound sound, float pan, float pitch) {
            this.sound = sound;
            voice = sound.loop(0, pitch, pan);
        }
    }

    private final Audio audio;
    private final Settings settings;
    private final Mixer mixer = new Mixer();
    private final VoicePool voices = new VoicePool();
    private final Rng vary = new Rng(7);
    private final Map<String, Loaded> loaded = new HashMap<>();
    private final Map<String, Loop> loops = new HashMap<>();
    private final Queue<Take> rendered = new ConcurrentLinkedQueue<>();
    private final Map<String, Mixer.Track> tracks = new ConcurrentHashMap<>();
    private final Map<String, short[]> beds = new ConcurrentHashMap<>();
    private final List<String> recent = new ArrayList<>();
    private final ExecutorService baker;
    private volatile boolean closed;
    private Thread stream;
    private long now;
    private long seed = 1;
    /** Track and seed that should be playing; the baking thread looks at it too. */
    private volatile String wanted;
    private String playing;
    private String wantedBed;
    private String playingBed;
    private boolean muffled;

    public AudioEngine(Audio audio, Settings settings) {
        this.audio = audio;
        this.settings = settings;
        baker = Executors.newSingleThreadExecutor(task -> {
            Thread t = new Thread(task, "audio-bake");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        // The title music first, then the effects: by the time a run starts they are long done.
        music("mus.title", 1);
        for (SoundDef def : SoundTable.ALL.all()) {
            baker.execute(() -> {
                for (int v = 0; v < def.variants() && !closed; v++) {
                    rendered.add(new Take(def, def.render(v)));
                }
            });
        }
        openStream();
    }

    private void openStream() {
        AudioDevice device;
        try {
            device = audio.newAudioDevice(SoundDef.RATE, true);
        } catch (RuntimeException e) {
            System.err.println("No music: " + e.getMessage());
            return;
        }
        stream = new Thread(() -> stream(device), "audio-stream");
        stream.setDaemon(true);
        stream.setPriority(Thread.MAX_PRIORITY);
        stream.start();
    }

    private void stream(AudioDevice device) {
        short[] block = new short[BLOCK];
        long start = System.nanoTime();
        long written = 0;
        try {
            while (!closed) {
                mixer.fill(block);
                device.writeSamples(block, 0, block.length);
                written += block.length;
                // Without a sound card writing returns at once; the clock keeps this from running wild.
                long ahead = written * 1_000_000_000L / SoundDef.RATE - (System.nanoTime() - start);
                if (ahead > 500_000_000L) {
                    Thread.sleep((ahead - 250_000_000L) / 1_000_000);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            System.err.println("Music stopped: " + e.getMessage());
        } finally {
            device.dispose();
        }
    }

    @Override
    public void play(String id, float gain, float pan, float pitch) {
        Loaded l = loaded.get(id);
        float volume = volume(gain);
        if (l == null || l.def().loop() || volume < 0.004f || !voices.admit(id, l.def().priority(), now)) {
            return;
        }
        int take = vary.below(l.takes().size());
        Sound sound = l.takes().get(take);
        long voice = sound.play(Math.min(1, volume), pitch, side(pan));
        if (voice >= 0) {
            long ends = now + (long) (l.ticks().get(take) / pitch) + 1;
            voices.add(new VoicePool.Voice(id, l.def().priority(), now, ends, () -> sound.stop(voice)));
        }
    }

    @Override
    public void loop(String id, float gain, float pan, float pitch) {
        Loaded l = loaded.get(id);
        if (l == null || !l.def().loop()) {
            return;
        }
        Loop loop = loops.computeIfAbsent(id, _ -> new Loop(l.takes().getFirst(), side(pan), pitch));
        loop.asked = true;
        loop.gain = gain;
        loop.pan = pan;
        loop.pitch = pitch;
    }

    private float volume(float gain) {
        return gain * settings.volume * settings.effectsVolume * (muffled ? DIP : 1);
    }

    private float side(float pan) {
        // Never all the way: a sound in one ear only is unpleasant on headphones.
        return settings.mono ? 0 : Math.clamp(pan, -1, 1) * 0.8f;
    }

    @Override
    public void music(String track, int intensity) {
        mixer.intensity(intensity);
        if (track == null || !Score.ALL.has(track)) {
            wanted = null;
            return;
        }
        String key = track + "#" + seed;
        if (key.equals(wanted)) {
            return;
        }
        wanted = key;
        if (!tracks.containsKey(key)) {
            long motifs = seed;
            baker.execute(() -> {
                // The player may have moved on while this was waiting.
                if (key.equals(wanted)) {
                    Score score = Score.ALL.get(track);
                    short[][] stems = Composer.render(score, motifs);
                    tracks.put(key, new Mixer.Track(key, stems, stems[0].length / Score.BARS));
                }
            });
        }
    }

    @Override
    public void seed(long newSeed) {
        seed = newSeed;
    }

    @Override
    public void ambience(String biome) {
        if (biome == null ? wantedBed == null : biome.equals(wantedBed)) {
            return;
        }
        wantedBed = biome;
        if (biome != null && !beds.containsKey(biome)) {
            baker.execute(() -> beds.put(biome, Composer.ambience(biome, 1)));
        }
    }

    @Override
    public void calm() {
        mixer.calm();
    }

    @Override
    public void duck() {
        mixer.duck();
    }

    @Override
    public void muffle(boolean on) {
        muffled = on;
        mixer.muffle(on);
    }

    @Override
    public void tick() {
        now++;
        for (int i = 0; i < HAND_OVER_PER_TICK && !rendered.isEmpty(); i++) {
            load(rendered.remove());
        }
        mixer.volume(settings.volume * settings.musicVolume, settings.volume * settings.ambienceVolume);
        changeMusic();
        changeBed();
        loops.values().removeIf(l -> !turn(l));
    }

    private void load(Take take) {
        Sound sound;
        try {
            sound = audio.newSound(new Wav(take.def().id(), take.samples(), SoundDef.RATE));
        } catch (RuntimeException e) {
            System.err.println("No sound for " + take.def().id() + ": " + e.getMessage());
            return;
        }
        Loaded l = loaded.computeIfAbsent(take.def().id(), _ -> new Loaded(take.def(), new ArrayList<>(), new ArrayList<>()));
        l.takes().add(sound);
        l.ticks().add(take.samples().length * 60 / SoundDef.RATE);
    }

    private void changeMusic() {
        if (wanted == null && playing != null) {
            mixer.play(null);
            playing = null;
        } else if (wanted != null && !wanted.equals(playing) && tracks.containsKey(wanted)) {
            mixer.play(tracks.get(wanted));
            playing = wanted;
            recent.remove(wanted);
            recent.add(wanted);
            if (recent.size() > KEPT_TRACKS) {
                recent.removeFirst();
            }
            // A track is about 5 MB. What was baked and never played goes as well.
            tracks.keySet().retainAll(recent);
        }
    }

    private void changeBed() {
        if (wantedBed == null && playingBed != null) {
            mixer.bed(null);
            playingBed = null;
        } else if (wantedBed != null && !wantedBed.equals(playingBed) && beds.containsKey(wantedBed)) {
            mixer.bed(beds.get(wantedBed));
            playingBed = wantedBed;
        }
    }

    /** One tick of a loop. False when it has faded out and is gone. */
    private boolean turn(Loop l) {
        l.level = Math.clamp(l.level + (l.asked ? 0.2f : -0.1f), 0, 1);
        l.asked = false;
        if (l.level == 0) {
            l.sound.stop(l.voice);
            return false;
        }
        l.sound.setPitch(l.voice, l.pitch);
        l.sound.setPan(l.voice, side(l.pan), Math.min(1, volume(l.gain) * l.level));
        return true;
    }

    /** Sounds ready to play so far. */
    int ready() {
        return loaded.size();
    }

    @Override
    public void dispose() {
        closed = true;
        baker.shutdownNow();
        if (stream != null) {
            try {
                stream.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        loaded.values().forEach(l -> l.takes().forEach(Sound::dispose));
    }
}
