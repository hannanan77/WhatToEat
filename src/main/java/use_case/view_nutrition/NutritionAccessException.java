package use_case.view_nutrition;

/** Indicates that the nutrition service rejected a request for access. */
public final class NutritionAccessException extends RuntimeException {

    /** Safe explanation for display alongside the Retry action. */
    public static final String MESSAGE = "The nutrition service denied access.";

    /** Creates a failure that contains only the safe explanation. */
    public NutritionAccessException() {
        super(MESSAGE);
    }
}
