# Add Recipe Sequence Diagrams

These diagrams show recipe submission and result presentation.
Entity construction is summarized inside the interactor.
Assembly callbacks and image preview loading are omitted.

## 1. Save a Recipe

```mermaid
sequenceDiagram
    participant V as AddRecipeView
    participant C as AddRecipeController
    participant I as AddRecipeInteractor
    participant D as FileRecipeLibraryDataAccess
    participant P as AddRecipePresenter

    Note over V: User clicks Save
    V->>V: Read and validate form values

    alt Form validation fails
        V->>V: Display validation errors
        Note over V: Keep entered values
    else Form validation passes
        Note over V,C: Submit through SwingWorker
        V->>C: execute(name, ingredientRows, instructionsText, imageUrl, servings)
        C->>C: Normalize values and create AddRecipeInputData
        C->>I: execute(inputData)
        Note over C,I: Via AddRecipeInputBoundary

        I->>I: Create and validate Ingredient and Recipe objects

        alt Entity validation fails
            I->>P: prepareFailView(errorMessage)
        else Entity validation passes
            I->>D: save(recipe)
            Note over I,D: Via AddRecipeDataAccessInterface

            alt Save throws IOException
                D-->>I: IOException
                I->>P: prepareFailView(errorMessage)
            else Save succeeds
                D-->>I: Return normally
                I->>I: Create AddRecipeOutputData
                I->>P: prepareSuccessView(outputData)
            end
        end

        Note over I,P: Presenter is called via AddRecipeOutputBoundary
        Note over P: Continue with result presentation below
    end
```

## 2. Display the Result

```mermaid
sequenceDiagram
    participant I as AddRecipeInteractor
    participant P as AddRecipePresenter
    participant M as AddRecipeViewModel
    participant V as AddRecipeView

    alt Recipe saved successfully
        I->>P: prepareSuccessView(outputData)
        P->>M: showResult(message, true)
    else Validation or saving failed
        I->>P: prepareFailView(errorMessage)
        P->>M: showResult(errorMessage, false)
    end

    M->>M: Update message and successful fields
    M-->>V: Fire property change event "result"
    Note over M,V: Notification uses PropertyChangeSupport
    V->>M: getMessage()
    M-->>V: message
    V->>M: isSuccessful()
    M-->>V: successful

    Note over V: Schedule UI update on Swing EDT

    alt successful is true
        V->>V: Display success status
        V->>V: clearForm()
    else successful is false
        V->>V: Display error status and dialog
        Note over V: Keep entered values for retry
    end
```