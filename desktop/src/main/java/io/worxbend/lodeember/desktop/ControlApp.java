package io.worxbend.lodeember.desktop;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import io.worxbend.lodeember.client.app.GameApp;
import io.worxbend.lodeember.client.app.Screen;
import io.worxbend.lodeember.client.input.Action;
import io.worxbend.lodeember.client.input.Bindings;
import io.worxbend.lodeember.client.screen.PlayScreen;
import io.worxbend.lodeember.core.api.GameEvent;
import io.worxbend.lodeember.core.api.PlayerInput;
import io.worxbend.lodeember.core.api.Run;
import io.worxbend.lodeember.core.api.RunView;
import io.worxbend.lodeember.core.scenario.Scenario;
import io.worxbend.lodeember.core.scenario.Scenarios;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Lets a tool play the game: it stands still until an order arrives, does it, and answers with what happened. Orders are
 * JSON objects with an {@code op}; docs/testing.md lists them. The window shows the state between orders.
 */
final class ControlApp implements ApplicationListener {
    private static final Map<Action, Integer> KEYS = Map.of(Action.LEFT, PlayerInput.LEFT, Action.RIGHT, PlayerInput.RIGHT, Action.JUMP,
            PlayerInput.JUMP, Action.FIRE, PlayerInput.FIRE, Action.DRILL, PlayerInput.DRILL, Action.UTILITY, PlayerInput.UTILITY,
            Action.INTERACT, PlayerInput.INTERACT);

    private final Bindings keys = new Bindings();
    private final Scenario.Script miner = Scenarios.miner();
    private long pilotTicks;
    private static final long IDLE_LIMIT = Long.getLong("lodeember.control.idleMinutes", 15) * 60_000_000_000L;
    private static final int MAX_TICKS = 60 * 60 * 10;
    /** Counted, but not listed one by one. */
    private static final Set<String> NOISY = Set.of("Cue", "Dug", "EnemyHurt", "Beam", "Reaction");
    private static final int MAX_LISTED = 60;

    private final GameApp game;
    private final Path socket;
    private final Map<String, Integer> eventCounts = new TreeMap<>();
    private final List<Object> events = new ArrayList<>();
    private final Set<String> stopOn = new HashSet<>();
    private final Set<String> problems = new java.util.LinkedHashSet<>();
    private String stoppedBy;
    private ControlServer server;
    private long lastOrder;
    private Live live;

    ControlApp(GameApp game, Path socket) {
        this.game = game;
        this.socket = socket;
    }

    @Override
    public void create() {
        game.create();
        game.screens().listen(this::note);
        game.draw();
        server = new ControlServer(socket);
        lastOrder = System.nanoTime();
        System.out.println("Control: ready");
    }

