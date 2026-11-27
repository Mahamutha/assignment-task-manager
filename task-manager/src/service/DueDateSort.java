package service;

import model.Task;

import java.util.Comparator;

/**
 * Earliest due date first when ascending. Tasks with no due date go last when ascending.
 * TaskQuery reverses the whole order for descending, so undated tasks come first in that direction.
 */
public class DueDateSort implements SortStrategy {

    @Override
    public Comparator<Task> comparator() {
        // YYYY-MM-DD text sorts in date order, so a String comparison is enough.
        return Comparator.comparing(Task::getDueDate, Comparator.nullsLast(Comparator.naturalOrder()));
    }
}
