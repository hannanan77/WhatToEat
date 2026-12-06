package data_access.nutrition;

import entity.Ingredient;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Normalizes food names and measurement labels for local and USDA data. */
final class FoodTextNormalizer {

    /** Minimum word length for changing an irregular plural ending. */
    private static final int MIN_IRREGULAR_PLURAL_LENGTH = 5;
    /** Minimum word length for stripping a simple plural ending. */
    private static final int MIN_SIMPLE_PLURAL_LENGTH = 4;
    /** Plural ending replaced by y. */
    private static final String IES_SUFFIX = "ies";

    private FoodTextNormalizer() {
    }

    /**
     * Produces the same identity key for vocabulary and USDA food names.
     *
     * @param value source food name
     * @return canonical food identity
     */
    static String identityKey(final String value) {
        return String.join(" ", identityWords(value, Set.of()));
    }

    /**
     * Normalizes measurement labels shared by USDA and local references.
     *
     * @param value source label
     * @return lowercase words separated by spaces
     */
    static String normalizeMeasure(final String value) {
        return value.toLowerCase(Locale.ROOT).trim()
                .replaceAll("[^a-z0-9]+", " ").trim();
    }

    /**
     * Tokenizes a food name, with optional words to omit during ranking.
     *
     * @param value source food name
     * @param ignoredWords canonical words to omit
     * @return a mutable list of canonical tokens in source order
     */
    static List<String> identityWords(
            final String value, final Set<String> ignoredWords) {
        final List<String> words = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return words;
        }
        final String normalized = Ingredient.foodNameKey(value)
                .replaceAll("[^a-z0-9]+", " ").trim();
        if (normalized.isEmpty()) {
            return words;
        }
        for (String word : normalized.split("\\s+")) {
            final String canonical = canonicalWord(word);
            if (!canonical.isEmpty() && !ignoredWords.contains(canonical)) {
                words.add(canonical);
            }
        }
        return words;
    }

    private static String canonicalWord(final String word) {
        if ("minced".equals(word)) {
            return "ground";
        }
        if ("species".equals(word)) {
            return word;
        }
        if ("powdered".equals(word)) {
            return "powder";
        }
        if ("dehydrated".equals(word)) {
            return "dried";
        }
        if ("uncooked".equals(word)) {
            return "raw";
        }
        if ("leaves".equals(word)) {
            return "leaf";
        }
        if ("flakes".equals(word) || "flaked".equals(word)) {
            return "flake";
        }
        if (word.length() >= MIN_IRREGULAR_PLURAL_LENGTH
                && word.endsWith(IES_SUFFIX)) {
            return word.substring(0, word.length() - IES_SUFFIX.length()) + "y";
        }
        if (word.length() >= MIN_IRREGULAR_PLURAL_LENGTH
                && word.endsWith("oes")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.length() >= MIN_SIMPLE_PLURAL_LENGTH
                && word.endsWith("s") && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }
}
