package io.github.smallling.mcguide.guide;

import java.util.EnumMap;
import java.util.Map;

/** A value snapshot. Contains no ItemStacks, player or world references. */
public record Bag(Map<Kind, Integer> counts) {
    public Bag { counts = Map.copyOf(counts); }

    public int count(Kind kind) { return counts.getOrDefault(kind, 0); }
    public boolean has(Kind kind) { return count(kind) > 0; }
    public boolean empty() { return counts.isEmpty(); }

    public static final class Builder {
        private final EnumMap<Kind, Integer> counts = new EnumMap<>(Kind.class);

        public Builder add(Kind kind, int count) {
            if (count > 0) counts.merge(kind, count, Integer::sum);
            return this;
        }

        public Bag build() { return new Bag(counts); }
    }
}
