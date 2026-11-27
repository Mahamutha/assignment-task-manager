package service;

import exception.FieldIssue;
import exception.ValidationException;
import model.Priority;
import model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/**
 * Checks every rule for a task, and collects all the problems in one ValidationException
 * so a single request reports every bad field at once.
 */
public final class TaskRequestValidator {

    private TaskRequestValidator() {
    }

    public static void validate(TaskRequest request) {
        if (request == null) {
            throw new ValidationException("body", "is required");
        }
        List<FieldIssue> issues = new ArrayList<>();
        if (isBlank(request.getTitle())) {
            issues.add(new FieldIssue("title", "must not be empty"));
        }
        if (isBlank(request.getDescription())) {
            issues.add(new FieldIssue("description", "must not be empty"));
        }
        if (!"true".equals(request.getCompleted()) && !"false".equals(request.getCompleted())) {
            issues.add(new FieldIssue("completed", "must be exactly \"true\" or \"false\""));
        }
        // A blank due date counts as "not given".
        if (!isBlank(request.getDueDate()) && !DateHelper.isValidDate(request.getDueDate())) {
            issues.add(new FieldIssue("dueDate", "must be a real date in YYYY-MM-DD format"));
        }
        // A blank priority means the default (MEDIUM).
        if (!isBlank(request.getPriority()) && !isKnownPriority(request.getPriority())) {
            issues.add(new FieldIssue("priority", "must be LOW, MEDIUM or HIGH"));
        }
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }
    }

    /** Turns the text into a Priority. Throws 400 for anything that is not LOW, MEDIUM or HIGH. */
    public static Priority parsePriority(String value) {
        for (Priority priority : Priority.values()) {
            if (priority.name().equals(value)) {
                return priority;
            }
        }
        throw new ValidationException("priority", "must be LOW, MEDIUM or HIGH");
    }

    private static boolean isKnownPriority(String value) {
        for (Priority priority : Priority.values()) {
            if (priority.name().equals(value)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
