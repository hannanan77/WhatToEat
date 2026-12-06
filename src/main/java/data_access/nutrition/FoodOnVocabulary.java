package data_access.nutrition;

import static data_access.nutrition.FoodTextNormalizer.identityKey;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline index of FoodOn food products and the project's verified USDA labels. */
final class FoodOnVocabulary {

    private static final String HEADER = "?class\t?parent\t?type\t?label";
    private static final String FOOD_PRODUCT = "<http://purl.obolibrary.org/obo/FOODON_00001002>";
    private static final String HERB_PRODUCT = "<http://purl.obolibrary.org/obo/FOODON_00003042>";
    private static final String LOCAL_PREFIX = "<urn:whattoeat:food:";
    private static final Pattern ENGLISH_LITERAL = Pattern.compile(
            "\"([^\"]+)\"(?:@en(?:-[a-z]+)*|\\^\\^<http://www.w3.org/2001/XMLSchema#string>)?",
            Pattern.CASE_INSENSITIVE);
    private static final Comparator<String> SHORTEST_NAME =
            Comparator.comparingInt(String::length).thenComparing(Comparator.naturalOrder());

    static final FoodOnVocabulary INSTANCE = new FoodOnVocabulary();

    private final Map<String, Set<String>> namesById = new HashMap<>();
    private final Map<String, Set<String>> idsByName = new HashMap<>();
    private final Map<String, Set<String>> parents = new HashMap<>();
    private final Map<String, String> labels = new HashMap<>();
    private final Map<String, String> localNames = new HashMap<>();

    private FoodOnVocabulary() {
        read("/foodon-synonyms.tsv");
        read("/usda-food-names.tsv");
        final Set<String> foods = descendantsOf(FOOD_PRODUCT);
        namesById.keySet().retainAll(foods);
        labels.keySet().retainAll(foods);
        namesById.forEach((id, names) -> {
            for (String name : names) {
                idsByName.computeIfAbsent(name, key -> new LinkedHashSet<>()).add(id);
                if (id.startsWith(LOCAL_PREFIX)) {
                    localNames.put(name, labels.get(id));
                }
            }
        });
    }

    String localName(String name) {
        return localNames.get(name);
    }

    boolean contains(String name) {
        return idsByName.containsKey(name);
    }

    Map<String, Boolean> alternatives(String name) {
        final Map<String, Boolean> result = new LinkedHashMap<>();
        final String local = localName(name);
        if (local != null && !local.equals(name)) {
            result.put(local, false);
        }
        final Set<String> matchingIds = new LinkedHashSet<>(idsByName.getOrDefault(name, Set.of()));
        if (local != null) {
            matchingIds.removeIf(id -> !id.startsWith(LOCAL_PREFIX)
                    || !local.equals(labels.get(id)));
        }
        if (matchingIds.isEmpty()) {
            return result;
        }

        final Set<String> preferredIds = new LinkedHashSet<>();
        matchingIds.stream().filter(id -> name.equals(labels.get(id)))
                .forEach(preferredIds::add);
        final Set<String> directIds = preferredIds.isEmpty()
                ? matchingIds : preferredIds;

        // A class label is the safest fallback when the input matched an exact synonym.
        directIds.stream().map(labels::get)
                .filter(label -> usefulAlternative(name, label))
                .findFirst().ifPresent(label -> result.putIfAbsent(label, false));
        // Exact synonyms must remain reachable even when the input is the preferred label.
        directIds.stream().flatMap(id -> namesById.getOrDefault(id, Set.of()).stream())
                .filter(alias -> usefulAlternative(name, alias))
                .sorted(Comparator.comparingInt(
                        (String alias) -> -aliasSupport(alias, matchingIds))
                        .thenComparing(SHORTEST_NAME))
                .limit(2L - result.size())
                .forEach(alias -> result.putIfAbsent(alias, false));
        if (result.isEmpty() && !preferredIds.isEmpty()) {
            matchingIds.stream().filter(id -> !preferredIds.contains(id)).map(labels::get)
                    .filter(label -> usefulAlternative(name, label))
                    .findFirst().ifPresent(label -> result.put(label, false));
        }
        // Consider the nearest compatible parent before a broader one.
        final Set<String> ids = new LinkedHashSet<>(matchingIds);
        for (int depth = 0; depth < 2 && !ids.isEmpty(); depth++) {
            final Set<String> next = new LinkedHashSet<>();
            for (String id : ids) {
                final Set<String> labelWords = Set.copyOf(List.of(
                        labels.getOrDefault(id, name).split(" ")));
                for (String parent : parents.getOrDefault(id, Set.of())) {
                    final String label = labels.getOrDefault(parent, "");
                    if (id.startsWith(LOCAL_PREFIX) || parent.startsWith(LOCAL_PREFIX)) {
                        if (!label.isEmpty() && !FOOD_PRODUCT.equals(parent)) {
                            result.putIfAbsent(label, true);
                            next.add(parent);
                        }
                        continue;
                    }
                    final boolean herb = parents.getOrDefault(parent, Set.of())
                            .contains(HERB_PRODUCT);
                    namesById.getOrDefault(parent, Set.of()).stream()
                            .filter(alias -> !alias.equals(name) && !FOOD_PRODUCT.equals(parent))
                            .filter(alias -> (!label.endsWith(" food product")
                                    && labelWords.containsAll(List.of(alias.split(" ")))
                                    && namesById.getOrDefault(id, Set.of()).stream()
                                            .anyMatch(childName -> childName.endsWith(" " + alias)))
                                    || (herb && name.equals(alias + " leaf")))
                            .max(SHORTEST_NAME).ifPresent(alias -> {
                                result.putIfAbsent(alias, !(herb && name.equals(alias + " leaf")));
                                next.add(parent);
                            });
                }
            }
            ids.clear();
            ids.addAll(next);
        }
        return result;
    }

