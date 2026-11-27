package api;

import exception.ApiException;
import exception.ConflictException;
import exception.ValidationException;
import model.Priority;
import model.Task;
import model.TaskRequest;
import parser.ParsedTask;
import parser.TaskParser;
import repository.IdempotencyStore;
import repository.StoredResponse;
import service.BreakdownStrategy;
import service.DateHelper;
import service.Page;
import service.TaskQuery;
import service.TaskRequestValidator;
import service.TaskService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The public operations. Each method returns an ApiResponse and never throws: every failure becomes
 * an error response in the same shape. The parsers and breakdown strategies come in as Suppliers, so the
 * API key is read on each call (a missing key gives 503, not a crash).
 */
public class TaskApi {

    private final TaskService service;
    private final Supplier<TaskParser> parsers;
    private final Supplier<BreakdownStrategy> breakdowns;
    private final IdempotencyStore idempotency;

    public TaskApi(TaskService service, Supplier<TaskParser> parsers,
                   Supplier<BreakdownStrategy> breakdowns, IdempotencyStore idempotency) {
        if (service == null || parsers == null || breakdowns == null || idempotency == null) {
            throw new IllegalArgumentException("TaskApi dependencies must not be null");
        }
        this.service = service;
        this.parsers = parsers;
        this.breakdowns = breakdowns;
        this.idempotency = idempotency;
    }

    /** POST: creates one task from structured input. 201, 400, 422. */
    public ApiResponse createTask(TaskRequest request, String idempotencyKey) {
        return idempotent(idempotencyKey, requestFingerprint("createTask", request), () ->
                created(service.create(request)));
    }

    /** GET one task. 200 or 404. */
    public ApiResponse getTask(int id) {
        return guard(() -> ok(TaskMapper.toMap(service.getById(id))));
    }

    /** GET a page of tasks, after filtering and sorting. 200 or 400. */
    public ApiResponse listTasks(TaskQuery query) {
        return guard(() -> {
            Page page = service.query(query);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("items", TaskMapper.toMapList(page.items()));
            body.put("page", page.page());
            body.put("pageSize", page.pageSize());
            body.put("total", page.total());
            return ok(body);
        });
    }

    /** GET tasks of one priority (LOW, MEDIUM or HIGH). 200 or 400. */
    public ApiResponse listByPriority(String level) {
        return guard(() -> {
            Priority priority = TaskRequestValidator.parsePriority(level);
            return ok(TaskMapper.toMapList(service.listByPriority(priority)));
        });
    }

    /** PUT: replaces a task's fields. 200, 400 or 404. */
    public ApiResponse updateTask(int id, TaskRequest request) {
        return guard(() -> ok(TaskMapper.toMap(service.update(id, request))));
    }

    /** DELETE a task and its subtasks. 200 or 404. */
    public ApiResponse deleteTask(int id) {
        return guard(() -> {
            service.delete(id);
            return ok(Map.of("deleted", id));
        });
    }

    /** POST: the language model turns plain English into one task. 201, 400, 422, 502 or 503. */
    public ApiResponse createTaskFromText(String text, String idempotencyKey) {
        return idempotent(idempotencyKey, fingerprint("createTaskFromText", text), () -> {
            if (text == null || text.isBlank()) {
                throw new ValidationException("text", "must not be empty");
            }
            TaskParser parser = parsers.get();
            ParsedTask parsed = parser.parse(text.trim(), DateHelper.today());
            return created(service.createFromParsed(parsed));
        });
    }

    /** POST: adds a subtask to a top-level task. 201, 400 or 404. */
    public ApiResponse createSubtask(int parentId, TaskRequest request) {
        return guard(() -> created(service.createSubtask(parentId, request)));
    }

    /** GET the subtasks of a task. 200 or 404. */
    public ApiResponse listSubtasks(int parentId) {
        return guard(() -> ok(TaskMapper.toMapList(service.listSubtasks(parentId))));
    }

    /** POST: the breakdown strategy splits a top-level task into subtasks, all or nothing. 201, 400, 404, 422, 502 or 503. */
    public ApiResponse breakDownTask(int id, String idempotencyKey) {
        return idempotent(idempotencyKey, fingerprint("breakDownTask", String.valueOf(id)), () -> {
            Task parent = service.getTopLevelTask(id);
            BreakdownStrategy strategy = breakdowns.get();
            List<Task> subtasks = service.createBreakdown(parent.getId(), strategy.breakDown(parent));
            return new ApiResponse(201, TaskMapper.toMapList(subtasks));
        });
    }

    /**
     * Idempotency: with a key, the first successful response is remembered. The same key and the same request
     * return it again without running the action. The same key with a different request is a 422.
     * Errors are not remembered, so the client can fix the input and retry with the same key.
     * The lock on the store makes the check, run and save one step, so two threads cannot both run the action.
     */
    private ApiResponse idempotent(String key, String fingerprint, Supplier<ApiResponse> action) {
        return guard(() -> {
            if (key == null) {
                return action.get();
            }
            synchronized (idempotency) {
                Optional<StoredResponse> seen = idempotency.find(key);
                if (seen.isPresent()) {
                    if (seen.get().fingerprint().equals(fingerprint)) {
                        return seen.get().response();
                    }
                    throw new ConflictException("Idempotency key was already used with a different request");
                }
                ApiResponse response = action.get();
                idempotency.save(key, fingerprint, response);
                return response;
            }
        });
    }

    /** Turns any exception into an error response. This is the only place errors are caught. */
    private static ApiResponse guard(Supplier<ApiResponse> action) {
        try {
            return action.get();
        } catch (ApiException e) {
            return ErrorResponseFactory.from(e);
        } catch (Exception e) {
            return ErrorResponseFactory.fromUnexpected(e);
        }
    }

    private static String requestFingerprint(String operation, TaskRequest r) {
        if (r == null) {
            return IdempotencyStore.fingerprint(operation, null, null, null, null, null);
        }
        return IdempotencyStore.fingerprint(operation, r.getTitle(), r.getDescription(),
                r.getCompleted(), r.getDueDate(), r.getPriority());
    }

    private static String fingerprint(String operation, String value) {
        return IdempotencyStore.fingerprint(operation, value);
    }

    private static ApiResponse ok(Object body) {
        return new ApiResponse(200, body);
    }

    private static ApiResponse created(Task task) {
        return new ApiResponse(201, TaskMapper.toMap(task));
    }
}
