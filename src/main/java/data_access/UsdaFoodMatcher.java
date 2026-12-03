package data_access;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import entity.Ingredient;

/**
 * Ranks USDA descriptions with BM25 while preserving food identity and preparation.
 */
final class UsdaFoodMatcher {

    static final double K1 = 1.5;
    static final double B = 0.75;

    private static final double RAW_QUERY_WEIGHT = 0.35;
    private static final Pattern EXTRA_INGREDIENT = Pattern.compile(
            "\\b(?:with|contains?)\\b|\\badded\\s+(?!salt\\b)",
            Pattern.CASE_INSENSITIVE);
    private static final Set<String> USDA_CLASSIFICATIONS = Set.of(
            "cheese", "spice", "fish", "mollusk", "crustacean", "nut", "soup",
            "alcoholic beverage");
    private static final Set<String> SHAPE_DESCRIPTORS = Set.of(
            "beaten", "chopped", "crushed", "diced", "grated", "peeled", "shredded",
            "skinned", "sliced");
    private static final Set<String> IGNORED_WORDS = Set.of(
            "and", "or", "with", "without", "style");
    private static final Set<String> PREPARATION_WORDS = Set.of(
            "raw", "cooked", "boiled", "roasted", "grilled", "baked",
            "dry", "dried", "powder", "fried", "breaded", "battered", "canned", "cured",
            "frozen", "pickled", "smoked", "steamed", "sauteed", "ground");
    private static final Set<String> STRONG_TRANSFORMATIONS = Set.of(
            "dried", "powder", "fried", "breaded", "battered", "canned", "pickled",
            "smoked", "ground", "cured");
    private static final Set<String> COMPOUND_FOOD_WORDS = Set.of(
            "bagel", "bread", "chip", "cornbread", "cracker", "dip", "dressing",
            "empanada", "juice", "lunchmeat", "luncheon", "nugget",
            "patty", "quesadilla", "relish", "roll", "sauce", "sausage",
            "seasoning", "snack", "soup", "spread", "taquito");
    private static final Set<String> SUBSTITUTE_WORDS = Set.of(
            "imitation", "meatless", "substitute", "vegan");
    private static final Set<String> PORTION_FORMS = Set.of("ball", "chunk", "cube", "piece");
    private static final Set<String> PHYSICAL_PREPARATION = Set.of(
            "boneless", "skinless", "fresh");
    private static final Set<String> RAW_QUALIFIERS = Set.of(
            "atlantic", "black", "caught", "finfish", "green", "mature", "mixed",
            "orange", "pacific", "red", "ripe", "species", "white", "wild", "yellow");

    Optional<Match> findBestMatch(String ingredientName,
                                  List<String> descriptions) {
        final List<Candidate> candidates = new ArrayList<>();
        if (descriptions != null) {
            for (String description : descriptions) {
                candidates.add(new Candidate(description, ""));
            }
        }
        return findBestMatchWithMetadata(ingredientName, candidates);
    }

    Optional<Match> findBestMatchWithMetadata(String ingredientName,
                                              List<Candidate> candidates) {
        final List<String> queryTokens = foodWords(ingredientName);
        queryTokens.removeAll(IGNORED_WORDS);
        final String knownFood = verifiedFoodName(ingredientName);
        final List<String> preferredTokens = normalize(knownFood);
        if (preferredTokens.contains("plain") && !queryTokens.contains("plain")) {
            queryTokens.add("plain");
        }
        final Set<String> requestedPreparation = intersection(
                queryTokens, PREPARATION_WORDS);
        final Set<String> identityTokens = new HashSet<>(queryTokens);
        identityTokens.removeAll(PREPARATION_WORDS);
        if (identityTokens.isEmpty() || candidates == null || candidates.isEmpty()) {
            return Optional.empty();
        }

        final List<List<String>> documents = new ArrayList<>();
        for (Candidate candidate : candidates) {
            documents.add(normalize(candidate.description));
        }
        final Set<String> corroboratedClassifications =
                corroboratedClassifications(candidates, documents);

        final Map<String, Double> queryWeights = new LinkedHashMap<>();
        for (String queryToken : queryTokens) {
            queryWeights.put(queryToken, 1.0);
        }
        for (String word : preferredTokens) {
            queryWeights.putIfAbsent(word, 1.0);
        }
        if (requestedPreparation.isEmpty()) {
            queryWeights.put("raw", RAW_QUERY_WEIGHT);
        }

        final Map<String, Integer> documentFrequency = documentFrequency(documents);
        final double averageDocumentLength = averageDocumentLength(documents);
        Match bestMatch = null;
        IdentityTier bestTier = IdentityTier.REJECTED;
        for (int index = 0; index < documents.size(); index++) {
            final List<String> document = documents.get(index);
            final IdentityTier identityTier = identityTier(
                    queryTokens, identityTokens, knownFood,
                    requestedPreparation, document,
                    candidates.get(index),
                    corroboratedClassifications.contains(documentKey(document)));
            if (identityTier == IdentityTier.REJECTED) {
                continue;
            }

            final double score = bm25Score(queryWeights, document,
                    documentFrequency, documents.size(), averageDocumentLength);
            if (score <= 0.0) {
                continue;
            }
            if (bestMatch == null || identityTier.compareTo(bestTier) > 0
                    || (identityTier == bestTier && score > bestMatch.score)) {
                bestMatch = new Match(index, score);
                bestTier = identityTier;
            }
        }
        return Optional.ofNullable(bestMatch);
    }

