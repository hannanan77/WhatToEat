# WhatToEat

## Team Information

### Team Members
- Baojie Geng
- Jiahuan He
- Qianhui Yang
- Jingcheng Yu

---

## Project Description

### Domain
Food & Cooking / Lifestyle

### Specification

WhatToEat is a recipe management application that allows users to search for recipes, browse their recipe collection, and create and save their own recipes for future use. Recipes include ingredients, their quantities, and cooking instructions. Users can view the nutritional information of a recipe, including estimated values when necessary. They can also create, save, and manage weekly meal plans by assigning recipes to breakfast, lunch, or dinner on specific days, with the option to export their plans as PDFs.


---

## User Stories

### User Story 1 — Search and Browse Recipes
As a user, I want to browse and search for recipes by names so that I can quickly discover dishes I would like to prepare.

### User Story 2 — Add a Recipe
As a home cook, I want to add and save my own recipes so that I can access them again later.

### User Story 3 — View Recipe Nutrition
As a home cook, I want to view the nutritional information of a selected recipe so that I can make better dietary choices.

### User Story 4 — Weekly Meal Planner
As a user, I want to assign recipes to meals throughout the week so that I can organize what I will cook.

---

## Use Cases

### Use Case 1 — Search and Browse Recipes

**Name:** Search and Browse Recipes

**Primary Actor:** User

**Preconditions:**
- The application is available to the user.

**Trigger:** The user chooses to browse or search for recipes.

**Main Success Scenario:**

1. The system presents available recipes.
2. The user enters a recipe name to search for recipes.
3. The system presents matching recipes.
4. The user selects a recipe.
5. The system presents the recipe's ingredients and cooking instructions.

**Extensions:**

**2a. The user chooses to browse without searching.**
- The user selects a recipe from the available recipes.
- The use case continues at Step 5.

**2b. The search input is empty.**
- The system informs the user that search criteria are required.

**3a. No matching recipes are found.**
- The system informs the user that no matching recipes are available.

**3b. The recipe information cannot be retrieved.**
- The system informs the user of the failure.

**Success Outcome:** The user finds a recipe and views its ingredients and cooking instructions.

**Class diagram**

`RecipeLibraryAssembly` wires this use case. It receives `RecipeLibraryDataAccessInterface`, `OnlineRecipeGateway`, and `RecipeImageCache`. `Main` supplies `FileRecipeLibraryDataAccess`, `TheMealDbGateway`, and `LocalRecipeImageCache`. `ResolveSelectedRecipe` has no input boundary; its controller depends on the concrete interactor.

