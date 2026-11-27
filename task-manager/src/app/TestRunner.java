package app;

import api.ApiResponse;
import api.TaskApi;
import event.AuditTrailListener;
import event.EventType;
import model.Task;
import model.TaskRequest;
import parser.ParsedTask;
import parser.ParserFactory;
import parser.RuleBasedTaskParser;
import parser.TaskParser;
import repository.IdempotencyStore;
import repository.InMemoryTaskRepository;
import service.BreakdownFactory;
import service.BreakdownStrategy;
import service.DateHelper;
import service.TaskQuery;
import service.TaskService;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Offline tests. Every check calls the public TaskApi methods and compares the result.
 * Needs no key and no internet: the AI parts use FakeLlmClient and FaultyLlmClient.
 * Each section starts from empty stores (freshApi), because the repository and store are Singletons.
 */
public class TestRunner {

    private static final String GOOD_PARSE =
            "{\"title\":\"Pay rent\",\"description\":\"Monthly rent\",\"dueDate\":\"2026-12-01\",\"recurrence\":\"monthly\"}";

    private static int passed = 0;
    private static int failed = 0;
    private static TaskService service;

    public static void main(String[] args) {
        crudChecks();
        validationChecks();
        textCreationChecks();
        subtaskChecks();
        idempotencyChecks();
        queryChecks();
        eventChecks();
        unexpectedErrorCheck();

        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---- sections ----

    private static void crudChecks() {
        TaskApi api = freshApi();
        ApiResponse created = api.createTask(req("Buy milk", "2 litres", "false", null, "LOW"), null);
        check("create returns 201", 201, created.getStatus());
        check("create keeps the priority", true, has(created, "\"priority\":\"LOW\""));
        int id = idOf(created);

        check("get existing returns 200", 200, api.getTask(id).getStatus());
        check("get unknown returns 404", 404, api.getTask(999).getStatus());
        check("404 uses the NOT_FOUND code", true, has(api.getTask(999), "\"code\":\"NOT_FOUND\""));
        check("update returns 200", 200, api.updateTask(id, req("Buy milk", "2 litres", "true", null, "LOW")).getStatus());
        check("update stores completed", true, has(api.getTask(id), "\"completed\":true"));
        check("update unknown returns 404", 404, api.updateTask(999, req("x", "x", "false", null, null)).getStatus());
        check("delete returns 200", 200, api.deleteTask(id).getStatus());
        check("deleted task is 404 afterwards", 404, api.getTask(id).getStatus());
        check("missing priority defaults to MEDIUM", true,
                has(api.createTask(req("Default", "d", "false", null, null), null), "\"priority\":\"MEDIUM\""));
    }

    private static void validationChecks() {
        TaskApi api = freshApi();
        check("blank title is 400", 400, api.createTask(req("   ", "d", "false", null, null), null).getStatus());
        check("null title is 400, not a crash", 400, api.createTask(req(null, "d", "false", null, null), null).getStatus());
        check("null request is 400, not a crash", 400, api.createTask(null, null).getStatus());
        check("blank description is 400", 400, api.createTask(req("t", " ", "false", null, null), null).getStatus());
        check("completed must be true or false", 400, api.createTask(req("t", "d", "yes", null, null), null).getStatus());
        check("null completed is 400", 400, api.createTask(req("t", "d", null, null, null), null).getStatus());
        check("2026-02-30 is rejected", 400, api.createTask(req("t", "d", "false", "2026-02-30", null), null).getStatus());
        check("2026-02-29 is rejected (not a leap year)", 400,
                api.createTask(req("t", "d", "false", "2026-02-29", null), null).getStatus());
        check("2028-02-29 is accepted (leap year)", 201,
                api.createTask(req("t", "d", "false", "2028-02-29", null), null).getStatus());
        check("2000-02-29 is accepted (divisible by 400)", 201,
                api.createTask(req("t", "d", "false", "2000-02-29", null), null).getStatus());
        check("1900-02-29 is rejected (divisible by 100, not 400)", 400,
                api.createTask(req("t", "d", "false", "1900-02-29", null), null).getStatus());
        check("priority URGENT is rejected", 400, api.createTask(req("t", "d", "false", null, "URGENT"), null).getStatus());
        check("priority is case-sensitive", 400, api.createTask(req("t", "d", "false", null, "high"), null).getStatus());

        ApiResponse two = api.createTask(req("", "", "false", null, null), null);
        check("two bad fields give two details", true,
                has(two, "\"field\":\"title\"") && has(two, "\"field\":\"description\""));
        check("validation error uses the VALIDATION_ERROR code", true, has(two, "\"code\":\"VALIDATION_ERROR\""));
        check("validation error message is a string", true, has(two, "\"message\":\"Validation failed\""));
    }

    private static void textCreationChecks() {
        TaskApi offline = freshApi();
        String tomorrow = LocalDate.parse(DateHelper.today()).plusDays(1).toString();
        ApiResponse t = offline.createTaskFromText("Call mom tomorrow", null);
        check("rule-based text creates 201", 201, t.getStatus());
        check("rule-based resolves 'tomorrow'", true, has(t, "\"dueDate\":\"" + tomorrow + "\""));
        check("empty text is 400", 400, offline.createTaskFromText("   ", null).getStatus());

        RuleBasedTaskParser rule = new RuleBasedTaskParser();
        ParsedTask p = rule.parse("Remind me to pay rent on the 1st of every month", "2026-11-19");
        check("rule parser strips 'remind me to'", "Pay rent on the 1st of every month", p.getTitle());
        check("rule parser finds the next 1st", "2026-12-01", p.getDueDate());
        check("rule parser finds monthly recurrence", "monthly", p.getRecurrence());
        check("a 1st that is today stays today", "2026-12-01", rule.parse("pay rent on the 1st", "2026-12-01").getDueDate());
        check("'21st' is not the 1st", null, rule.parse("pay the 21st bill", "2026-11-19").getDueDate());

        check("good model reply creates 201", 201,
                freshApi(ParserFactory.withClient(new FakeLlmClient(GOOD_PARSE)), BreakdownFactory.ruleBased())
                        .createTaskFromText("rent", null).getStatus());
        FakeLlmClient fake = new FakeLlmClient(GOOD_PARSE);
        freshApi(ParserFactory.withClient(fake), BreakdownFactory.ruleBased()).createTaskFromText("rent", null);
        check("the model is called once", 1, fake.getCalls());

        TaskApi fenced = freshApi(ParserFactory.withClient(new FakeLlmClient("```json\n" + GOOD_PARSE + "\n```")),
                BreakdownFactory.ruleBased());
        check("reply wrapped in code fences still parses", 201, fenced.createTaskFromText("rent", null).getStatus());

        TaskApi extra = freshApi(ParserFactory.withClient(new FakeLlmClient(
                "{\"title\":\"Pay rent\",\"description\":\"x\",\"dueDate\":null,\"recurrence\":null,\"priority\":\"HIGH\"}")),
                BreakdownFactory.ruleBased());
        check("extra keys from the model are ignored", 201, extra.createTaskFromText("rent", null).getStatus());

        expectBadModelOutput("empty title from model is 502", "{\"title\":\"  \",\"description\":\"x\",\"dueDate\":null,\"recurrence\":null}");
        expectBadModelOutput("impossible date from model is 502", "{\"title\":\"Pay\",\"description\":\"x\",\"dueDate\":\"2026-02-30\",\"recurrence\":null}");
        expectBadModelOutput("malformed reply is 502", "Sure! Here is your task: pay rent.");
        expectBadModelOutput("empty reply is 502", "");

        TaskApi timeout = freshApi(ParserFactory.withClient(FaultyLlmClient.timingOut()), BreakdownFactory.ruleBased());
        check("timed-out model call is 502", 502, timeout.createTaskFromText("rent", null).getStatus());
        check("timed-out model call saves nothing", 0, countTasks());

        if (System.getenv("LLM_API_KEY") == null) {
            TaskApi noKey = freshApi(ParserFactory.fromEnvironment(), BreakdownFactory.ruleBased());
            ApiResponse r = noKey.createTaskFromText("rent", null);
            check("missing LLM_API_KEY is 503, not a crash", 503, r.getStatus());
            check("missing key uses the SERVICE_UNAVAILABLE code", true, has(r, "\"code\":\"SERVICE_UNAVAILABLE\""));
        } else {
            System.out.println("SKIP  missing LLM_API_KEY check (LLM_API_KEY is set in this shell)");
        }
    }

    private static void subtaskChecks() {
        TaskApi api = freshApi();
        int parent = idOf(api.createTask(req("Trip", "Summer", "false", null, "HIGH"), null));
        ApiResponse sub = api.createSubtask(parent, req("Pack bags", "d", "false", null, null));
        check("createSubtask returns 201", 201, sub.getStatus());
        check("listSubtasks shows the subtask", true, has(api.listSubtasks(parent), "Pack bags"));
        check("subtask of a missing parent is 404", 404, api.createSubtask(999, req("x", "d", "false", null, null)).getStatus());
        check("subtask of a subtask is 400", 400,
                api.createSubtask(idOf(sub), req("Deeper", "d", "false", null, null)).getStatus());
        check("breakdown of a subtask is 400", 400, api.breakDownTask(idOf(sub), null).getStatus());
        check("breakdown of a missing task is 404", 404, api.breakDownTask(999, null).getStatus());

        int planned = idOf(api.createTask(req("Plan trip and book hotel, pack bags", "d", "false", null, null), null));
        check("rule-based breakdown returns 201", 201, api.breakDownTask(planned, null).getStatus());
        check("rule-based breakdown makes three subtasks", 3, countSubtasks(planned));
        check("rule-based breakdown names each piece", true, has(api.listSubtasks(planned), "Book hotel"));

        int llmParent = idOf(api.createTask(req("Launch party", "Friday", "false", null, null), null));
        TaskApi bad = freshApi(ParserFactory.ruleBased(),
                BreakdownFactory.withClient(new FakeLlmClient("Book venue|Downtown\nthis line has no separator")));
        int badParent = idOf(bad.createTask(req("Launch party", "Friday", "false", null, null), null));
        check("one malformed model line gives 502", 502, bad.breakDownTask(badParent, null).getStatus());
        check("a failed breakdown saves none of the subtasks", 0, countSubtasks(badParent));

        TaskApi emptyTitle = freshApi(ParserFactory.ruleBased(),
                BreakdownFactory.withClient(new FakeLlmClient("Book venue|Downtown\n|no title here")));
        int emptyParent = idOf(emptyTitle.createTask(req("Launch party", "Friday", "false", null, null), null));
        check("a subtask with an empty title gives 502", 502, emptyTitle.breakDownTask(emptyParent, null).getStatus());
        check("nothing is saved when one subtask is invalid", 0, countSubtasks(emptyParent));

        TaskApi good = freshApi(ParserFactory.ruleBased(),
                BreakdownFactory.withClient(new FakeLlmClient("Book venue|Downtown\nSend invites|Use the group chat")));
        int goodParent = idOf(good.createTask(req("Launch party", "Friday", "false", null, null), null));
        check("good model breakdown returns 201", 201, good.breakDownTask(goodParent, null).getStatus());
        check("good model breakdown saves two subtasks", 2, countSubtasks(goodParent));

        TaskApi timeout = freshApi(ParserFactory.ruleBased(), BreakdownFactory.withClient(FaultyLlmClient.timingOut()));
        int timeoutParent = idOf(timeout.createTask(req("Launch party", "Friday", "false", null, null), null));
        check("timed-out breakdown is 502", 502, timeout.breakDownTask(timeoutParent, null).getStatus());

        TaskApi cascade = freshApi();
        int doomed = idOf(cascade.createTask(req("Doomed", "d", "false", null, null), null));
        cascade.createSubtask(doomed, req("Child one", "d", "false", null, null));
        cascade.createSubtask(doomed, req("Child two", "d", "false", null, null));
        check("before delete there are 3 tasks", 3, countTasks());
        check("delete parent returns 200", 200, cascade.deleteTask(doomed).getStatus());
        check("delete parent removes its subtasks", 0, countTasks());
    }

    private static void idempotencyChecks() {
        TaskApi api = freshApi();
        ApiResponse first = api.createTask(req("Pay rent", "Monthly", "false", "2026-12-01", "HIGH"), "rent-1");
        ApiResponse second = api.createTask(req("Pay rent", "Monthly", "false", "2026-12-01", "HIGH"), "rent-1");
        check("same key and request return the same response", first.toJson(), second.toJson());
        check("same key creates only one task", 1, countTasks());

        ApiResponse reused = api.createTask(req("Other", "x", "false", null, null), "rent-1");
        check("same key with a different request is 422", 422, reused.getStatus());
        check("422 uses the CONFLICT code", true, has(reused, "\"code\":\"CONFLICT\""));
        check("the 422 creates nothing", 1, countTasks());

        check("no key means no idempotency: two tasks", 2, createTwiceWithoutKey());

        TaskApi withBadReply = freshApi(ParserFactory.withClient(new FaultyLlmClient("{\"title\":\"\",\"description\":\"x\"}")),
                BreakdownFactory.ruleBased());
        check("bad model output with a key is 502", 502, withBadReply.createTaskFromText("rent", "t-1").getStatus());
        TaskApi withGoodReply = new TaskApi(service, ParserFactory.withClient(new FakeLlmClient(GOOD_PARSE)),
                BreakdownFactory.ruleBased(), IdempotencyStore.getInstance());
        check("a failure is not remembered: the same key can succeed later", 201,
                withGoodReply.createTaskFromText("rent", "t-1").getStatus());

        FakeLlmClient counter = new FakeLlmClient(GOOD_PARSE);
        TaskApi counted = freshApi(ParserFactory.withClient(counter), BreakdownFactory.ruleBased());
        counted.createTaskFromText("rent", "t-2");
        counted.createTaskFromText("rent", "t-2");
        check("a replayed text request never calls the model again", 1, counter.getCalls());
        check("a replayed text request creates one task", 1, countTasks());

        TaskApi breakdownApi = freshApi();
        int parent = idOf(breakdownApi.createTask(req("Pack bags and book taxi", "d", "false", null, null), null));
        breakdownApi.breakDownTask(parent, "bd-1");
        breakdownApi.breakDownTask(parent, "bd-1");
        check("a replayed breakdown creates its subtasks once", 2, countSubtasks(parent));

        check("the fingerprint keeps | inside fields apart", false,
                IdempotencyStore.fingerprint("x", "a|b", "c").equals(IdempotencyStore.fingerprint("x", "a", "b|c")));

        TaskApi race = freshApi();
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            threads.add(new Thread(() -> race.createTask(req("Race", "d", "false", null, null), "race-1")));
        }
        for (Thread thread : threads) {
            thread.start();
        }
        for (Thread thread : threads) {
            joinQuietly(thread);
        }
        check("8 concurrent requests with one key create one task", 1, countTasks());
    }