    boolean hasExplicitPreparation(String ingredientName) {
        final List<String> words = normalize(ingredientName);
        return words.contains("fresh") || !Collections.disjoint(words, PREPARATION_WORDS);
    }

    Map<String, Boolean> fallbackNames(String ingredientName) {
        final FoodOnVocabulary vocabulary = FoodOnVocabulary.INSTANCE;
        final String original = identityKey(ingredientName);
        final List<String> words = foodWords(ingredientName);
        final String shapedName = String.join(" ", words);
        final Set<String> preparation = new LinkedHashSet<>(words);
        preparation.removeIf(word -> !PREPARATION_WORDS.contains(word)
                && !PHYSICAL_PREPARATION.contains(word));
        words.removeAll(preparation);
        final boolean removedPortion = words.removeAll(PORTION_FORMS);
        final String base = String.join(" ", words);

        final Map<String, Boolean> alternatives = new LinkedHashMap<>();
        if (!shapedName.equals(original) && !shapedName.isEmpty()) {
            alternatives.put(shapedName, false);
            vocabulary.alternatives(shapedName).forEach(alternatives::putIfAbsent);
        }
        vocabulary.alternatives(original).forEach(alternatives::putIfAbsent);
        if (!original.equals(base) && vocabulary.contains(base)
                && (alternatives.isEmpty() || !vocabulary.contains(original))) {
            vocabulary.alternatives(base).forEach(alternatives::putIfAbsent);
            if (removedPortion) {
                alternatives.putIfAbsent(base, false);
            }
        }

        final Map<String, Boolean> fallbacks = new LinkedHashMap<>();
        for (Map.Entry<String, Boolean> entry : alternatives.entrySet()) {
            if (entry.getValue() && COMPOUND_FOOD_WORDS.contains(entry.getKey())) {
                continue;
            }
            final List<String> searchWords = normalize(entry.getKey(), Set.of());
            if (!preparation.isEmpty()) {
                // An uncooked equivalent may use USDA's "raw" wording for a dry ingredient.
                final boolean dryEquivalent = entry.getValue() && preparation.equals(Set.of("dry"))
                        && searchWords.contains("raw");
                searchWords.removeAll(PREPARATION_WORDS);
                searchWords.removeAll(preparation);
                searchWords.addAll(dryEquivalent ? Set.of("raw") : preparation);
            }
            final String searchName = String.join(" ", searchWords);
            if (!searchName.equals(original)) {
                fallbacks.putIfAbsent(searchName, entry.getValue());
            }
        }
        if (fallbacks.size() <= 2) {
            return fallbacks;
        }
        final List<String> names = new ArrayList<>(fallbacks.keySet());
        final String first = names.get(0);
        // Prefer an ancestor with a verified USDA name within the existing search budget.
        final List<String> remaining = names.subList(1, names.size());
        final String second = remaining.stream()
                .filter(name -> fallbacks.get(name) && verifiedFoodName(name) != null)
                .findFirst()
                .orElseGet(() -> remaining.stream().filter(fallbacks::get)
                        .findFirst().orElse(names.get(1)));
        final Map<String, Boolean> bounded = new LinkedHashMap<>();
        bounded.put(first, fallbacks.get(first));
        bounded.put(second, fallbacks.get(second));
        return bounded;
    }

    static String identityKey(String value) {
        return String.join(" ", normalize(value, Set.of()));
    }

