package io.worxbend.lodeember.core.meta;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.zip.CRC32;

/**
 * The text of a save file, engine.md section 12. A change of the format raises {@link #VERSION} and adds one entry to
 * {@link #MIGRATIONS}, with an example file of the old version among the test resources.
 */
final class ProfileCodec {
    static final String FORMAT = "lode-ember-profile";
    static final int VERSION = 1;

    /** Entry i turns the data of version i + 1 into version i + 2. */
    private static final List<UnaryOperator<Map<String, Object>>> MIGRATIONS = List.of();

    /** Not a save file, or a damaged one. */
    static final class Damaged extends Exception {
        private static final long serialVersionUID = 1;

        Damaged(String message) {
            super(message);
        }
    }

    /** Written by a newer version of the game: not ours to touch. */
    static final class TooNew extends Exception {
        private static final long serialVersionUID = 1;

        TooNew(long version) {
            super("Save file version " + version + ", this game knows " + VERSION);
        }
    }

    private ProfileCodec() {}

    static String encode(Profile p) {
        Map<String, Object> data = new TreeMap<>();
        data.put("bank", p.bank());
        data.put("buildings", p.buildings());
        data.put("unlocked", p.unlocked());
        data.put("loadout", p.loadout());
        data.put("seals", p.seals());
        data.put("runs", p.runs());
        data.put("extractions", p.extractions());
        data.put("hazardUnlocked", p.hazardUnlocked());
        data.put("hintsDone", p.hintsDone());
        data.put("nextSeed", p.nextSeed());
        data.put("records", p.records());
        String body = Json.write(data);
        return "{\"format\":\"" + FORMAT + "\",\"version\":" + VERSION + ",\"crc32\":\"" + crc(body) + "\",\"data\":" + body + "}\n";
    }

    private static String crc(String text) {
        CRC32 crc = new CRC32();
        crc.update(text.getBytes(StandardCharsets.UTF_8));
        return String.format("%08x", crc.getValue());
    }

    static Profile decode(String text) throws Damaged, TooNew {
        try {
            Map<String, Object> file = map(Json.parse(text));
            if (!FORMAT.equals(file.get("format"))) {
                throw new Damaged("not a profile");
            }
            long version = number(file, "version");
            if (version > VERSION) {
                throw new TooNew(version);
            }
            Map<String, Object> data = map(file.get("data"));
            if (version < 1 || !crc(Json.write(data)).equals(file.get("crc32"))) {
                throw new Damaged("checksum does not match");
            }
            for (int v = (int) version; v < VERSION; v++) {
                data = MIGRATIONS.get(v - 1).apply(data);
            }
            return new Profile(counts(data, "bank"), counts(data, "buildings"), ids(data, "unlocked"),
                    texts(data, "loadout"), (int) number(data, "seals"), (int) number(data, "runs"),
                    (int) number(data, "extractions"), (int) number(data, "hazardUnlocked"), ids(data, "hintsDone"),
                    number(data, "nextSeed"),
                    // Not in saves of the first releases.
                    data.containsKey("records") ? counts(data, "records") : Map.of());
        } catch (Json.BadJson e) {
            throw new Damaged(e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object value) throws Damaged {
        if (value instanceof Map<?, ?> m) {
            // The reader makes no other keys than strings.
            return (Map<String, Object>) m;
        }
        throw new Damaged("wanted an object");
    }

    private static long number(Map<String, Object> from, String key) throws Damaged {
        if (from.get(key) instanceof Long n) {
            return n;
        }
        throw new Damaged("wanted a number: " + key);
    }

    private static Map<String, Integer> counts(Map<String, Object> from, String key) throws Damaged {
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, Object> all = map(from.get(key));
        for (String id : all.keySet()) {
            counts.put(id, (int) number(all, id));
        }
        return counts;
    }

    private static Map<String, String> texts(Map<String, Object> from, String key) throws Damaged {
        Map<String, String> texts = new TreeMap<>();
        for (Map.Entry<String, Object> e : map(from.get(key)).entrySet()) {
            texts.put(e.getKey(), text(e.getValue()));
        }
        return texts;
    }

    private static Set<String> ids(Map<String, Object> from, String key) throws Damaged {
        if (!(from.get(key) instanceof List<?> list)) {
            throw new Damaged("wanted a list: " + key);
        }
        Set<String> ids = new TreeSet<>();
        for (Object o : list) {
            ids.add(text(o));
        }
        return ids;
    }

    private static String text(Object value) throws Damaged {
        if (value instanceof String s) {
            return s;
        }
        throw new Damaged("wanted a text");
    }
}
