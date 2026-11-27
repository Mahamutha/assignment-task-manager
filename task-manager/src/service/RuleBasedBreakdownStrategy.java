package service;

import exception.ValidationException;
import model.Task;
import model.TaskRequest;

import java.util.ArrayList;
import java.util.List;

/** Offline breakdown: splits the title on " and " or commas. */
public class RuleBasedBreakdownStrategy implements BreakdownStrategy {

    @Override
    public List<TaskRequest> breakDown(Task parent) {
        String withoutCommas = parent.getTitle().replace(",", " and ");
        List<TaskRequest> items = new ArrayList<>();
        for (String piece : withoutCommas.split("(?i)\\s+and\\s+")) {
            String part = piece.trim();
            if (!part.isEmpty()) {
                String text = Character.toUpperCase(part.charAt(0)) + part.substring(1);
                items.add(new TaskRequest(text, text, "false", null, null));
            }
        }
        if (items.isEmpty()) {
            throw new ValidationException("title", "has nothing to break down");
        }
        return items;
    }
}