    /**
     * Normalizes measurement labels shared by USDA and local references.
     * @param value source label
     * @return lowercase words separated by spaces
     */
    static String normalizeMeasure(final String value) {
        return value.toLowerCase(Locale.ROOT).trim()
                .replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static List<String> foodWords(String value) {
        final List<String> words = normalize(value, Set.of());
        words.removeAll(SHAPE_DESCRIPTORS);
        return words;
    }

    private static String verifiedFoodName(String value) {
        final FoodOnVocabulary vocabulary = FoodOnVocabulary.INSTANCE;
        final String name = vocabulary.localName(identityKey(value));
        return name == null ? vocabulary.localName(String.join(" ", foodWords(value))) : name;
    }

    private IdentityTier identityTier(List<String> queryTokens,
                                      Set<String> identityTokens,
                                      String knownFood,
                                      Set<String> requestedPreparation,
                                      List<String> document,
                                      Candidate candidate,
                                      boolean corroboratedClassification) {
        final Set<String> documentWords = new HashSet<>(document);
        final boolean verifiedIdentity = knownFood != null
                && knownFood.equals(verifiedFoodName(candidate.description));
        if (!preparationIsConsistent(queryTokens, requestedPreparation, documentWords,
                verifiedIdentity ? normalize(knownFood) : Collections.emptyList())) {
            return IdentityTier.REJECTED;
        }
        final String[] segments = candidate.description.split(",", -1);
        final List<String> headWords = normalize(segments[0]);
        final boolean stockClassification = headWords.equals(List.of("soup"))
                && (identityTokens.contains("stock") || identityTokens.contains("broth"))
                && normalize(candidate.foodCategory).contains("soup");
        if (stockClassification) {
            documentWords.remove("soup");
        }
        if (containsUnrequested(documentWords, COMPOUND_FOOD_WORDS, queryTokens)
                || containsUnrequested(documentWords, SUBSTITUTE_WORDS, queryTokens)) {
            return IdentityTier.REJECTED;
        }
        if (verifiedIdentity) {
            return IdentityTier.VERIFIED;
        }
        final Matcher addedIngredient = EXTRA_INGREDIENT.matcher(candidate.description);
        if (addedIngredient.find() && !queryTokens.containsAll(
                normalize(candidate.description.substring(addedIngredient.end())))) {
            return IdentityTier.REJECTED;
        }
        if (!documentWords.containsAll(identityTokens)) {
            return IdentityTier.REJECTED;
        }
        final boolean classificationPrefix = hasClassificationPrefix(
                queryTokens, identityTokens, document, headWords);
        final Set<String> headIdentity = new HashSet<>(headWords);
        headIdentity.removeAll(PREPARATION_WORDS);
        if (matchesUsdaClassification(candidate, headWords, identityTokens, document,
                stockClassification)
                || isQualifiedCategoryAlias(candidate, segments, headWords, queryTokens)
                || (classificationPrefix && USDA_CLASSIFICATIONS.contains(String.join(" ", headWords))
                && (corroboratedClassification
                || !Collections.disjoint(requestedPreparation, STRONG_TRANSFORMATIONS)))) {
            return IdentityTier.CLASSIFICATION;
        }
        if (identityTokens.size() == 1) {
            final Set<String> unqualifiedIdentity = new HashSet<>(documentWords);
            unqualifiedIdentity.removeAll(PREPARATION_WORDS);
            unqualifiedIdentity.removeAll(identityTokens);
            // These descriptors qualify the primary food without naming another food.
            unqualifiedIdentity.removeAll(Set.of("nfs", "fresh", "plain", "table", "whole"));
            // USDA describes generic edible meat separately from named parts and organs.
            final int lastQualifier = segments.length - 1;
            final int meatQualifier = PREPARATION_WORDS.contains(
                    segments[lastQualifier].trim().toLowerCase(Locale.ROOT))
                    ? lastQualifier - 1 : lastQualifier;
            final boolean genericMeat = segments.length >= 2 && segments.length <= 4
                    && "meat only".equalsIgnoreCase(segments[meatQualifier].trim());
            final boolean rawQualifiers = documentWords.contains("raw")
                    && RAW_QUALIFIERS.containsAll(unqualifiedIdentity);
            if (!unqualifiedIdentity.isEmpty() && !genericMeat && !rawQualifiers) {
                return IdentityTier.REJECTED;
            }
        }

        if (!headIdentity.isEmpty() && identityTokens.containsAll(headIdentity)) {
            return IdentityTier.PRIMARY;
        }

        return IdentityTier.REJECTED;
    }

    private boolean matchesUsdaClassification(Candidate candidate, List<String> head,
                                              Set<String> identity, List<String> document,
                                              boolean stockClassification) {
        if (!candidate.description.contains(",")
                || !USDA_CLASSIFICATIONS.contains(String.join(" ", head))
                || !Collections.disjoint(head, identity)) {
            return false;
        }
        final List<String> suffix = document.subList(head.size(), document.size());
        final Set<String> qualifiers = new HashSet<>(suffix);
        qualifiers.removeAll(identity);
        qualifiers.removeAll(PREPARATION_WORDS);
        if (stockClassification) {
            return qualifiers.equals(Set.of("home", "prepared"))
                    || qualifiers.equals(Set.of("ready", "to", "serve"))
                    || qualifiers.isEmpty();
        }
        final List<String> category = normalize(candidate.foodCategory);
        final boolean reference = isReferenceDataType(normalizeDataType(candidate.dataType));
        final boolean verifiedCategory = sequenceStart(category, head) == 0
                || (category.contains("shellfish") && (head.equals(List.of("fish"))
                || head.equals(List.of("mollusk")) || head.equals(List.of("crustacean"))));
        return verifiedCategory && (qualifiers.isEmpty()
                || (reference && document.contains("raw") && RAW_QUALIFIERS.containsAll(qualifiers)));
    }

    private boolean isQualifiedCategoryAlias(Candidate candidate, String[] segments,
                                             List<String> headWords, List<String> queryTokens) {
        if (segments.length != 2 || headWords.isEmpty()
                || !isReferenceDataType(normalizeDataType(candidate.dataType))
                || !normalize(candidate.foodCategory).contains(headWords.get(headWords.size() - 1))) {
            return false;
        }
        final int aliasStart = segments[1].indexOf('(');
        if (aliasStart <= 0 || !segments[1].endsWith(")")
                || !queryTokens.equals(normalize(segments[1].substring(aliasStart + 1,
                        segments[1].length() - 1)))) {
            return false;
        }
        final List<String> categoryWords = new ArrayList<>(headWords);
        categoryWords.addAll(normalize(segments[1].substring(0, aliasStart)));
        return FoodOnVocabulary.INSTANCE.hasParentWithWords(String.join(" ", queryTokens),
                categoryWords);
    }

    private Set<String> corroboratedClassifications(
            List<Candidate> candidates, List<List<String>> documents) {
        final Map<String, Set<String>> dataTypesByDescription = new HashMap<>();
        final Set<String> referenceDescriptions = new HashSet<>();
        for (int index = 0; index < candidates.size(); index++) {
            final String key = documentKey(documents.get(index));
            final String dataType = normalizeDataType(candidates.get(index).dataType);
            if (!dataType.isEmpty()) {
                dataTypesByDescription.computeIfAbsent(key,
                        ignored -> new HashSet<>()).add(dataType);
            }
            if (isReferenceDataType(dataType)) {
                referenceDescriptions.add(key);
            }
        }

        final Set<String> corroborated = new HashSet<>();
        for (Map.Entry<String, Set<String>> entry : dataTypesByDescription.entrySet()) {
            if (entry.getValue().size() > 1
                    && referenceDescriptions.contains(entry.getKey())) {
                corroborated.add(entry.getKey());
            }
        }
        return corroborated;
    }

    private String normalizeDataType(String dataType) {
        return dataType == null ? "" : dataType.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isReferenceDataType(String dataType) {
        return "foundation".equals(dataType) || "sr legacy".equals(dataType);
    }

    private String documentKey(List<String> document) {
        return String.join(" ", document);
    }

    private boolean hasClassificationPrefix(List<String> queryTokens,
                                            Set<String> identityTokens,
                                            List<String> document,
                                            List<String> headWords) {
        if (headWords.size() != 1 || identityTokens.contains(headWords.get(0))
                || COMPOUND_FOOD_WORDS.contains(headWords.get(0))
                || SUBSTITUTE_WORDS.contains(headWords.get(0))) {
            return false;
        }
        return sequenceStart(document, queryTokens) == headWords.size();
    }

    private boolean preparationIsConsistent(List<String> queryTokens,
                                            Set<String> requestedPreparation,
                                            Set<String> documentWords,
                                            List<String> verifiedPreparation) {
        if (!documentWords.containsAll(requestedPreparation)) {
            return false;
        }
        for (String transformation : STRONG_TRANSFORMATIONS) {
            if (documentWords.contains(transformation)
                    && !queryTokens.contains(transformation)
                    && !verifiedPreparation.contains(transformation)) {
                return false;
            }
        }
        if (requestedPreparation.contains("dry") && !requestedPreparation.contains("cooked")
                && documentWords.contains("cooked")) {
            return false;
        }
        if (requestedPreparation.contains("raw")) {
            final Set<String> cookedStates = new HashSet<>(PREPARATION_WORDS);
            cookedStates.remove("raw");
            cookedStates.retainAll(documentWords);
            return cookedStates.isEmpty();
        }
        return true;
    }

    private boolean containsUnrequested(Set<String> documentWords,
                                        Set<String> guardedWords,
                                        List<String> queryTokens) {
        for (String guardedWord : guardedWords) {
            if (documentWords.contains(guardedWord)
                    && !queryTokens.contains(guardedWord)) {
                return true;
            }
        }
        return false;
    }

    private int sequenceStart(List<String> document, List<String> query) {
        if (query.size() > document.size()) {
            return Integer.MAX_VALUE;
        }
        for (int start = 0; start <= document.size() - query.size(); start++) {
            boolean matches = true;
            for (int offset = 0; offset < query.size(); offset++) {
                if (!document.get(start + offset).equals(query.get(offset))) {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return start;
            }
        }
        return Integer.MAX_VALUE;
    }

    private double bm25Score(Map<String, Double> queryWeights,
                             List<String> document,
                             Map<String, Integer> documentFrequency,
                             int documentCount,
                             double averageDocumentLength) {
        final Map<String, Integer> termFrequency = new HashMap<>();
        for (String word : document) {
            termFrequency.merge(word, 1, Integer::sum);
        }

        double score = 0.0;
        for (Map.Entry<String, Double> queryTerm : queryWeights.entrySet()) {
            final int frequency = termFrequency.getOrDefault(queryTerm.getKey(), 0);
            if (frequency == 0) {
                continue;
            }
            final int matchingDocuments = documentFrequency.getOrDefault(
                    queryTerm.getKey(), 0);
            final double inverseDocumentFrequency = Math.log(1.0
                    + (documentCount - matchingDocuments + 0.5)
                    / (matchingDocuments + 0.5));
            final double lengthNormalization = 1.0 - B
                    + B * document.size() / averageDocumentLength;
            score += queryTerm.getValue() * inverseDocumentFrequency
                    * frequency * (K1 + 1.0)
                    / (frequency + K1 * lengthNormalization);
        }
        return score;
    }

    private Map<String, Integer> documentFrequency(List<List<String>> documents) {
        final Map<String, Integer> frequencies = new HashMap<>();
        for (List<String> document : documents) {
            for (String word : new HashSet<>(document)) {
                frequencies.merge(word, 1, Integer::sum);
            }
        }
        return frequencies;
    }

    private double averageDocumentLength(List<List<String>> documents) {
        int totalWords = 0;
        int nonEmptyDocuments = 0;
        for (List<String> document : documents) {
            if (!document.isEmpty()) {
                totalWords += document.size();
                nonEmptyDocuments++;
            }
        }
        return nonEmptyDocuments == 0
                ? 1.0 : (double) totalWords / nonEmptyDocuments;
    }

    private Set<String> intersection(List<String> words, Set<String> choices) {
        final Set<String> result = new HashSet<>(words);
        result.retainAll(choices);
        return result;
    }

    private static List<String> normalize(String value) {
        return normalize(value, IGNORED_WORDS);
    }

    private static List<String> normalize(String value, Set<String> ignoredWords) {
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

    private static String canonicalWord(String word) {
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
        if (word.length() > 4 && word.endsWith("ies")) {
            return word.substring(0, word.length() - 3) + "y";
        }
        if (word.length() > 4 && word.endsWith("oes")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    /** One selected candidate and its BM25 score. */
    static final class Match {
        private final int candidateIndex;
        private final double score;

        Match(int candidateIndex, double score) {
            this.candidateIndex = candidateIndex;
            this.score = score;
        }

        int getCandidateIndex() {
            return candidateIndex;
        }

        double getScore() {
            return score;
        }
    }

    /** USDA candidate metadata needed for structural identity validation. */
    static final class Candidate {
        private final String description;
        private final String dataType;
        private final String foodCategory;

        boolean hasSameDescription(Candidate other) {
            return identityKey(description).equals(identityKey(other.description));
        }

        Candidate(String description, String dataType) {
            this(description, dataType, "");
        }

        Candidate(String description, String dataType, String foodCategory) {
            this.description = description == null ? "" : description;
            this.dataType = dataType == null ? "" : dataType;
            this.foodCategory = foodCategory;
        }
    }

    private enum IdentityTier {
        REJECTED,
        CLASSIFICATION,
        PRIMARY,
        VERIFIED
    }
}
