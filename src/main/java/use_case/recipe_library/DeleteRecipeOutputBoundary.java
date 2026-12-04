package use_case.recipe_library;

public interface DeleteRecipeOutputBoundary {

    void prepareSuccessView(DeleteRecipeOutputData outputData);

    void prepareFailView(String errorMessage);
}
