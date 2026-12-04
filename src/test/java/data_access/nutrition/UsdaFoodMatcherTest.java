package data_access.nutrition;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UsdaFoodMatcherTest {

    private final UsdaFoodMatcher matcher = new UsdaFoodMatcher();

    @Test
    void usesDocumentedBm25Parameters() {
        assertEquals(1.5, UsdaFoodMatcher.K1);
        assertEquals(0.75, UsdaFoodMatcher.B);
    }

    @Test
    void genericIngredientReceivesAModestRawPreference() {
        Optional<UsdaFoodMatcher.Match> match = matcher.findBestMatch(
                "Onion", List.of("Onions, cooked", "Onions, raw"));

        assertEquals(1, match.orElseThrow().getCandidateIndex());
    }

    @Test
    void unicodeAccentsAreEquivalentDuringMatching() {
        assertEquals(0, matcher.findBestMatch(
                "Gruyère", List.of("Gruyere, raw"))
                .orElseThrow().getCandidateIndex());
        assertEquals(0, matcher.findBestMatch(
                "Gruyere", List.of("Gruyère, raw"))
                .orElseThrow().getCandidateIndex());
    }

    @Test
    void vocabularyAndUsdaRankingShareTheCanonicalFoodIdentity() {
        final FoodOnVocabulary vocabulary = FoodOnVocabulary.INSTANCE;
        final String identity = FoodTextNormalizer.identityKey("Coriander Leaves");
        assertEquals("coriander leaf", identity);
        assertTrue(vocabulary.contains(identity));
        assertTrue(matcher.fallbackNames("Chopped Coriander Leaves").containsKey(identity));
        assertEquals("ground ginger", FoodTextNormalizer.identityKey("Minced Ginger"));
        assertEquals("fluid ounces us", FoodTextNormalizer.normalizeMeasure("Fluid-Ounces (US)"));
    }

    @Test
    void acceptsACorroboratedLeadingFoodClassification() {
        List<UsdaFoodMatcher.Candidate> candidates = List.of(
                new UsdaFoodMatcher.Candidate("Cheese, Gruyere", "SR Legacy"),
                new UsdaFoodMatcher.Candidate(
                        "Cheese, Gruyere", "Survey (FNDDS)"));

        assertEquals(0, matcher.findBestMatchWithMetadata(
                "Gruyère", candidates)
                .orElseThrow().getCandidateIndex());
    }

    @Test
    void primaryIngredientOutranksAReversedCompositeDish() {
        List<UsdaFoodMatcher.Candidate> candidates = List.of(
                new UsdaFoodMatcher.Candidate(
                        "Chimichanga, chicken", "Survey (FNDDS)"),
                new UsdaFoodMatcher.Candidate(
                        "Chicken, broilers or fryers, meat only, raw", "SR Legacy"));

        assertEquals(1, matcher.findBestMatchWithMetadata(
                "Chicken", candidates).orElseThrow().getCandidateIndex());
    }

    @Test
    void doesNotTreatAnArbitraryPrefixAsAClassification() {
        List<UsdaFoodMatcher.Candidate> candidates = List.of(
                new UsdaFoodMatcher.Candidate(
                        "Chimichanga, chicken", "Survey (FNDDS)"));

        assertTrue(matcher.findBestMatchWithMetadata(
                "Chicken", candidates).isEmpty());
        assertTrue(matcher.findBestMatchWithMetadata("Garlic", List.of(
                new UsdaFoodMatcher.Candidate(
                        "Casserole, garlic", "Survey (FNDDS)"))).isEmpty());
    }

    @Test
    void explicitPreparationIsPreserved() {
        List<String> candidates = List.of(
                "Chicken, broilers or fryers, breast, meat only, raw",
                "Chicken, broilers or fryers, breast, meat only, cooked, roasted",
                "Chicken, broilers or fryers, breast, meat only, cooked, fried");

        assertEquals(1, matcher.findBestMatch("Cooked chicken breast", candidates)
                .orElseThrow().getCandidateIndex());
        assertEquals(1, matcher.findBestMatch("Roasted chicken breast", candidates)
                .orElseThrow().getCandidateIndex());
        assertEquals(2, matcher.findBestMatch("Fried chicken breast", candidates)
                .orElseThrow().getCandidateIndex());
    }

    @Test
    void bm25RanksBasicCompoundIngredientAboveProcessedProducts() {
        List<String> candidates = List.of(
                "Lunchmeat, chicken breast, sliced",
                "Chicken breast patty, breaded and fried",
                "Chicken, broilers or fryers, breast, meat only, raw");

        UsdaFoodMatcher.Match match = matcher.findBestMatch(
                "Chicken breast", candidates).orElseThrow();

        assertEquals(2, match.getCandidateIndex());
        assertTrue(match.getScore() > 0.0);
    }

    @Test
    void acceptsLegitimateReorderedIdentityTerms() {
        List<String> candidates = List.of(
                "Olive oil dressing, creamy",
                "Oil, olive, salad or cooking");

        assertEquals(1, matcher.findBestMatch("Olive oil", candidates)
                .orElseThrow().getCandidateIndex());
    }

    @Test
    void preservesPrimaryMatchesForRecordedBasicIngredients() {
        assertEquals(0, matcher.findBestMatch("Vegetable oil", List.of(
                "Vegetable oil, NFS")).orElseThrow().getCandidateIndex());
        assertEquals(1, matcher.findBestMatch("Garlic", List.of(
                "Garlic bread", "Garlic, raw"))
                .orElseThrow().getCandidateIndex());
        assertEquals(1, matcher.findBestMatch("Butter", List.of(
                "Peanut butter, smooth", "Butter, NFS"))
                .orElseThrow().getCandidateIndex());
        assertEquals(1, matcher.findBestMatch("Potato starch", List.of(
                "Bread, made with potato starch", "Potato starch, unmodified"))
                .orElseThrow().getCandidateIndex());
    }

    @Test
    void explicitPowderRetainsRequestedFoodForm() {
        List<String> candidates = List.of(
                "Onions, raw",
                "Spices, onion powder");

        assertEquals(1, matcher.findBestMatch("Onion powder", candidates)
                .orElseThrow().getCandidateIndex());
    }

    @Test
    void rejectsQueryTokensBuriedInsideACompoundFood() {
        List<String> candidates = List.of(
                "Rolls, gluten-free, made with tapioca starch and potato starch",
                "Bread, gluten-free, made with potato starch and rice flour");

        assertTrue(matcher.findBestMatch("Potato starch", candidates).isEmpty());
        assertTrue(matcher.findBestMatch("Onion", List.of("Bread, onion")).isEmpty());
    }

    @Test
    void rejectsUnrequestedSubstitutesWithoutIngredientSpecificRules() {
        List<String> candidates = List.of(
                "Chicken, meatless, NFS",
                "Imitation cheese");

        assertTrue(matcher.findBestMatch("Chicken", candidates).isEmpty());
        assertTrue(matcher.findBestMatch("Cheese", candidates).isEmpty());
    }

    @Test
    void rejectsUnqualifiedPartsForAnAmbiguousSingleWordIngredient() {
        List<String> candidates = List.of(
                "Chicken feet",
                "Chicken, back",
                "Chicken, meatless, NFS");

        assertTrue(matcher.findBestMatch("Chicken", candidates).isEmpty());
    }

    @Test
    void doesNotForceAmbiguousGenericChickenOrSoyVermicelli() {
        assertTrue(matcher.findBestMatch("Chicken", List.of(
                "Chicken, back", "Chicken feet", "Chicken, meatless, NFS"))
                .isEmpty());
        assertTrue(matcher.findBestMatch("Vermicelli Pasta", List.of(
                "Vermicelli, made from soy", "Rice noodles, cooked"))
                .isEmpty());
    }

    @Test
    void handlesEmptyAndAmbiguousCandidateLists() {
        assertTrue(matcher.findBestMatch("Rice", List.of()).isEmpty());
        assertTrue(matcher.findBestMatch("", List.of("Rice, raw")).isEmpty());
        assertTrue(matcher.findBestMatch(
                "Rice", List.of("Soup, chicken and rice")).isEmpty());
    }
}