    boolean hasParentWithWords(String name, Collection<String> words) {
        return idsByName.getOrDefault(name, Set.of()).stream()
                .flatMap(id -> parents.getOrDefault(id, Set.of()).stream())
                .map(parent -> labels.getOrDefault(parent, ""))
                .anyMatch(label -> List.of(label.split(" ")).containsAll(words));
    }

    private boolean usefulAlternative(String original, String alternative) {
        return alternative != null && !alternative.equals(original)
                && !alternative.endsWith(" food product") && !alternative.contains(" or ");
    }

    private int aliasSupport(String alias, Set<String> ids) {
        return (int) ids.stream()
                .filter(id -> namesById.getOrDefault(id, Set.of()).contains(alias))
                .count();
    }

    private Set<String> descendantsOf(String root) {
        final Map<String, Set<String>> children = new HashMap<>();
        parents.forEach((child, foodParents) -> foodParents.forEach(parent ->
                children.computeIfAbsent(parent, key -> new HashSet<>()).add(child)));
        final Set<String> seen = new HashSet<>();
        final ArrayDeque<String> pending = new ArrayDeque<>();
        seen.add(root);
        pending.add(root);
        while (!pending.isEmpty()) {
            for (String child : children.getOrDefault(pending.remove(), Set.of())) {
                if (seen.add(child)) {
                    pending.add(child);
                }
            }
        }
        return seen;
    }

    private void read(String resource) {
        final InputStream input = FoodOnVocabulary.class.getResourceAsStream(resource);
        if (input == null) {
            throw new IllegalStateException("Food vocabulary resource is missing: " + resource);
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            if (!HEADER.equals(reader.readLine())) {
                throw new IOException("Invalid FoodOn TSV header: " + resource);
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                final String[] fields = line.split("\t", -1);
                if (fields.length != 4) {
                    throw new IOException("Invalid FoodOn TSV row: " + resource);
                }
                if (!fields[1].isEmpty()) {
                    parents.computeIfAbsent(fields[0], key -> new LinkedHashSet<>()).add(fields[1]);
                }
                if ("\"label\"".equals(fields[2]) || "\"synonym (exact)\"".equals(fields[2])
                        || "\"label (alternative)\"".equals(fields[2])) {
                    final Matcher literal = ENGLISH_LITERAL.matcher(fields[3]);
                    if (literal.matches()) {
                        final String name = identityKey(literal.group(1));
                        if (!name.isEmpty()) {
                            namesById.computeIfAbsent(fields[0], key -> new LinkedHashSet<>())
                                    .add(name);
                            if ("\"label\"".equals(fields[2])) {
                                labels.putIfAbsent(fields[0], name);
                            }
                        }
                    }
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Could not load FoodOn vocabulary.", exception);
        }
    }
}
