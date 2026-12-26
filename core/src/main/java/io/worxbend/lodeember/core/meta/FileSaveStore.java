package io.worxbend.lodeember.core.meta;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * The profile as {@code profile.json} in a folder, with {@code profile.json.bak} beside it. A crash at any moment
 * leaves the old or the new profile; a damaged file is renamed and kept; a file from a newer game is never written over.
 */
final class FileSaveStore implements SaveStore, Closeable {
    private static final String MAIN = "profile.json";
    private static final String BACKUP = "profile.json.bak";

    /** Called before every step that changes the disk; tests throw from it to cut the power there. */
    interface Step {
        void before(String step) throws IOException;
    }

    private enum State { MISSING, GOOD, DAMAGED, TOO_NEW }

    private record Read(State state, Profile profile) {}

    private final Path dir;
    private final LongSupplier newSeed;
    private final Step step;
    private FileChannel lockFile;
    private FileLock lock;
    /** Another copy held the lock at the last try. */
    private boolean refused;
    /** The main file as it was when the profile was last handed out or written. */
    private String seen;

    FileSaveStore(Path dir, LongSupplier newSeed) {
        this(dir, newSeed, _ -> {});
    }

    FileSaveStore(Path dir, LongSupplier newSeed, Step step) {
        this.dir = dir;
        this.newSeed = newSeed;
        this.step = step;
    }

    @Override
    public synchronized Loaded load() {
        Read main = read(MAIN);
        seen = text(MAIN);
        if (main.state == State.GOOD) {
            return new Loaded(main.profile, Source.MAIN);
        }
        if (main.state == State.TOO_NEW) {
            return new Loaded(fresh(), Source.TOO_NEW);
        }
        Read backup = read(BACKUP);
        if (backup.state == State.TOO_NEW) {
            return new Loaded(fresh(), Source.TOO_NEW);
        }
        // Another copy of the game may be at work on these files: then they are only read.
        if (tryLock()) {
            putAsideIfDamaged(MAIN, main);
            putAsideIfDamaged(BACKUP, backup);
        }
        if (backup.state == State.GOOD) {
            return new Loaded(backup.profile, Source.BACKUP);
        }
        boolean nothing = main.state == State.MISSING && backup.state == State.MISSING;
        return new Loaded(fresh(), nothing ? Source.NEW : Source.NEW_AFTER_DAMAGE);
    }

    private Profile fresh() {
        return Profile.fresh(newSeed.getAsLong());
    }

    private Read read(String name) {
        Path file = dir.resolve(name);
        if (!Files.exists(file)) {
            return new Read(State.MISSING, null);
        }
        try {
            return new Read(State.GOOD, ProfileCodec.decode(Files.readString(file)));
        } catch (ProfileCodec.TooNew e) {
            return new Read(State.TOO_NEW, null);
        } catch (ProfileCodec.Damaged | IOException e) {
            return new Read(State.DAMAGED, null);
        }
    }

    private void putAsideIfDamaged(String name, Read read) {
        if (read.state != State.DAMAGED) {
            return;
        }
        try {
            putAside(name);
        } catch (IOException e) {
            // It stays where it is, and the next save tries again.
        }
    }

    private void putAside(String name) throws IOException {
        int n = 1;
        while (Files.exists(dir.resolve("profile.damaged-" + n + ".json"))) {
            n++;
        }
        step.before("put aside");
        Files.move(dir.resolve(name), dir.resolve("profile.damaged-" + n + ".json"));
    }

    @Override
    public synchronized void save(Profile profile) throws IOException {
        Files.createDirectories(dir);
        boolean late = refused;
        if (!tryLock()) {
            throw new IOException("Another copy of the game is using " + dir);
        }
        if (late && !Objects.equals(seen, text(MAIN))) {
            // The other copy has ended, but what it saved is newer than what this one began with.
            refused = true;
            throw new IOException("Another copy of the game has saved to " + dir);
        }
        Read main = read(MAIN);
        if (main.state == State.TOO_NEW || read(BACKUP).state == State.TOO_NEW) {
            throw new IOException("The save file belongs to a newer version of the game");
        }
        write("profile.json.tmp", ProfileCodec.encode(profile));
        if (main.state == State.GOOD) {
            write("profile.json.bak.tmp", Files.readString(dir.resolve(MAIN)));
            move("profile.json.bak.tmp", BACKUP);
        } else if (main.state == State.DAMAGED) {
            putAside(MAIN);
        }
        move("profile.json.tmp", MAIN);
        step.before("force folder");
        try (FileChannel folder = FileChannel.open(dir, StandardOpenOption.READ)) {
            folder.force(true);
        }
        seen = text(MAIN);
    }

    /** What is in a file, or null. */
    private String text(String name) {
        try {
            return Files.readString(dir.resolve(name));
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public synchronized boolean locked() {
        boolean late = refused;
        if (!tryLock()) {
            return refused;
        }
        refused = late && !Objects.equals(seen, text(MAIN));
        return refused;
    }

    private void write(String name, String text) throws IOException {
        ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
        int half = bytes.limit() / 2;
        int all = bytes.limit();
        step.before("open " + name);
        try (FileChannel out = FileChannel.open(dir.resolve(name), StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING)) {
            // In two parts, so that a test can stop in the middle of a file.
            for (int end : new int[] {half, all}) {
                step.before("write " + name);
                bytes.limit(end);
                while (bytes.hasRemaining()) {
                    out.write(bytes);
                }
            }
            step.before("force " + name);
            out.force(true);
        }
    }

    private void move(String from, String to) throws IOException {
        step.before("move " + from);
        Files.move(dir.resolve(from), dir.resolve(to), StandardCopyOption.ATOMIC_MOVE);
    }

    /** Taken with the first need to write and held until the game ends. */
    private boolean tryLock() {
        if (lock != null) {
            return true;
        }
        try {
            if (lockFile == null) {
                lockFile = FileChannel.open(dir.resolve("profile.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            }
            lock = lockFile.tryLock();
            refused = lock == null;
        } catch (OverlappingFileLockException e) {
            refused = true;
        } catch (IOException e) {
            refused = false;
        }
        return lock != null;
    }

    @Override
    public synchronized void close() throws IOException {
        if (lockFile != null) {
            lockFile.close();
            lockFile = null;
            lock = null;
        }
    }
}