```mermaid
classDiagram
    direction TB

    class RecipesPanel
    class RecipeCard
    class RecipeBrowserViewModel
    class RecipeSelectionResolver {
        <<interface>>
        +resolve()
    }

    class BrowseSavedRecipesController
    class SearchOnlineRecipesController
    class ImportRecipeController
    class DeleteRecipeController
    class ResolveSelectedRecipeController

    class BrowseSavedRecipesPresenter
    class SearchOnlineRecipesPresenter
    class ImportRecipePresenter
    class DeleteRecipePresenter

    class BrowseSavedRecipesInputBoundary {
        <<interface>>
        +execute()
    }
    class SearchOnlineRecipesInputBoundary {
        <<interface>>
        +execute(inputData)
    }
    class ImportRecipeInputBoundary {
        <<interface>>
        +execute(inputData)
    }
    class DeleteRecipeInputBoundary {
        <<interface>>
        +execute(inputData)
    }

    class BrowseSavedRecipesOutputBoundary {
        <<interface>>
    }
    class SearchOnlineRecipesOutputBoundary {
        <<interface>>
    }
    class ImportRecipeOutputBoundary {
        <<interface>>
    }
    class DeleteRecipeOutputBoundary {
        <<interface>>
    }

    class BrowseSavedRecipesInteractor
    class SearchOnlineRecipesInteractor
    class ImportRecipeInteractor
    class DeleteRecipeInteractor
    class ResolveSelectedRecipeInteractor {
        +resolve(recipeId, externalMealId)
    }

    class RecipeLibraryDataAccessInterface {
        <<interface>>
        +findAll()
        +findById(id)
        +existsBySourceId(sourceId)
        +saveImported(recipe, sourceId, category, attribution)
        +delete(recipeId)
    }
    class OnlineRecipeGateway {
        <<interface>>
        +searchByName(name)
        +findByMealId(mealId)
    }
    class RecipeImageCache {
        <<interface>>
        +cache(recipeId, remoteUrl)
    }

    class FileRecipeLibraryDataAccess
    class TheMealDbGateway
    class TheMealDbRecipeMapper
    class IngredientMeasureParser
    class LocalRecipeImageCache

    class Recipe
    class Ingredient
    class RecipeLibraryRecord
    class OnlineRecipe {
        +toRecipe(imageUrl) Recipe
    }

    RecipesPanel *-- RecipeCard
    RecipesPanel --> RecipeBrowserViewModel
    RecipesPanel --> RecipeSelectionResolver
    ResolveSelectedRecipeController ..|> RecipeSelectionResolver

    RecipesPanel --> BrowseSavedRecipesController
    RecipesPanel --> SearchOnlineRecipesController
    RecipesPanel --> ImportRecipeController
    RecipesPanel --> DeleteRecipeController

    BrowseSavedRecipesController --> BrowseSavedRecipesInputBoundary
    BrowseSavedRecipesController --> RecipeBrowserViewModel
    SearchOnlineRecipesController --> SearchOnlineRecipesInputBoundary
    SearchOnlineRecipesController --> SearchOnlineRecipesPresenter
    SearchOnlineRecipesController --> RecipeBrowserViewModel
    ImportRecipeController --> ImportRecipeInputBoundary
    ImportRecipeController --> RecipeBrowserViewModel
    DeleteRecipeController --> DeleteRecipeInputBoundary
    DeleteRecipeController --> RecipeBrowserViewModel
    ResolveSelectedRecipeController --> ResolveSelectedRecipeInteractor

    BrowseSavedRecipesInteractor ..|> BrowseSavedRecipesInputBoundary
    SearchOnlineRecipesInteractor ..|> SearchOnlineRecipesInputBoundary
    ImportRecipeInteractor ..|> ImportRecipeInputBoundary
    DeleteRecipeInteractor ..|> DeleteRecipeInputBoundary

    BrowseSavedRecipesPresenter ..|> BrowseSavedRecipesOutputBoundary
    SearchOnlineRecipesPresenter ..|> SearchOnlineRecipesOutputBoundary
    ImportRecipePresenter ..|> ImportRecipeOutputBoundary
    DeleteRecipePresenter ..|> DeleteRecipeOutputBoundary

    BrowseSavedRecipesPresenter --> RecipeBrowserViewModel
    SearchOnlineRecipesPresenter --> RecipeBrowserViewModel
    ImportRecipePresenter --> RecipeBrowserViewModel
    DeleteRecipePresenter --> RecipeBrowserViewModel

    BrowseSavedRecipesInteractor --> BrowseSavedRecipesOutputBoundary
    BrowseSavedRecipesInteractor --> RecipeLibraryDataAccessInterface
    SearchOnlineRecipesInteractor --> SearchOnlineRecipesOutputBoundary
    SearchOnlineRecipesInteractor --> OnlineRecipeGateway
    SearchOnlineRecipesInteractor --> RecipeLibraryDataAccessInterface
    ImportRecipeInteractor --> ImportRecipeOutputBoundary
    ImportRecipeInteractor --> OnlineRecipeGateway
    ImportRecipeInteractor --> RecipeLibraryDataAccessInterface
    ImportRecipeInteractor --> RecipeImageCache
    DeleteRecipeInteractor --> DeleteRecipeOutputBoundary
    DeleteRecipeInteractor --> RecipeLibraryDataAccessInterface
    ResolveSelectedRecipeInteractor --> RecipeLibraryDataAccessInterface
    ResolveSelectedRecipeInteractor --> OnlineRecipeGateway

    FileRecipeLibraryDataAccess ..|> RecipeLibraryDataAccessInterface
    TheMealDbGateway ..|> OnlineRecipeGateway
    LocalRecipeImageCache ..|> RecipeImageCache
    TheMealDbGateway ..> TheMealDbRecipeMapper
    TheMealDbRecipeMapper ..> IngredientMeasureParser

    RecipeLibraryRecord *-- Recipe
    Recipe "1" o-- "*" Ingredient
    OnlineRecipe o-- "*" Ingredient
    OnlineRecipe ..> Recipe : toRecipe
    FileRecipeLibraryDataAccess ..> RecipeLibraryRecord
    TheMealDbRecipeMapper ..> OnlineRecipe
```

### Use Case 2 — Add a Recipe

**Name:** Add a Recipe

**Primary Actor:** Home cook

**Preconditions:**
- The application is available to the user.

**Trigger:** The user chooses to add a recipe.

**Main Success Scenario:**

1. The system requests the recipe's information.
2. The user provides the recipe title, ingredients, ingredient quantities and units, cooking instructions, and number of servings.
3. The user confirms the recipe information.
4. The system validates the provided information.
5. The system creates and saves the recipe.
6. The system confirms that the recipe has been saved and makes it available in the user's recipe collection.

