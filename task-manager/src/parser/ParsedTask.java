package parser;

/** The fields a parser found. Values are not trusted until the service validates them. */
public class ParsedTask {

    private final String title;
    private final String description;
    private final String dueDate;
    private final String recurrence;

    public ParsedTask(String title, String description, String dueDate, String recurrence) {
        this.title = title;
        this.description = description;
        this.dueDate = dueDate;
        this.recurrence = recurrence;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getDueDate() {
        return dueDate;
    }

    /** "daily", "weekly", "monthly" or null. Parsed but not stored, because Task has no recurrence field. */
    public String getRecurrence() {
        return recurrence;
    }
}
