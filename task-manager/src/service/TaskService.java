package service;

import event.EventType;
import event.TaskEventListener;
import exception.BadGatewayException;
import exception.NotFoundException;
import exception.ValidationException;
import model.Priority;
import model.Task;
import model.TaskRequest;
import parser.ParsedTask;
import repository.TaskRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * The business rules. It depends on the TaskRepository interface, not on a concrete store.
 * It is also the Observer subject: it tells listeners about every change.
 */
public class TaskService {

    private final TaskRepository repository;
    private final List<TaskEventListener> listeners = new CopyOnWriteArrayList<>();

    public TaskService(TaskRepository repository) {
        if (repository == null) {
            throw new IllegalArgumentException("repository must not be null");
        }
        this.repository = repository;
    }

    public void addListener(TaskEventListener listener) {
        if (listener == null) {
            throw new IllegalArgumentException("listener must not be null");
        }
        listeners.add(listener);
    }

    public void removeListener(TaskEventListener listener) {
        listeners.remove(listener);
    }

    public Task create(TaskRequest request) {
        return createWithParent(request, null);
    }

    /** Creates a subtask. The parent must exist and must itself be a top-level task. */
    public Task createSubtask(int parentId, TaskRequest request) {
        Task parent = getById(parentId);
        if (parent.getParentId() != null) {
            throw new ValidationException("parentId", "a subtask cannot have subtasks");
        }
        return createWithParent(request, parentId);
    }

    /** The task with this id, but only if it is top-level. Used before a breakdown. */
    public Task getTopLevelTask(int id) {
        Task task = getById(id);
        if (task.getParentId() != null) {
            throw new ValidationException("id", "a subtask cannot be broken down");
        }
        return task;
    }

    /**
     * Saves a list of subtasks from the breakdown strategy, all or nothing. Every item is validated first,
     * so if one is bad, none are saved. A bad item here means the model produced bad output, so it is a 502.
     */
    public List<Task> createBreakdown(int parentId, List<TaskRequest> items) {
        for (TaskRequest item : items) {
            try {
                TaskRequestValidator.validate(item);
            } catch (ValidationException e) {
                throw new BadGatewayException("The language model produced an invalid subtask", e.getIssues());
            }
        }
        List<Task> saved = new ArrayList<>();
        for (TaskRequest item : items) {
            saved.add(save(toTask(item, parentId)));
        }
        return saved;
    }

    /**
     * Saves a task made from the model's parsed output. Validation failures are reported as 502,
     * because the model produced them, not the user.
     */
    public Task createFromParsed(ParsedTask parsed) {
        TaskRequest request = new TaskRequest(parsed.getTitle(), parsed.getDescription(), "false",
                parsed.getDueDate(), null);
        try {
            TaskRequestValidator.validate(request);
        } catch (ValidationException e) {
            throw new BadGatewayException("The language model produced an invalid task", e.getIssues());
        }
        return save(toTask(request, null));
    }

    public Task getById(int id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("Task " + id + " was not found"));
    }

    public List<Task> listAll() {
        return repository.findAll();
    }

    public List<Task> listSubtasks(int parentId) {
        getById(parentId);
        return repository.findAll().stream()
                .filter(task -> task.getParentId() != null && task.getParentId() == parentId)
                .collect(Collectors.toList());
    }

    public List<Task> listByPriority(Priority priority) {
        return repository.findAll().stream()
                .filter(task -> task.getPriority() == priority)
                .collect(Collectors.toList());
    }

    /** Replaces a task's fields. Keeps its id, parent and creation time. */
    public Task update(int id, TaskRequest request) {
        Task existing = getById(id);
        TaskRequestValidator.validate(request);
        Task updated = builderFrom(request)
                .id(id)
                .parentId(existing.getParentId())
                .createdAt(existing.getCreatedAt())
                .build();
        Task saved = repository.save(updated);
        notifyListeners(EventType.UPDATED, saved);
        if (!existing.isCompleted() && saved.isCompleted()) {
            notifyListeners(EventType.COMPLETED, saved);
        }
        return saved;
    }

    /** Deletes the task and its subtasks. Each removed task fires its own DELETED event. */
    public void delete(int id) {
        Task task = getById(id);
        for (Task subtask : listSubtasks(id)) {
            repository.delete(subtask.getId());
            notifyListeners(EventType.DELETED, subtask);
        }
        repository.delete(task.getId());
        notifyListeners(EventType.DELETED, task);
    }

    /** Filter, then sort, then take one page. */
    public Page query(TaskQuery query) {
        if (query == null) {
            throw new ValidationException("query", "is required");
        }
        query.validate();

        List<Task> matched = new ArrayList<>();
        for (Task task : repository.findAll()) {
            if (query.matches(task)) {
                matched.add(task);
            }
        }

        Comparator<Task> order = query.sortStrategy().comparator();
        if (query.isDescending()) {
            order = order.reversed();
        }
        matched.sort(order.thenComparingInt(Task::getId));

        int total = matched.size();
        // long avoids integer overflow when the page number is very large.
        long from = (long) (query.getPage() - 1) * query.getPageSize();
        List<Task> items = from >= total
                ? List.of()
                : matched.subList((int) from, (int) Math.min(total, from + query.getPageSize()));
        return new Page(new ArrayList<>(items), query.getPage(), query.getPageSize(), total);
    }

    private Task createWithParent(TaskRequest request, Integer parentId) {
        TaskRequestValidator.validate(request);
        return save(toTask(request, parentId));
    }

    private Task save(Task task) {
        Task saved = repository.save(task);
        notifyListeners(EventType.CREATED, saved);
        return saved;
    }

    private void notifyListeners(String eventType, Task task) {
        for (TaskEventListener listener : listeners) {
            listener.onEvent(eventType, task);
        }
    }

    /** Converts a request that has already been validated into a Task (no id yet). */
    private static Task toTask(TaskRequest request, Integer parentId) {
        return builderFrom(request).parentId(parentId).build();
    }

    private static Task.Builder builderFrom(TaskRequest request) {
        String dueDate = request.getDueDate() == null || request.getDueDate().isBlank() ? null : request.getDueDate();
        Priority priority = request.getPriority() == null || request.getPriority().isBlank()
                ? Priority.MEDIUM
                : TaskRequestValidator.parsePriority(request.getPriority());
        return Task.builder(request.getTitle().trim(), request.getDescription().trim(),
                        Boolean.parseBoolean(request.getCompleted()))
                .dueDate(dueDate)
                .priority(priority);
    }
}