**Extensions:**

**2a. The user chooses to modify the cooking instructions.**
- The user adds or removes cooking steps.
- The user may undo the addition or removal of a step.
- At least one cooking step must remain.

**4a. Required information is missing or invalid.**
- The system identifies the problem.
- The entered information is preserved so that the user can make corrections.

**5a. The recipe cannot be saved.**
- The system informs the user of the failure.
- The entered information is preserved so that the user can retry.

**Success Outcome:** The new recipe is saved and can be accessed again later.


### Use Case 3 — View Recipe Nutrition

**Name:** View Recipe Nutrition

**Primary Actor:** User

**Preconditions:**
- The user has selected a recipe.
- The recipe contains ingredient information.

**Trigger:** The user requests to view the recipe's nutritional information.

**Main Success Scenario:**

1. The user requests nutritional information for the selected recipe.
2. The system identifies the recipe's ingredients, quantities, and serving information.
3. The system obtains nutritional information for the ingredients.
4. The system calculates the nutritional contribution of each ingredient, the total nutritional values of the recipe, and per-serving values when possible.
5. The system presents the nutritional breakdown, including calories, protein, carbohydrates, and fat, with estimated values clearly identified.

**Extensions:**

**2a. An ingredient's weight cannot be directly determined.**
- The system estimates the weight when sufficient reference information is available and labels the estimate accordingly.
- Otherwise, the system identifies the unavailable information.

**2b. The recipe does not provide a serving count.**
- The system estimates or assumes a serving count when appropriate and clearly indicates its source.

**3a. Nutritional information is unavailable for an ingredient.**
- The system displays "Not Available" for the missing information and identifies incomplete nutritional totals.

**3b. The nutritional calculation cannot be completed.**
- The system informs the user of the failure.
- The use case ends.

**4a. No serving count can be determined or reasonably assumed.**
- The system presents the recipe's total nutritional values without per-serving values.

**Success Outcome:** The user can view the recipe's nutritional information, including individual ingredient contributions, total nutritional values, and per-serving values when available. Estimated and unavailable information is clearly identified.


### Use Case 4A — Plan Weekly Meals

**Name:** Plan Weekly Meals

**Related User Story:** User Story 4 — Weekly Meal Planner

**Primary Actor:** User

**Preconditions:**
- A weekly plan has been selected.

**Trigger:** The user chooses to assign or replace a recipe for a meal, clear the weekly plan, or export the plan.

**Main Success Scenario:**

1. The user selects a day and meal within the weekly plan.
2. The system presents the available saved recipes.
3. The user selects a recipe.
4. The system updates and saves the meal assignment.
5. The system presents the updated weekly meal plan.

**Extensions:**

**1a. The user chooses to clear the weekly meal plan.**
- The system requests confirmation.
- If confirmed, the system removes all meal assignments for the selected week and saves the updated plan.
- Otherwise, the existing assignments remain unchanged.
- The use case ends.

**1b. The user chooses to export the weekly meal plan.**
- The system exports the selected weekly meal plan as a PDF.
- If the export fails, the system informs the user of the failure.
- The use case ends.

**2a. No saved recipes are available.**
- The system indicates that no recipes are available for assignment.

**3a. The user cancels the recipe selection.**
- The existing meal assignment remains unchanged.
- The use case ends.

**4a. The meal assignment cannot be saved.**
- The system informs the user of the failure.
- The previously saved assignments remain unchanged.

**Success Outcome:** The selected recipe is assigned to the specified meal and the updated weekly plan is saved.


### Use Case 4B — Manage Weekly Plans

**Name:** Manage Weekly Plans

**Related User Story:** User Story 4 — Weekly Meal Planner

**Primary Actor:** User

**Preconditions:**
- The weekly meal planner is available to the user.

**Trigger:** The user chooses to manage a weekly plan.

**Main Success Scenario:**

1. The system presents the available weekly plans.
2. The user chooses to create, move, hide, restore, or delete a weekly plan.
3. The user provides the required information or confirmation.
4. The system performs the requested operation and saves the relevant changes.
5. The system presents the updated weekly plans.

**Extensions:**

**3a. The user cancels the operation.**
- The existing weekly plans remain unchanged.
- The use case ends.

**4a. The requested operation cannot be completed.**
- The system informs the user of the failure.

**4b. The destination week already contains a saved plan.**
- The system informs the user that the weekly plan cannot be moved to the selected week.
- The existing weekly plans remain unchanged.

**Success Outcome:** The requested weekly plan management operation is completed and the updated plans are available to the user.

---
---

## Minimal Viable Product (MVP)

