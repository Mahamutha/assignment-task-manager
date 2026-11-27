package api;

import model.Task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Turns a Task into a Map for the response body. Keeps JSON knowledge out of the model. */
final class TaskMapper {

    private TaskMapper() {
    }

    static Map<String, Object> toMap(Task task) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", task.getId());
        map.put("title", task.getTitle());
        map.put("description", task.getDescription());
        map.put("completed", task.isCompleted());
        map.put("dueDate", task.getDueDate());
        map.put("priority", task.getPriority().name());
        map.put("parentId", task.getParentId());
        map.put("createdAt", task.getCreatedAt());
        return map;
    }

    static List<Map<String, Object>> toMapList(List<Task> tasks) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Task task : tasks) {
            list.add(toMap(task));
        }
        return list;
    }
}
