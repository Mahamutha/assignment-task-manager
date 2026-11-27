package service;

import model.Task;

/**
 * Strategy: one rule that decides whether a task is in the results. To add a new filter, write a new class
 * (or a lambda) and pass it to TaskQuery.Builder.filter(...). Existing classes stay unchanged.
 */
@FunctionalInterface
public interface TaskFilter {

    boolean matches(Task task);
}
