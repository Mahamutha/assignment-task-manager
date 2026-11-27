package service;

import model.Task;

import java.util.Comparator;

/**
 * Strategy: one way to order tasks. Ascending or descending is handled by TaskQuery,
 * so each strategy only says what "smaller" means.
 */
public interface SortStrategy {

    Comparator<Task> comparator();
}
