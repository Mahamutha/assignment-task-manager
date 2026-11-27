package app;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.ConsoleLogListener;
import event.EventType;
import event.TaskEventListener;
import model.Task;
import model.TaskRequest;
import parser.ParserFactory;
import repository.IdempotencyStore;
import repository.InMemoryTaskRepository;
import service.BreakdownFactory;
import service.TaskQuery;
import service.TaskService;

import java.util.Arrays;

/**
 * Demo. Run with "--offline" to use the rule-based parser and breakdown (no key needed).
 * Without it, the AI operations use LLM_API_KEY, and return 503 if the key is not set.
 */
public class Main {

    public static void main(String[] args) {
        System.out.println("Task Manager started");
        boolean offline = Arrays.asList(args).contains("--offline");

        InMemoryTaskRepository repository = InMemoryTaskRepository.getInstance();
        TaskService service = new TaskService(repository);
        TaskEventListener console = new ConsoleLogListener();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(console);
        service.addListener(audit);
        TaskApi api = new TaskApi(service, ParserFactory.choose(offline),
                BreakdownFactory.choose(offline), IdempotencyStore.getInstance());

        section("1. Create a task");
        print(api.createTask(new TaskRequest("Buy milk", "Two litres", "false", null, "LOW"), null));

        section("2. Validation error (every bad field is listed)");
        print(api.createTask(new TaskRequest("   ", "", "yes", "2026-02-30", "URGENT"), null));

        section("3. Unknown id");
        print(api.getTask(999));

        section("4. Create from plain English");
        print(api.createTaskFromText("Remind me to pay rent on the 1st of every month", null));

        section("5. Break a task into subtasks");
        ApiResponse trip = api.createTask(new TaskRequest("Plan trip and book hotel, pack bags",
                "Summer holiday", "false", null, "HIGH"), null);
        int tripId = idOf(trip);
        print(api.breakDownTask(tripId, null));
        print(api.listSubtasks(tripId));

        section("6. A subtask cannot have subtasks");
        int packId = idOf(api.createSubtask(tripId, new TaskRequest("Pack bags", "Suitcase", "false", null, null)));
        print(api.createSubtask(packId, new TaskRequest("Deeper", "Not allowed", "false", null, null)));

        section("7. Idempotent retry: same key twice, one task");
        print(api.createTask(new TaskRequest("Water plants", "Balcony", "false", null, null), "water-1"));
        print(api.createTask(new TaskRequest("Water plants", "Balcony", "false", null, null), "water-1"));
        print(api.createTask(new TaskRequest("Water plants", "Different", "false", null, null), "water-1"));
        printRepository(repository);

        section("8. Filter, search, sort and paginate in one call");
        print(api.listTasks(TaskQuery.builder().completed(false).search("p").sortBy("dueDate")
                .pageSize(2).page(1).build()));

        section("9. Update a task (completing it fires COMPLETED)");
        print(api.updateTask(1, new TaskRequest("Buy milk", "Two litres", "true", null, "LOW")));

        section("10. Delete a parent: its subtasks go too");
        System.out.println("Before:");
        printRepository(repository);
        print(api.deleteTask(tripId));
        System.out.println("After:");
        printRepository(repository);

        section("11. Remove a listener: it stops receiving events");
        System.out.println("CREATED count before removing console listener: " + audit.countOf(EventType.CREATED));
        service.removeListener(console);
        print(api.createTask(new TaskRequest("Silent task", "No console line expected", "false", null, null), null));
        System.out.println("CREATED count after: " + audit.countOf(EventType.CREATED));
    }

    private static int idOf(ApiResponse response) {
        return (Integer) ((java.util.Map<?, ?>) response.getBody()).get("id");
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("== " + title);
    }

    private static void print(ApiResponse response) {
        System.out.println(response.toJson());
    }

    private static void printRepository(InMemoryTaskRepository repository) {
        for (Task task : repository.findAll()) {
            System.out.println("  #" + task.getId() + " \"" + task.getTitle() + "\" parentId=" + task.getParentId()
                    + " completed=" + task.isCompleted());
        }
    }
}
