# Weekly Meal Planner design

## Source dependencies

Each arrow points from a class or component to a dependency in source code.

```mermaid
flowchart TD
    Main --> Assembly[WeeklyMealPlanAssembly]
    Preview[WeeklyMealPlanPreview] --> Assembly
    Assembly --> Planner[WeeklyPlannerView and WeeklyMealPlanView]
    Assembly --> Adapters[Controllers, Presenters and ViewModels]
    Assembly --> Engines[ManageWeeksInteractor and WeeklyMealPlanInteractor]
    Assembly --> Gateways[File and Preferences adapters]
    Planner --> Adapters
    Planner --> Data[Use-case output data and MealPlanEntry]
    Adapters --> Boundaries[Use-case input and output boundaries]
    Engines --> Boundaries
    Engines --> Ports[WeekPlanStore, WeekVisibilityStore, plan storage and recipe choice ports]
    Engines --> Entities[MealPlan and MealPlanEntry]
    Gateways --> Ports
    Gateways --> Entities
```

- **Single responsibility.** The assembly builds the planner. Manage Weeks handles selection, visibility, and week operations. The view lays out the calendar and confirms deletion. `MealPlan.movedTo` preserves the relative day of each assignment.
- **Dependency inversion.** The use cases declare the storage contracts. The assembly provides file-backed plans, the existing Preferences node and a read-only recipe snapshot. An in-memory store can support use-case tests through the same contracts.
- **Interface segregation.** Meal assignments use plan load/save and a read-only picker contract. Week management uses file listing, moving, deletion and a separate visibility contract. The planner's picker requires only an ID, name and image location from the collection.
- **Storage compatibility.** Week assignments keep the existing per-week properties files, meal names and recipe IDs. Week visibility keeps the existing `/app/weeks` Preferences node and its date keys. A replacement storage adapter can keep the same domain and adapter contracts.

## Assignment runtime sequence

```mermaid
sequenceDiagram
    participant V as WeeklyMealPlanView
    participant C as Controller
    participant U as WeeklyMealPlanInteractor
    participant D as MealPlan
    participant S as File storage
    participant P as Presenter and ViewModel
    V->>C: Request saved recipe choices
    C->>U: Load choices
    U->>S: Read choice snapshot via recipe reader
    U->>P: Publish names and image locations
    V->>C: Confirm date, meal and recipe
    C->>U: Assign or replace
    U->>D: Copy plan and update matching slot
    U->>S: Save candidate plan
    alt Save succeeds
        U->>U: Keep candidate as the current plan
        U->>P: Publish saved assignments
        P-->>V: Refresh calendar
    else Save fails
        U->>P: Report save failure
        P-->>V: Keep previous assignments and show retry message
    end
```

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
