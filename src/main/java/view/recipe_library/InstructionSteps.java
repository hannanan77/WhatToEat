package view.recipe_library;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Display-only cleanup of instruction lines.
 * A line that is only a "STEP n" heading is merged into the following step.
 */
final class InstructionSteps {

    private static final Pattern STEP_HEADING = Pattern.compile(
            "(?i)^step\\s*\\d+\\s*[:.\\-\\u2013]?\\s*(.*)$");
    private static final Pattern HIGHLIGHT = Pattern.compile(
            "\\d+(?:\\.\\d+)?(?:\\s*[-\\u2013]\\s*\\d+(?:\\.\\d+)?)?\\s*"
                    + "(?:°\\s*[CFcf]|degrees(?:\\s*[CFcf])?|minutes?|mins?|hours?|hrs?)",
            Pattern.CASE_INSENSITIVE);

    private InstructionSteps() {
    }

    static List<String> merge(List<String> raw) {
        List<String> steps = new ArrayList<>();
        if (raw == null) {
            return steps;
        }
        for (String item : raw) {
            if (item == null || item.isBlank()) {
                continue;
            }
            String trimmed = item.trim();
            if (!containsHeading(trimmed)) {
                steps.add(trimmed);
                continue;
            }
            for (String line : trimmed.split("\\R")) {
                String text = line.trim();
                if (text.isEmpty()) {
                    continue;
                }
                Matcher heading = STEP_HEADING.matcher(text);
                if (heading.matches()) {
                    String rest = heading.group(1).trim();
                    if (!rest.isEmpty()) {
                        steps.add(rest);
                    }
                }
                else {
                    steps.add(text);
                }
            }
        }
        if (steps.isEmpty()) {
            for (String item : raw) {
                if (item != null && !item.isBlank() && !isPureHeading(item.trim())) {
                    steps.add(item.trim());
                }
            }
        }
        return steps;
    }

    static List<String> highlights(String text) {
        List<String> found = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return found;
        }
        Matcher matcher = HIGHLIGHT.matcher(text);
        while (matcher.find() && found.size() < 2) {
            String token = matcher.group().trim();
            if (!found.contains(token)) {
                found.add(token);
            }
        }
        return found;
    }

    private static boolean containsHeading(String text) {
        for (String line : text.split("\\R")) {
            if (STEP_HEADING.matcher(line.trim()).matches()) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPureHeading(String text) {
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            Matcher heading = STEP_HEADING.matcher(trimmed);
            if (!heading.matches() || !heading.group(1).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
