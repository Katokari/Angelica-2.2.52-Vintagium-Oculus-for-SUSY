package net.coderbot.iris.shaderpack.materialmap;

import net.coderbot.iris.Iris;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class BlockEntry {
    private final NamespacedId id;
    private final Map<String, String> propertyPredicates;
    private final Set<Integer> metas;
    private final boolean hasNbtFilter;

    public BlockEntry(NamespacedId id, Map<String, String> propertyPredicates) {
        this(id, propertyPredicates, Collections.emptySet(), false);
    }

    public BlockEntry(NamespacedId id, Map<String, String> propertyPredicates, Set<Integer> metas, boolean hasNbtFilter) {
        this.id = id;
        this.propertyPredicates = propertyPredicates;
        this.metas = metas;
        this.hasNbtFilter = hasNbtFilter;
    }

    /**
     * Parses a block ID entry, supporting both modern state predicates ("tall_grass:half=upper"),
     * 1.12.2 / 1.7.10 numeric metadata lists ("minecraft:stained_glass:14", "mod:block:1,2,3"),
     * and optional EuphoriaPatches/Angelica "[nbt...]" suffixes.
     */
    @NotNull
    public static BlockEntry parse(@NotNull String entry) {
        if (entry.isEmpty()) {
            throw new IllegalArgumentException("Called BlockEntry::parse with an empty string");
        }

        boolean hasNbt = false;
        int bracketStart = entry.indexOf('[');
        if (bracketStart >= 0) {
            hasNbt = true;
            int bracketEnd = entry.lastIndexOf(']');
            if (bracketEnd > bracketStart) {
                entry = entry.substring(0, bracketStart) + entry.substring(bracketEnd + 1);
            } else {
                entry = entry.substring(0, bracketStart);
            }
            if (entry.isEmpty()) {
                return new BlockEntry(new NamespacedId("minecraft", "air"), Collections.emptyMap(), Collections.emptySet(), true);
            }
        }

        // Skip unresolved tag placeholders like "%leaves"
        if (entry.startsWith("%")) {
            return new BlockEntry(new NamespacedId("minecraft", "air"), Collections.emptyMap(), Collections.emptySet(), hasNbt);
        }

        String[] splitStates = entry.split(":");

        if (splitStates.length == 1) {
            return new BlockEntry(new NamespacedId("minecraft", entry), Collections.emptyMap(), Collections.emptySet(), hasNbt);
        }

        if (splitStates.length == 2 && !splitStates[1].contains("=")) {
            // Could be "namespace:name" OR "vanilla_name:0,1" (numeric metadata without namespace)
            Set<Integer> parsedMetas = tryParseMetaList(splitStates[1]);
            if (parsedMetas != null) {
                return new BlockEntry(new NamespacedId("minecraft", splitStates[0]), Collections.emptyMap(), parsedMetas, hasNbt);
            }
            return new BlockEntry(new NamespacedId(splitStates[0], splitStates[1]), Collections.emptyMap(), Collections.emptySet(), hasNbt);
        }

        int statesStart;
        NamespacedId id;
        if (splitStates[1].contains("=") || tryParseMetaList(splitStates[1]) != null) {
            statesStart = 1;
            id = new NamespacedId("minecraft", splitStates[0]);
        } else {
            statesStart = 2;
            id = new NamespacedId(splitStates[0], splitStates[1]);
        }

        Map<String, String> map = new HashMap<>();
        Set<Integer> metas = new LinkedHashSet<>();

        for (int index = statesStart; index < splitStates.length; index++) {
            String token = splitStates[index];
            if (token.isEmpty()) {
                continue;
            }
            Set<Integer> parsedMetas = tryParseMetaList(token);
            if (parsedMetas != null) {
                metas.addAll(parsedMetas);
                continue;
            }

            String[] propertyParts = token.split("=");
            if (propertyParts.length != 2) {
                Iris.logger.debug("Ignoring unrecognized block ID predicate token '" + token + "' in '" + entry + "'");
                continue;
            }
            map.put(propertyParts[0], propertyParts[1]);
        }

        return new BlockEntry(id, map, metas.isEmpty() ? Collections.emptySet() : metas, hasNbt);
    }

    private static Set<Integer> tryParseMetaList(String token) {
        if (token.isEmpty()) {
            return null;
        }
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if ((c < '0' || c > '9') && c != ',') {
                return null;
            }
        }
        Set<Integer> result = new LinkedHashSet<>();
        String[] parts = token.split(",");
        for (String p : parts) {
            if (p.isEmpty()) {
                continue;
            }
            try {
                result.add(Integer.parseInt(p));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return result.isEmpty() ? null : result;
    }

    public NamespacedId getId() {
        return id;
    }

    public Map<String, String> getPropertyPredicates() {
        return propertyPredicates;
    }

    public Set<Integer> getMetas() {
        return metas;
    }

    public boolean hasNbtFilter() {
        return hasNbtFilter;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BlockEntry that = (BlockEntry) o;
        return hasNbtFilter == that.hasNbtFilter
                && Objects.equals(id, that.id)
                && Objects.equals(propertyPredicates, that.propertyPredicates)
                && Objects.equals(metas, that.metas);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, propertyPredicates, metas, hasNbtFilter);
    }
}
