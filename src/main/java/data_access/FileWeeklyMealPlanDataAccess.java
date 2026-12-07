package data_access;

import entity.MealPlan;
import entity.MealPlanEntry;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import use_case.manage_weeks.WeekPlanStore;
import use_case.weekly_meal_plan.WeeklyMealPlanDataAccessInterface;

/** Persists a separate plan for each week in a local directory. */
public class FileWeeklyMealPlanDataAccess
        implements WeeklyMealPlanDataAccessInterface, WeekPlanStore {
    private final Path directory;

    /** Creates a file store rooted at the given meal-plan directory. */
    public FileWeeklyMealPlanDataAccess(Path directory) {
        this.directory = directory;
    }

    @Override
    public MealPlan load(LocalDate weekStartDate) throws IOException {
        MealPlan plan = new MealPlan(weekStartDate);
        Properties entries = new Properties();
        try (InputStream input = Files.newInputStream(planFile(weekStartDate))) {
            entries.load(input);
            for (String key : entries.stringPropertyNames()) {
                String[] slot = key.split(" ", 2);
                if (slot.length != 2) {
                    throw new IOException("Invalid meal plan slot.");
                }
                plan.addEntry(new MealPlanEntry(
                        LocalDate.parse(slot[0]), slot[1], entries.getProperty(key)));
            }
        } catch (NoSuchFileException exception) {
            return plan;
        } catch (DateTimeParseException | IllegalArgumentException exception) {
            throw new IOException("Invalid saved meal plan.", exception);
        }
        return plan;
    }

    @Override
    public void save(MealPlan mealPlan) throws IOException {
        write(mealPlan, true);
    }

    private void write(MealPlan mealPlan, boolean replace) throws IOException {
        Properties entries = new Properties();
        for (MealPlanEntry entry : mealPlan.getEntries()) {
            entries.setProperty(entry.getDate() + " " + entry.getMealType(), entry.getRecipeId());
        }

        Files.createDirectories(directory);
        Path temporaryFile = Files.createTempFile(directory, "meal-plan-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporaryFile)) {
                entries.store(output, null);
            }
            Path target = planFile(mealPlan.getWeekStartDate());
            if (replace) {
                Files.move(temporaryFile, target,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temporaryFile, target);
            }
        } finally {
            Files.deleteIfExists(temporaryFile);
        }
    }

    @Override
    public List<LocalDate> savedWeeks() throws IOException {
        List<LocalDate> weeks = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(Files::isRegularFile).forEach(file -> {
                String name = file.getFileName().toString();
                if (name.endsWith(".properties")) {
                    try {
                        LocalDate date = LocalDate.parse(name.substring(0, name.length() - 11));
                        if (date.getDayOfWeek() == java.time.DayOfWeek.MONDAY) {
                            weeks.add(date);
                        }
                    } catch (DateTimeParseException exception) {
                        // Files with unrelated names are not weekly plans.
                    }
                }
            });
        } catch (NoSuchFileException exception) {
            return List.of();
        }
        return weeks;
    }

    @Override
    public void checkMoveDestination(LocalDate destination) throws IOException {
        Path target = planFile(destination);
        if (Files.exists(target)) {
            throw new FileAlreadyExistsException(target.toString());
        }
    }

    @Override
    public void moveWeek(LocalDate source, MealPlan moved) throws IOException {
        LocalDate destination = moved.getWeekStartDate();
        write(moved, false);
        try {
            delete(source);
        } catch (IOException exception) {
            try {
                delete(destination);
            } catch (IOException rollback) {
                exception.addSuppressed(rollback);
            }
            throw exception;
        }
    }

    @Override
    public void delete(LocalDate weekStart) throws IOException {
        Files.deleteIfExists(planFile(weekStart));
    }

    private Path planFile(LocalDate weekStartDate) {
        return directory.resolve(weekStartDate + ".properties");
    }
}
