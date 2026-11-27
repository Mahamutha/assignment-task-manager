package service;

import exception.BadGatewayException;
import model.Task;
import model.TaskRequest;
import parser.LlmClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Asks the language model for subtasks, one per line, in the form title|description. */
public class LlmBreakdownStrategy implements BreakdownStrategy {

    private static final String PROMPT =
            "Break the task below into 2 to 6 smaller subtasks.\n"
            + "Reply with ONLY the subtasks, one per line, in the form title|description.\n"
            + "No numbering, no bullets, no code fences, no other text.\n"
            + "Task title: %s\n"
            + "Task description: %s";

    private final LlmClient client;

    public LlmBreakdownStrategy(LlmClient client) {
        if (client == null) {
            throw new IllegalArgumentException("client must not be null");
        }
        this.client = client;
    }

    @Override
    public List<TaskRequest> breakDown(Task parent) {
        String reply;
        try {
            reply = client.send(String.format(PROMPT, parent.getTitle(), parent.getDescription()));
        } catch (IOException | RuntimeException e) {
            throw new BadGatewayException("The language model call failed: " + e.getMessage());
        }

        List<TaskRequest> items = new ArrayList<>();
        for (String rawLine : reply.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("```")) {
                continue;
            }
            int bar = line.indexOf('|');
            if (bar < 0) {
                throw new BadGatewayException("A subtask line was not in the form title|description");
            }
            String title = line.substring(0, bar).trim();
            String description = line.substring(bar + 1).trim();
            items.add(new TaskRequest(title, description, "false", null, null));
        }
        if (items.isEmpty()) {
            throw new BadGatewayException("The language model returned no subtasks");
        }
        return items;
    }
}
