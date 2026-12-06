package use_case.view_nutrition;

import entity.Recipe;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import use_case.view_nutrition.ViewNutritionOutputData.ServingProvenance;

/** Resolves a recipe's serving count and records how it was obtained. */
public final class ServingResolver {

    /** Largest count accepted from instruction text. */
    private static final int MAX_INFERRED_SERVINGS = 50;
    /** Serving count assumed for imports without a reliable count. */
    private static final int DEFAULT_IMPORTED_SERVINGS = 4;
    /** Matches an explicit serves phrase. */
    private static final Pattern SERVES_PATTERN = Pattern.compile(
            "(?i)\\bserves\\s*:?\\s*(\\d{1,2})\\b");
    /** Matches a count of servings or portions the recipe makes. */
    private static final Pattern MAKES_PATTERN = Pattern.compile(
            "(?i)\\bmakes\\s+(\\d{1,2})\\s+(?:servings?|portions?)\\b");
    /** Matches a recipe yield stated in servings or portions. */
    private static final Pattern YIELD_PATTERN = Pattern.compile(
            "(?i)\\byield\\s*:?\\s*(\\d{1,2})"
                    + "\\s+(?:servings?|portions?)\\b");
    /** Matches instructions to divide the food among individual dishes. */
    private static final Pattern DIVIDE_PATTERN = Pattern.compile(
            "(?i)\\bdivide\\s+(?:between|among)\\s+(\\d{1,2})\\s+"
                    + "(?:bowls|plates)\\b");
    /** Supported instruction formats for an inferred serving count. */
    private static final List<Pattern> SERVING_PATTERNS = List.of(
            SERVES_PATTERN, MAKES_PATTERN, YIELD_PATTERN, DIVIDE_PATTERN);

    /** Determines whether a recipe qualifies for the import default. */
    private final Predicate<String> importedRecipe;

    /**
     * Creates a resolver with a source check supplied by the caller.
     *
     * @param importedRecipeId identifies imported recipe IDs
     */
    public ServingResolver(final Predicate<String> importedRecipeId) {
        this.importedRecipe = importedRecipeId;
    }

    Resolution resolve(final Recipe recipe) {
        final Integer explicit = recipe.getServings();
        if (explicit != null) {
            return new Resolution(explicit, ServingProvenance.GIVEN);
        }

        final Set<Integer> instructionCounts = new HashSet<>();
        for (String instruction : recipe.getInstructions()) {
            for (Pattern pattern : SERVING_PATTERNS) {
                final Matcher matcher = pattern.matcher(instruction);
                while (matcher.find()) {
                    final int count = Integer.parseInt(matcher.group(1));
                    if (count >= 1 && count <= MAX_INFERRED_SERVINGS
                            && !startsServingRange(
                                    instruction, matcher.end(1))) {
                        instructionCounts.add(count);
                    }
                }
            }
        }

        if (instructionCounts.size() == 1) {
            return new Resolution(instructionCounts.iterator().next(),
                    ServingProvenance.ESTIMATED);
        }
        if (importedRecipe.test(recipe.getId())) {
            return new Resolution(DEFAULT_IMPORTED_SERVINGS,
                    ServingProvenance.DEFAULTED);
        }
        return new Resolution(null, ServingProvenance.UNKNOWN);
    }

    private boolean startsServingRange(
            final String instruction, final int countEndIndex) {
        final String remainder =
                instruction.substring(countEndIndex).trim();
        return remainder.matches("^(?:-|–|—|to)\\s*\\d+.*");
    }

    /** Serving count and its provenance for a single recipe. */
    static final class Resolution {

        /** Count for the nutrition summary, or null when unknown. */
        private final Integer servings;
        /** Whether the count came from the recipe, text, or a default. */
        private final ServingProvenance provenance;

        private Resolution(
                final Integer count, final ServingProvenance source) {
            this.servings = count;
            this.provenance = source;
        }

        Integer getServings() {
            return servings;
        }

        ServingProvenance getProvenance() {
            return provenance;
        }

        /**
         * Exposes the count for portion references.
         *
         * @return an explicit or inferred count, or null if unavailable
         */
        Integer getKnownServings() {
            return provenance == ServingProvenance.DEFAULTED ? null : servings;
        }

        boolean hasValidServings() {
            return servings != null && servings > 0;
        }
    }
}