| Team Member  | MVP Use Case                           |
|--------------|----------------------------------------|
| Jiahuan He   | Add Recipe                             |
| Qianhui Yang | View Recipe Nutrition                  |
| Baojie Geng  | Plan Weekly Meals, Manage Weekly Plans |
| Jingcheng Yu | Browse and Search Recipes              |

The MVP consists of four core user stories and five associated use cases.

---

## Entities

### Entity 1 — Recipe

Represents a recipe containing the information needed to prepare a dish.

**Instance Variables:**

- `id: String`
- `name: String`
- `ingredients: List<Ingredient>`
- `instructions: List<String>`
- `imageUrl: String`
- `servings: Integer`

**Methods:**

- `getId(): String`
- `getName(): String`
- `getIngredients(): List<Ingredient>`
- `getInstructions(): List<String>`
- `getImageUrl(): String`
- `getServings(): Integer`


### Entity 2 — Ingredient

Represents an ingredient in a recipe, including its quantity and unit of measurement.

**Instance Variables:**

- `name: String`
- `quantity: Double`
- `unit: String`

**Methods:**

- `getName(): String`
- `getQuantity(): Double`
- `getUnit(): String`
- `hasKnownQuantity(): boolean`
- `getNormalizedUnit(): String`
- `getWeightInGrams(): Double`


### Entity 3 — MealPlan

Represents a weekly meal plan containing recipes assigned to specific days and meals.

**Instance Variables:**

- `weekStartDate: LocalDate`
- `entries: List<MealPlanEntry>`

**Methods:**

- `getWeekStartDate(): LocalDate`
- `getEntries(): List<MealPlanEntry>`
- `addEntry(entry: MealPlanEntry): void`
- `removeEntry(date: LocalDate, mealType: String): boolean`
- `replaceEntry(entry: MealPlanEntry): void`
- `getEntry(date: LocalDate, mealType: String): MealPlanEntry`
- `movedTo(destination: LocalDate): MealPlan`


### Entity 4 — MealPlanEntry

Represents the assignment of a recipe to a specific date and meal type.

**Instance Variables:**

- `date: LocalDate`
- `mealType: String`
- `recipeId: String`

**Methods:**

- `getDate(): LocalDate`
- `getMealType(): String`
- `getRecipeId(): String`


---

## API Usage

### API 1: TheMealDB

**Documentation:** https://www.themealdb.com/api.php

**How it is used in the program:**

TheMealDB is used to search for recipes by name and retrieve recipe information, including ingredients, quantities, cooking instructions, and images.

### API 2: USDA FoodData Central

**Documentation:** https://fdc.nal.usda.gov/api-guide/

**How it is used in the program:**

USDA FoodData Central provides nutritional data per 100 grams of an ingredient and portion weight information when available. The application uses this data to calculate calories, protein, carbohydrates, and fat for individual ingredients, entire recipes, and individual servings.

When ingredient weights or serving counts are unavailable, reference weights or reasonable estimates may be used. Estimated and unavailable nutritional values are clearly identified.

The application accesses USDA FoodData Central through a shared proxy, so no personal USDA API key is required. Set `USDA_PROXY_URL` only to use a different compatible proxy.


---

## UI Sketch
<img width="1810" height="1182" alt="image" src="https://github.com/user-attachments/assets/a859a808-3099-4478-abce-51fe627cc71a" />

## Design Diagrams

### UML Class Diagram
<img width="1580" height="1120" alt="UML Draft" src="https://github.com/user-attachments/assets/12aeb3c3-00e7-4875-890f-d0970b4d34fc" />

- [Add Recipe — UML Class Diagram](docs/images/add_recipe_uml.png)
- [Search and Browse Recipes — UML Class Diagram](docs/images/search-browse-recipes-class.svg)
- [View Nutrition — UML Class Diagram](docs/images/view-nutrition-class.svg)
- [Weekly Meal Planner — UML Class Diagram](docs/images/weekly-meal-planner-class.svg)

### Sequence Diagrams

- [Add Recipe: saving and result presentation](docs/add-recipe-sequence.md)
- [Search and Browse Recipes — Sequence Diagram](docs/search-browse-recipes-sequence.md)
- [View Nutrition — Sequence Diagram](docs/view-nutrition-sequence.md)
- [Weekly Meal Planner — Sequence Diagram](docs/weekly-meal-planner-sequence.md)

---

## How to Run

1. Clone the repository and open it in IntelliJ IDEA.
2. Use JDK 11 or later and load the Maven dependencies.
3. Run `src/main/java/app/Main.java`.

An internet connection is required for API-based features. No personal API key is needed.

---

## Notes

- Reference weights are used when exact ingredient weights cannot be determined, and estimated values are clearly labeled.
- Potential future features include shopping list generation and food allergy filtering.

