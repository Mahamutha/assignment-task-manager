package event;

import model.Task;

/** Observer: anything that wants to react to task events implements this. The service never knows the concrete class. */
public interface TaskEventListener {

    void onEvent(String eventType, Task task);
}
