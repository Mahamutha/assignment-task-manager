package parser;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;

/** Offline parser. It uses simple String checks instead of a model, so it works without a key. */
public class RuleBasedTaskParser implements TaskParser {

    private static final String LEAD_IN = "remind me to ";

    @Override
    public ParsedTask parse(String text, String today) {
        String lower = text.trim().toLowerCase(Locale.ROOT);
        String title = text.trim();
        if (lower.startsWith(LEAD_IN)) {
            title = title.substring(LEAD_IN.length()).trim();
        }
        title = capitalise(title);

        LocalDate now = LocalDate.parse(today);
        String dueDate = null;
        if (lower.contains("tomorrow")) {
            dueDate = now.plusDays(1).toString();
        } else if (Arrays.asList(lower.replaceAll("[^a-z0-9 ]", "").split(" ")).contains("1st")) {
            dueDate = nextFirstOfMonth(now).toString();
        }

        String recurrence = null;
        if (lower.contains("every month")) {
            recurrence = "monthly";
        } else if (lower.contains("every week")) {
            recurrence = "weekly";
        }
        return new ParsedTask(title, title, dueDate, recurrence);
    }

    /** The first "1st" on or after today. */
    static LocalDate nextFirstOfMonth(LocalDate today) {
        return today.getDayOfMonth() == 1 ? today : today.withDayOfMonth(1).plusMonths(1);
    }

    private static String capitalise(String s) {
        if (s.isEmpty()) {
            return s;
        }
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
