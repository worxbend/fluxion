package io.worxbend.lodeember.core.util;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.function.Function;

/** Definitions by stable id, iterated in registration order. */
public final class Registry<T> {
    private final String what;
    private final Function<T, String> idOf;
    private final Map<String, T> byId = new LinkedHashMap<>();

    public Registry(String what, Function<T, String> idOf) {
        this.what = what;
        this.idOf = idOf;
    }

    public void add(T def) {
        if (byId.putIfAbsent(idOf.apply(def), def) != null) {
            throw new IllegalStateException("Duplicate " + what + ": " + idOf.apply(def));
        }
    }

    /** Throws if the id is unknown: a typo must fail loudly. */
    public T get(String id) {
        T def = byId.get(id);
        if (def == null) {
            throw new NoSuchElementException("Unknown " + what + ": " + id);
        }
        return def;
    }

    public boolean has(String id) {
        return byId.containsKey(id);
    }

    public Collection<T> all() {
        return Collections.unmodifiableCollection(byId.values());
    }

    public int size() {
        return byId.size();
    }
}
