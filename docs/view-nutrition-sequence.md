# View Nutrition — Sequence Diagram

Scenario: The user clicks **View Nutrition** on an already resolved recipe with
one ingredient measured in grams and a known serving count. The controller
starts a fresh request because there is no reusable prefetch. The ingredient
lookup misses the cache in `UsdaNutritionDataAccess`.

```mermaid
sequenceDiagram
    actor User
    participant R as RecipesPanel
    participant A as NutritionAssembly
    participant D as ViewNutritionDialog
    participant V as ViewNutritionView
    participant C as ViewNutritionController
    participant T as SwingNutritionTaskRunner
    participant I as ViewNutritionInteractor
    participant DAO as UsdaNutritionDataAccess
    participant H as UsdaHttpClient
    participant API as USDA proxy
    participant P as ViewNutritionPresenter
    participant M as ViewNutritionViewModel

    User->>R: Click View Nutrition
    R->>R: openViewNutrition(button)
    R->>A: showForRecipe(recipe, button)
    Note over R,A: Through viewNutritionAction.accept(recipe, button)
    A->>D: showForRecipe(recipe, opener)
    D->>V: setSelectedRecipe(recipe)
    D->>V: requestNutrition()
    V->>C: execute(selectedRecipe)
    C->>C: startRequest(selectedRecipe)
    C->>M: setLoading(requestId, recipeName, servings)
    Note over V,M: The state notification shows loading in the view
    C->>T: submit(task, onFailure)
    T->>I: execute(inputData)
    Note over T,I: SwingWorker runs the task via ViewNutritionInputBoundary
    I->>I: calculateNutrition(requestId, recipe)
    Note over I,DAO: lookupNutrition schedules the ingredient lookup on a worker
    I->>DAO: findNutrition(lookupName)
    Note over I,DAO: Via NutritionDataAccessInterface
    DAO->>H: search(name)
    H->>API: POST /fdc/v1/foods/search
    Note over H,API: The proxy can serve cached JSON or query USDA FoodData Central

    alt USDA search returns usable nutrition
        API-->>H: HTTP 200 with search JSON
        H-->>DAO: Response body
        DAO-->>I: Matched IngredientNutritionData wrapped in Optional
        I->>I: calculateIngredient(prepared, nutritionResult)
        I->>I: divideNutrition(totalNutrition, servings)
        I->>P: prepareSuccessView(outputData)
        P->>M: setNutrition(outputData, servings, totalValues, perServingValues, rows, statusMessage, retryMessage)
    else Proxy returns HTTP 502
        API-->>H: HTTP 502
        H-->>DAO: IOException
        DAO-->>I: UncheckedIOException
        Note over I,DAO: Future.get() throws ExecutionException. No lookup completed.
        I->>P: prepareFailView(requestId, LOOKUP_ERROR)
        P->>M: setError(requestId, errorMessage)
    end

    Note over I,P: Presenter is called via ViewNutritionOutputBoundary
    M->>M: notifyStateChanged()
    M-->>V: propertyChange(event)
    Note over M,V: PropertyChangeSupport publishes the state event
    Note over V: Run rendering on the Swing EDT
    V->>V: applyViewModelState()
    V->>M: snapshot()
    M-->>V: DisplayState
    alt Nutrition available
        V->>V: updateIngredientRows(ingredientRows)
        Note right of V: Show recipe totals, per-serving totals, and ingredient rows
    else Recipe-wide lookup error
        V->>V: showBanner(ERROR, title, statusMessage)
        Note right of V: Show Nutrition could not be loaded and Retry
    end
```