    @Override
    public void render() {
        // Waiting here keeps the processor free while the tester thinks.
        ControlServer.Order order = live != null ? live.order : server.next(50);
        if (order == null) {
            if (System.nanoTime() - lastOrder > IDLE_LIMIT) {
                System.out.println("Control: no orders for a long time, closing");
                Gdx.app.exit();
            }
            game.draw();
            return;
        }
        String answer;
        try {
            Map<String, Object> result;
            if (live != null) {
                result = live.frame();
            } else {
                JsonValue o = new JsonReader().parse(order.line());
                if (o.getString("op", "").equals("live")) {
                    live = new Live(order, o.getFloat("seconds", 5));
                    result = null;
                } else {
                    result = obey(o);
                }
            }
            if (result == null) {
                return;
            }
            Map<String, Object> all = Inspector.map("ok", true);
            all.putAll(result);
            answer = Json.write(all);
        } catch (IllegalArgumentException | com.badlogic.gdx.utils.SerializationException e) {
            answer = live != null ? crash(e) : Json.write(Inspector.map("ok", false, "error", e.getMessage()));
        } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
            answer = crash(e);
        }
        live = null;
        lastOrder = System.nanoTime();
        order.answer().complete(answer);
    }

    private static String crash(Throwable e) {
        StringWriter trace = new StringWriter();
        e.printStackTrace(new PrintWriter(trace));
        System.err.print(trace);
        return Json.write(Inspector.map("ok", false, "crash", true, "error", trace.toString()));
    }

    private Map<String, Object> obey(JsonValue o) {
        String op = o.getString("op", "");
        return switch (op) {
            case "state" -> where();
            case "map" -> Inspector.map("map", Inspector.map(playing(), limit(o, "columns", 80, 200), limit(o, "rows", 36, 200),
                    limit(o, "step", 8, 64)));
            case "step" -> step(o);
            case "wait" -> await(o.getString("screen"), o.getFloat("seconds", 30));
            case "shot" -> {
                game.draw();
                yield Inspector.map("path", save(o.getString("path")), "glError", glError());
            }
            case "command" -> {
                Run run = (Run) playing();
                run.command(Orders.command(o.getString("name"), o.get("args")));
                yield Inspector.map("queued", o.getString("name"));
            }
            case "quit" -> {
                Gdx.app.exit();
                yield Inspector.map("bye", true);
            }
            default -> throw new IllegalArgumentException("Unknown op: \"" + op + "\". Known: state, map, step, wait, shot, command, live, quit");
        };
    }

    /** Holds keys, aims, and lets time pass. Stops early at an event named in {@code stop} or when a run ends. */
    private Map<String, Object> step(JsonValue o) {
        int ticks = limit(o, "ticks", 1, MAX_TICKS);
        forget();
        if (o.has("stop")) {
            stopOn.addAll(Arrays.asList(o.get("stop").asStringArray()));
        }
        if (o.has("hold")) {
            Map<Integer, Integer> keys = new LinkedHashMap<>();
            for (JsonValue k : o.get("hold")) {
                keys.put(Orders.code(k.name), k.asInt());
            }
            keys.forEach(game.input()::inject);
        }
        if (o.has("wheel")) {
            game.input().turn(o.getInt("wheel"));
        }
        float[] aim = o.has("aim") ? pair(o, "aim") : null;
        if (o.has("pointer")) {
            float[] at = pair(o, "pointer");
            game.input().point(at[0], at[1]);
        }
        int every = o.getInt("every", 0);
        List<Object> shots = new ArrayList<>();
        int done = 0;
        while (done < ticks && stoppedBy == null) {
            Screen top = game.screens().top();
            if (aim != null && top.run() != null) {
                game.aim(top.run().player().body().centerX() + aim[0], top.run().player().body().centerY() + aim[1]);
            }
            if (o.getBoolean("bot", false) && !pilot(top)) {
                stoppedBy = name(top);
                break;
            }
            tick();
            done++;
            RunView run = run();
            if (run != null && done % 10 == 0) {
                problems.addAll(Inspector.problems(run));
            }
            if (every > 0 && done % every == 0) {
                game.draw();
                shots.add(save(o.getString("prefix") + "-" + String.format("%05d", done) + ".png"));
            }
            if (top != game.screens().top() && top.run() != null && game.screens().open().stream().noneMatch(s -> s == top)) {
                stoppedBy = "the run closed";
            }
        }
        // Keys do not stay down into the next order unless it says so.
        game.input().releaseAll();
        game.draw();
        Map<String, Object> out = Inspector.map("ticks", done, "stoppedBy", stoppedBy, "glError", glError());
        if (!shots.isEmpty()) {
            out.put("shots", shots);
        }
        out.putAll(happened());
        out.putAll(where());
        return out;
    }

    /** The bot at the keys. False on a screen that needs somebody who can read. */
    private boolean pilot(Screen top) {
        long now = pilotTicks++;
        boolean playing = top instanceof PlayScreen;
        String screen = name(top);
        PlayerInput in = playing ? miner.input(top.run().tick(), top.run()) : PlayerInput.NONE;
        KEYS.forEach((action, button) -> game.input().hold(keys.codes(action)[0], (in.buttons() & button) != 0));
        game.input().hold(Input.Keys.NUM_1, (screen.equals("LevelUpScreen") || screen.equals("CacheScreen")) && now % 30 == 29);
        // It opens a panel now and then by pressing E near a building.
        boolean strayed = screen.equals("BuildingScreen") || screen.equals("GateScreen") || screen.equals("MapScreen")
                || screen.equals("BriefingScreen");
        game.input().hold(Input.Keys.ESCAPE, strayed && now % 30 == 29);
        if (playing) {
            game.aim(in.aimX(), in.aimY());
        }
        return playing || strayed || screen.equals("LevelUpScreen") || screen.equals("CacheScreen");
    }

    /** A bad argument inside the game is a bug of the game, not a mistake in the order. */
    private void tick() {
        try {
            game.advance(1);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("The game failed", e);
        }
    }

    /** Lets real time pass until a screen is on top, for loading. */
    private Map<String, Object> await(String screen, float seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (!name(game.screens().top()).equals(screen)) {
            if (System.nanoTime() > end) {
                throw new IllegalArgumentException("Still on " + name(game.screens().top()) + " after " + seconds + " s");
            }
            tick();
            game.draw();
            try {
                Thread.sleep(8);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return where();
    }

    /** Real time: libGDX drives the frames, so the real keyboard and mouse work and the frame times mean something. */
    private final class Live {
        private final ControlServer.Order order;
        private final long end;
        private final float[] work;
        private final float[] gap;
        private int n;
        private long last = System.nanoTime();

        Live(ControlServer.Order order, float seconds) {
            if (!(seconds > 0 && seconds <= 600)) {
                throw new IllegalArgumentException("seconds must be above 0 and at most 600");
            }
            this.order = order;
            end = last + (long) (seconds * 1e9);
            work = new float[(int) (seconds * 200) + 1];
            gap = new float[work.length];
            forget();
            Gdx.graphics.setForegroundFPS(60);
        }

        /** One frame. Returns the answer when time is up, else null. */
        Map<String, Object> frame() {
            long now = System.nanoTime();
            if (n > 0) {
                gap[n - 1] = (now - last) / 1e6f;
            }
            last = now;
            if (now < end && n < work.length) {
                game.render();
                // Waits for the graphics card, so that its time counts.
                Gdx.gl.glFinish();
                work[n++] = (System.nanoTime() - now) / 1e6f;
                return null;
            }
            Gdx.graphics.setForegroundFPS(0);
            game.input().releaseAll();
            game.draw();
            Map<String, Object> out = Inspector.map("frames", n, "workMs", spread(work, n), "frameMs", spread(gap, n),
                    "renderer", Gdx.gl.glGetString(GL20.GL_RENDERER), "glError", glError());
            out.putAll(happened());
            out.putAll(where());
            return out;
        }
    }

    private static Map<String, Object> spread(float[] all, int n) {
        float[] a = Arrays.copyOf(all, n);
        Arrays.sort(a);
        return Inspector.map("median", a[n / 2], "p95", a[n * 95 / 100], "p99", a[n * 99 / 100], "worst", a[n - 1]);
    }

    private void forget() {
        eventCounts.clear();
        events.clear();
        stopOn.clear();
        problems.clear();
        stoppedBy = null;
    }

    private void note(GameEvent e) {
        String name = e.getClass().getSimpleName();
        eventCounts.merge(name, 1, Integer::sum);
        if (!NOISY.contains(name) && events.size() < MAX_LISTED) {
            Map<String, Object> entry = Inspector.map("event", name, "tick", run() == null ? -1 : run().tick());
            entry.putAll(Json.fields((Record) e));
            events.add(entry);
        }
        if (stopOn.contains(name)) {
            stoppedBy = name;
        }
    }

    private Map<String, Object> happened() {
        return Inspector.map("eventCounts", new TreeMap<>(eventCounts), "events", List.copyOf(events), "problemsSeen", List.copyOf(problems));
    }

    private Map<String, Object> where() {
        Map<String, Object> out = Inspector.map("screens", game.screens().open().stream().map(ControlApp::name).toList());
        RunView run = run();
        if (run != null) {
            out.put("run", Inspector.state(run));
        }
        return out;
    }

    private static String name(Screen s) {
        return s.getClass().getSimpleName();
    }

    /** The run in play, also under a pause or level-up overlay. */
    private RunView run() {
        return game.screens().open().stream().map(Screen::run).filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private RunView playing() {
        RunView run = run();
        if (run == null) {
            throw new IllegalArgumentException("No run on screen, only " + game.screens().open().stream().map(ControlApp::name).toList());
        }
        return run;
    }

    private static float[] pair(JsonValue o, String name) {
        float[] v = o.get(name).asFloatArray();
        if (v.length != 2) {
            throw new IllegalArgumentException(name + " wants two numbers");
        }
        return v;
    }

    private static int limit(JsonValue o, String name, int normal, int max) {
        int v = o.getInt(name, normal);
        if (v < 1 || v > max) {
            throw new IllegalArgumentException(name + " must be 1 to " + max);
        }
        return v;
    }

    private static String save(String path) {
        File file = new File(path).getAbsoluteFile();
        Pixmap p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        PixmapIO.writePNG(new FileHandle(file), p, 1, true);
        p.dispose();
        return file.getPath();
    }

    private static String glError() {
        int e = Gdx.gl.glGetError();
        return e == GL20.GL_NO_ERROR ? null : "0x" + Integer.toHexString(e);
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
        if (server != null) {
            server.close();
        }
        game.dispose();
    }
}
