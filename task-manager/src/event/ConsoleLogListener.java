package event;

import model.Task;

/** Prints one line for each event. */
public class ConsoleLogListener implements TaskEventListener {

    @Override
    public void onEvent(String eventType, Task task) {
        System.out.println("[event] " + eventType + " task #" + task.getId() + " \"" + task.getTitle() + "\"");
    }
}