    private static void queryChecks() {
        TaskApi api = freshApi();
        api.createTask(req("Pay rent", "Monthly rent", "false", "2026-12-01", "HIGH"), null);
        api.createTask(req("Buy milk", "Two litres", "true", null, "LOW"), null);
        api.createTask(req("Call mom", "Sunday call", "false", "2026-11-25", "MEDIUM"), null);

        check("completed(true) returns only the completed task", true,
                has(api.listTasks(TaskQuery.builder().completed(true).build()), "\"total\":1")
                        && has(api.listTasks(TaskQuery.builder().completed(true).build()), "Buy milk"));
        check("search ignores case", true, has(api.listTasks(TaskQuery.builder().search("RENT").build()), "\"total\":1"));
        check("search also matches the description", true,
                has(api.listTasks(TaskQuery.builder().search("sunday").build()), "Call mom"));
        check("priority filter", true, has(api.listTasks(TaskQuery.builder().priority(model.Priority.HIGH).build()), "Pay rent"));

        String ascending = api.listTasks(TaskQuery.builder().sortBy("dueDate").build()).toJson();
        check("dueDate ascending puts the earliest date first", true,
                ascending.indexOf("Call mom") < ascending.indexOf("Pay rent"));
        check("undated tasks go last when ascending", true,
                ascending.indexOf("Pay rent") < ascending.indexOf("Buy milk"));
        String descending = api.listTasks(TaskQuery.builder().sortBy("dueDate").descending(true).build()).toJson();
        check("descending reverses the whole order (undated first)", true,
                descending.indexOf("Buy milk") < descending.indexOf("Pay rent")
                        && descending.indexOf("Pay rent") < descending.indexOf("Call mom"));

        check("page 1 of size 2 has two items", 2,
                countOccurrences(api.listTasks(TaskQuery.builder().pageSize(2).page(1).build()).toJson(), "\"title\":"));
        check("page 2 of size 2 has the last item", 1,
                countOccurrences(api.listTasks(TaskQuery.builder().pageSize(2).page(2).build()).toJson(), "\"title\":"));
        ApiResponse beyond = api.listTasks(TaskQuery.builder().page(99).build());
        check("a page beyond the last is 200", 200, beyond.getStatus());
        check("a page beyond the last is empty, with the real total", true,
                has(beyond, "\"items\":[]") && has(beyond, "\"total\":3"));
        check("a huge page number does not overflow", 200,
                api.listTasks(TaskQuery.builder().page(Integer.MAX_VALUE).pageSize(100).build()).getStatus());
        check("page 0 is 400", 400, api.listTasks(TaskQuery.builder().page(0).build()).getStatus());
        check("pageSize 101 is 400", 400, api.listTasks(TaskQuery.builder().pageSize(101).build()).getStatus());
        check("unknown sortBy is 400", 400, api.listTasks(TaskQuery.builder().sortBy("title").build()).getStatus());
        check("bad query uses the VALIDATION_ERROR code", true,
                has(api.listTasks(TaskQuery.builder().page(0).build()), "\"code\":\"VALIDATION_ERROR\""));

        check("filter, search and sort work together", true,
                has(api.listTasks(TaskQuery.builder().completed(false).search("call").sortBy("dueDate").build()), "Call mom")
                        && has(api.listTasks(TaskQuery.builder().completed(false).search("call").build()), "\"total\":1"));
        check("a custom filter can be added without changing TaskQuery", true,
                has(api.listTasks(TaskQuery.builder().filter(t -> t.getTitle().startsWith("P")).build()), "\"total\":1"));

        check("listByPriority returns matching tasks", true,
                has(api.listByPriority("HIGH"), "Pay rent") && !has(api.listByPriority("HIGH"), "Buy milk"));
        check("listByPriority with a bad level is 400", 400, api.listByPriority("URGENT").getStatus());
    }

