# Search and Browse Recipes — Sequence Diagram

Scenario: The user types a recipe name and clicks Search TheMealDB. A blank name fails before any request. Otherwise the catalogue is searched, each result is checked against the saved collection, and a connection or response failure is shown separately from the result list.

```mermaid
sequenceDiagram
    actor User
    participant V as RecipesPanel
    participant C as SearchOnlineRecipesController
    participant P as SearchOnlineRecipesPresenter
    participant M as RecipeBrowserViewModel
    participant I as SearchOnlineRecipesInteractor
    participant G as TheMealDbGateway
    participant D as FileRecipeLibraryDataAccess

    Note over User,V: User enters a name and clicks Search TheMealDB
    User->>V: Click Search TheMealDB
    V->>V: onlineSearchAction.run()
    Note over V,C: RecipeLibraryAssembly registered this callback
    V->>C: execute(getSearchText())
    C->>P: startRequest()
    C->>M: setStatus("Searching TheMealDB...")
    M-->>V: firePropertyChange("status")
    V->>M: getStatus()
    M-->>V: status
    V->>V: setStatusMessage(status)

    Note over C,I: SwingWorker calls the interactor off the Swing thread
    C->>P: runRequest(request, action)
    P->>I: execute(new SearchOnlineRecipesInputData(query))
    Note over C,I: Interactor is called via SearchOnlineRecipesInputBoundary

    alt query is null or blank
        I->>P: prepareFailView("Enter a recipe name.")
    else query is present
        I->>G: searchByName(trimmed)
        Note over I,G: Via OnlineRecipeGateway

        alt TheMealDB throws IOException
            G-->>I: IOException
            I->>P: prepareFailView(failureMessage(exception))
        else Search returns recipes
            loop each OnlineRecipe
                I->>D: existsBySourceId(recipe.getMealId())
                Note over I,D: Via RecipeLibraryDataAccessInterface
                D-->>I: imported
            end
            Note over I,D: IOException from existsBySourceId uses the same prepareFailView
            I->>P: prepareSuccessView(new SearchOnlineRecipesOutputData(trimmed, matches))
        end
    end

    Note over I,P: Presenter is called via SearchOnlineRecipesOutputBoundary
    P->>P: publish(recipes, status)
    Note over P: A stale request is ignored
    P->>M: setRecipes(recipes, status)
    Note over P,M: Update is scheduled on the Swing EDT
    M-->>V: firePropertyChange("state")
    V->>M: getStatus()
    M-->>V: status
    V->>M: getRecipes()
    M-->>V: recipes
    V->>V: setStatusMessage(status)
    V->>V: setRecipes(recipes)
```
