package service;

import model.Task;

import java.util.Locale;

/** Keeps tasks whose title or description contains the text, ignoring upper and lower case. */
public class SearchFilter implements TaskFilter {

    private final String needle;

    public SearchFilter(String text) {
        this.needle = text.toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean matches(Task task) {
        return task.getTitle().toLowerCase(Locale.ROOT).contains(needle)
                || task.getDescription().toLowerCase(Locale.ROOT).contains(needle);
    }
}
