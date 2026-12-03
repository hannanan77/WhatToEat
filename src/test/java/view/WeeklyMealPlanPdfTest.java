package view;

import entity.MealPlanEntry;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeeklyMealPlanPdfTest {
    @TempDir
    Path directory;

    @Test
    void exportsPrintablePageFromCalendarSnapshot() throws Exception {
        Path file = directory.resolve("week.pdf");
        LocalDate week = LocalDate.of(2026, 11, 23);
        WeeklyMealPlanPdf.write(file, week, List.of("Breakfast", "Lunch", "Dinner"),
                List.of(new MealPlanEntry(week.plusDays(2), "Dinner", "soup")),
                Map.of("soup", "Soup"));

        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            assertEquals(1, document.getNumberOfPages());
            assertEquals(792, document.getPage(0).getMediaBox().getWidth());
            assertTrue(document.getPage(0).getResources().getXObjectNames().iterator().hasNext());
        }
    }
}
