# Weekly Meal Planner — Sequence Diagram

Scenario: With an empty meal slot's recipe picker open, the user selects a saved recipe and clicks **Add Recipe**. The planner saves the assignment and refreshes the calendar.

```mermaid
sequenceDiagram
    actor U as User
    participant V as WeeklyMealPlanView
    participant C as WeeklyMealPlanController
    participant I as WeeklyMealPlanInteractor
    participant M as MealPlan
    participant D as FileWeeklyMealPlanDataAccess
    participant P as WeeklyMealPlanPresenter
    participant VM as WeeklyMealPlanViewModel

    U->>V: Select a saved recipe and click Add Recipe
    V->>C: addEntry(date, meal, recipeId)
    Note over C: Create WeeklyMealPlanInputData
    C->>I: addEntry(inputData)
    Note over C,I: Via WeeklyMealPlanInputBoundary

    I->>I: copyOf(mealPlan)
    I->>M: getEntry(date, mealType)
    M-->>I: null for the empty slot
    I->>M: addEntry(entry)
    Note over I,M: Apply the assignment to the candidate plan
    I->>I: persistPlan(candidate, successMessage, failureMessage)
    I->>I: copyOf(candidate)
    I->>D: save(copyOf(candidate))
    Note over I,D: Via WeeklyMealPlanDataAccessInterface

    alt Save succeeds
        D-->>I: Return normally
        Note over I: Keep the candidate as the current plan
        I->>I: presentPlan(successMessage)
        I->>P: prepareSuccessView(outputData)
        P->>VM: showSuccess(entries, assignments, message)
        VM-->>V: Property change event "state"
        V->>V: refresh()
        Note over V: Show the newly assigned recipe
    else Save throws IOException
        D-->>I: IOException
        I->>P: prepareFailView(failureMessage)
        P->>VM: showError(failureMessage)
        VM-->>V: Property change event "state"
        V->>V: refresh()
        Note over V: Show the error and keep the previous assignments
    end

    Note over V: The confirmation handler closes the picker after addEntry returns
```

## Design notes

See the [UML class diagram](images/weekly-meal-planner-class.svg) for source dependencies.

- **Single responsibility.** The assembly builds the planner. Manage Weeks handles selection, visibility, and week operations. The view lays out the calendar and confirms deletion. `MealPlan.movedTo` preserves the relative day of each assignment.
- **Dependency inversion.** The use cases declare the storage contracts. The assembly provides file-backed plans, the existing Preferences node and a read-only recipe snapshot. An in-memory store can support use-case tests through the same contracts.
- **Interface segregation.** Meal assignments use plan load/save and a read-only picker contract. Week management uses file listing, moving, deletion and a separate visibility contract. The planner's picker requires only an ID, name and image location from the collection.
- **Storage compatibility.** Week assignments keep the existing per-week properties files, meal names and recipe IDs. Week visibility keeps the existing `/app/weeks` Preferences node and its date keys. A replacement storage adapter can keep the same domain and adapter contracts.

## Failed plan load

A failed load keeps the last successfully loaded assignments in the calendar and disables assignment edits and clearing. The interactor guards all writes while the load has failed, including a direct save request. The Retry Load button runs the same load operation. A successful load restores editing, including when the week has no saved file and loads as empty.

## Week move runtime sequence

```mermaid
sequenceDiagram
    participant V as WeeklyPlannerView
    participant C as ManageWeeksController
    participant U as ManageWeeksInteractor
    participant S as WeekPlanStore
    participant D as MealPlan
    participant M as Preferences adapter
    participant P as Presenter and ViewModel
    V->>C: Change week date
    C->>U: Move source to destination
    U->>S: Check destination and load source
    alt Destination has no saved plan
        S->>D: Prepare shifted copy
        S->>S: Write destination, then delete source
        alt File move succeeds
            S-->>U: Move complete
            U->>M: Mark source removed and destination visible
            U->>P: Publish selected week and invalidated calendars
            P-->>V: Refresh sidebar and open destination calendar
        else File move fails
            S-->>U: Report storage failure
            U->>P: Publish move failure
        end
    else Destination already has a saved file
        S-->>U: Report destination conflict
        U->>P: Publish conflict warning
    end
```

The view coordinates calendar loading from the week selection result. It retains one calendar per visited date to preserve the selected day and in-memory state when users switch weeks. The PDF renderer receives the calendar's current assignment and recipe-name snapshot.
