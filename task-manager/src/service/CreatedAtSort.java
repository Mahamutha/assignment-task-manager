package service;

import model.Task;

import java.util.Comparator;

/** Oldest first when ascending. */
public class CreatedAtSort implements SortStrategy {

    @Override
    public Comparator<Task> comparator() {
        return Comparator.comparingLong(Task::getCreatedAt);
    }
}
