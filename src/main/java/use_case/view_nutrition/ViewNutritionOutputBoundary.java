package use_case.view_nutrition;

/**
 * Output boundary for presenting recipe nutrition results.
 */
public interface ViewNutritionOutputBoundary {

    /**
     * Presents the available nutrition data for the completed request.
     *
     * @param outputData nutrition totals, ingredient contributions, and availability details
     */
    void prepareSuccessView(ViewNutritionOutputData outputData);

    /**
     * Presents a failure for the corresponding nutrition request.
     *
     * @param requestId identifier of the nutrition request
     * @param errorMessage message that can be displayed to the user
     */
    void prepareFailView(long requestId, String errorMessage);
}
