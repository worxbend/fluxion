package io.worxbend.lodeember.core.api;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Units of resources to pay, by resource id. Written like the tables of the design: {@code Cost.of("120 Fe 60 Co")}. */
public record Cost(Map<String, Integer> units) {
    public static final Cost FREE = new Cost(Map.of());

    private static final Map<String, String> SYMBOLS = Map.of("Fe", "res.iron", "Co", "res.coal", "Au", "res.gold",
            "Bs", "res.blastspar", "Rg", "res.rimeglass", "Em", "res.ember", "Hs", "res.heartstone");

    public Cost {
        units = Collections.unmodifiableMap(new LinkedHashMap<>(units));
    }

    public static Cost of(String text) {
        String[] parts = text.trim().split("\\s+");
        Map<String, Integer> units = new LinkedHashMap<>();
        for (int i = 0; i < parts.length; i += 2) {
            String id = i + 1 < parts.length ? SYMBOLS.get(parts[i + 1]) : null;
            if (id == null) {
                throw new IllegalArgumentException("Bad cost: " + text);
            }
            units.put(id, Integer.parseInt(parts[i]));
        }
        return new Cost(units);
    }

    public Cost plus(Cost other) {
        Map<String, Integer> sum = new LinkedHashMap<>(units);
        other.units.forEach((id, n) -> sum.merge(id, n, Integer::sum));
        return new Cost(sum);
    }

    /** Scaled and rounded up, never below 1 per resource. */
    public Cost times(float factor) {
        Map<String, Integer> scaled = new LinkedHashMap<>();
        units.forEach((id, n) -> scaled.put(id, Math.max(1, (int) Math.ceil(n * factor - 1e-4))));
        return new Cost(scaled);
    }

    public boolean coveredBy(Map<String, Integer> stock) {
        return units.entrySet().stream().allMatch(e -> stock.getOrDefault(e.getKey(), 0) >= e.getValue());
    }
}