    private static void eventChecks() {
        TaskApi api = freshApi();
        AuditTrailListener audit = new AuditTrailListener();
        service.addListener(audit);

        int trip = idOf(api.createTask(req("Trip", "d", "false", null, null), null));
        check("create fires CREATED", 1, audit.countOf(EventType.CREATED));
        api.updateTask(trip, req("Trip", "d", "false", null, null));
        check("update that does not complete fires UPDATED", 1, audit.countOf(EventType.UPDATED));
        check("no COMPLETED before completing", 0, audit.countOf(EventType.COMPLETED));
        api.updateTask(trip, req("Trip", "d", "true", null, null));
        check("completing fires COMPLETED once", 1, audit.countOf(EventType.COMPLETED));
        api.updateTask(trip, req("Trip", "d", "true", null, null));
        check("updating an already completed task does not fire COMPLETED again", 1,
                audit.countOf(EventType.COMPLETED));

        api.createSubtask(trip, req("a", "a", "false", null, null));
        api.createSubtask(trip, req("b", "b", "false", null, null));
        api.deleteTask(trip);
        check("cascade delete fires DELETED once per task", 3, audit.countOf(EventType.DELETED));

        AuditTrailListener quiet = new AuditTrailListener();
        service.addListener(quiet);
        api.createTask(req("Heard", "d", "false", null, null), null);
        check("an attached listener receives events", 1, quiet.countOf(EventType.CREATED));
        service.removeListener(quiet);
        api.createTask(req("Not heard", "d", "false", null, null), null);
        check("a removed listener receives nothing more", 1, quiet.countOf(EventType.CREATED));

        boolean rejected;
        try {
            service.addListener(null);
            rejected = false;
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        check("a null listener is rejected", true, rejected);
    }

    private static void unexpectedErrorCheck() {
        TaskApi broken = freshApi(() -> {
            throw new IllegalStateException("secret internal detail");
        }, BreakdownFactory.ruleBased());
        ApiResponse r = broken.createTaskFromText("rent", null);
        check("an unexpected failure is 500", 500, r.getStatus());
        check("an unexpected failure uses the INTERNAL_ERROR code", true, has(r, "\"code\":\"INTERNAL_ERROR\""));
        check("internal details are not sent to the client", false, has(r, "secret internal detail"));
    }

    // ---- helpers ----

    /** Clears both Singletons and builds a fresh API around a new service. */
    private static TaskApi freshApi() {
        return freshApi(ParserFactory.ruleBased(), BreakdownFactory.ruleBased());
    }

    private static TaskApi freshApi(Supplier<TaskParser> parsers, Supplier<BreakdownStrategy> breakdowns) {
        InMemoryTaskRepository.getInstance().clear();
        IdempotencyStore.getInstance().clear();
        service = new TaskService(InMemoryTaskRepository.getInstance());
        return new TaskApi(service, parsers, breakdowns, IdempotencyStore.getInstance());
    }

    private static void expectBadModelOutput(String name, String reply) {
        TaskApi api = freshApi(ParserFactory.withClient(new FakeLlmClient(reply)), BreakdownFactory.ruleBased());
        ApiResponse r = api.createTaskFromText("rent", null);
        check(name, true, r.getStatus() == 502 && countTasks() == 0);
    }

    private static int createTwiceWithoutKey() {
        TaskApi api = freshApi();
        api.createTask(req("Same", "d", "false", null, null), null);
        api.createTask(req("Same", "d", "false", null, null), null);
        return countTasks();
    }

    private static void joinQuietly(Thread thread) {
        try {
            thread.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static TaskRequest req(String title, String description, String completed, String dueDate, String priority) {
        return new TaskRequest(title, description, completed, dueDate, priority);
    }

    private static int idOf(ApiResponse response) {
        return (Integer) ((Map<?, ?>) response.getBody()).get("id");
    }

    private static boolean has(ApiResponse response, String fragment) {
        return response.toJson().contains(fragment);
    }

    private static int countTasks() {
        return InMemoryTaskRepository.getInstance().findAll().size();
    }

    private static int countSubtasks(int parentId) {
        int count = 0;
        for (Task task : InMemoryTaskRepository.getInstance().findAll()) {
            if (task.getParentId() != null && task.getParentId() == parentId) {
                count++;
            }
        }
        return count;
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = text.indexOf(fragment);
        while (index >= 0) {
            count++;
            index = text.indexOf(fragment, index + fragment.length());
        }
        return count;
    }

    /** call -> compare -> print. 'expected' and 'actual' can be any type; equals() decides. */
    static void check(String name, Object expected, Object actual) {
        if (Objects.equals(expected, actual)) {
            passed++;
            System.out.println("PASS  " + name);
        } else {
            failed++;
            System.out.println("FAIL  " + name + "  (expected: " + expected + ", actual: " + actual + ")");
        }
    }
}
