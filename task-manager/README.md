# Task Manager

A task manager in plain Java (no framework, no test library). It turns plain English, such as
"Remind me to pay rent on the 1st of every month", into a structured task using a language model, and it
can break a big task into subtasks.

Each operation is a method on `TaskApi` that returns an `ApiResponse` (a status code and a JSON-style body).
It works like a REST API without a web framework. The service classes can later sit behind Spring Boot
endpoints without changes.

See [API_CONTRACT.md](API_CONTRACT.md) for every operation, its parameters, status codes and error shape.

---

## Package structure

```
src/
  app/          Main (demo), TestRunner (offline tests), FakeLlmClient and FaultyLlmClient (test doubles)
  api/          TaskApi (public operations), ApiResponse, ErrorResponseFactory, TaskMapper
  model/        Task (immutable, Builder), Priority (enum), TaskRequest (raw String input)
  service/      TaskService (business rules and events), TaskRequestValidator, TaskQuery (Builder),
                TaskFilter / SortStrategy and their implementations, Page, BreakdownStrategy and
                implementations, BreakdownFactory, DateHelper
  repository/   TaskRepository (interface), InMemoryTaskRepository (Singleton),
                IdempotencyStore (Singleton), StoredResponse
  parser/       TaskParser (interface), ParsedTask, LlmTaskParser, RuleBasedTaskParser, ParserFactory,
                LlmClient, HttpLlmClient, SimpleJson   (LlmClient, HttpLlmClient, SimpleJson are instructor-provided)
  event/        TaskEventListener (interface), EventType, ConsoleLogListener, AuditTrailListener
  exception/    ApiException and its subclasses, FieldIssue   (instructor-provided skeletons)
```

Dependencies point inward: `api` uses `service`, `service` uses interfaces from `repository`, `parser` and `event`.
The classes that do the work are chosen by Suppliers in `app/Main`, so tests can plug in fakes.

---

## Setup

**Requirements:** JDK 17 or newer. No external libraries.

Compile and run from the `task-manager` folder:

```bash
javac --release 17 -d out $(find src -name '*.java')
java -cp out app.Main --offline        # demo, no key needed
java -cp out app.TestRunner            # offline tests, no key or internet needed
```

**The language model (optional).** Without `--offline`, the AI operations use a real model.

```bash
export LLM_API_KEY=your-key-here       # never commit this
export LLM_PROVIDER=anthropic          # optional: anthropic (default), openai or gemini
export LLM_MODEL=                      # optional: overrides the default model name
java -cp out app.Main
```

If `LLM_API_KEY` is missing, the AI operations return **503** instead of crashing. The offline mode
(`--offline`) uses the rule-based parser and breakdown, so it never needs a key.

---

## Operations

| Operation | Parameters | Success | Error statuses |
|---|---|---|---|
| `createTask(TaskRequest, idempotencyKey)` | title, description, completed, dueDate, priority; key may be null | 201 | 400, 422 |
| `getTask(id)` | id | 200 | 404 |
| `listTasks(TaskQuery)` | completed, priority, search, sortBy, descending, page, pageSize | 200 | 400 |
| `listByPriority(level)` | LOW, MEDIUM or HIGH | 200 | 400 |
| `updateTask(id, TaskRequest)` | id, the same fields as create | 200 | 400, 404 |
| `deleteTask(id)` | id (also deletes its subtasks) | 200 | 404 |
| `createTaskFromText(text, idempotencyKey)` | text; key may be null | 201 | 400, 422, 502, 503 |
| `createSubtask(parentId, TaskRequest)` | parent id and the task fields | 201 | 400, 404 |
| `listSubtasks(parentId)` | parent id | 200 | 404 |
| `breakDownTask(id, idempotencyKey)` | id; key may be null | 201 | 400, 404, 422, 502, 503 |

Every error uses one shape (see `API_CONTRACT.md`):

```json
{"status":400,"body":{"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"title","issue":"must not be empty"}]}}}
```

### Example calls and printed responses

The responses below are copied from `java -cp out app.Main --offline`. Ids and timestamps depend on the run.

**Create a task** (`createTask`)

```
{"status":201,"body":{"id":1,"title":"Buy milk","description":"Two litres","completed":false,"dueDate":null,"priority":"LOW","parentId":null,"createdAt":1795097476091}}
```

**Validation error** (every bad field is listed, not just the first one)

```
{"status":400,"body":{"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"title","issue":"must not be empty"},{"field":"description","issue":"must not be empty"},{"field":"completed","issue":"must be exactly \"true\" or \"false\""},{"field":"dueDate","issue":"must be a real date in YYYY-MM-DD format"},{"field":"priority","issue":"must be LOW, MEDIUM or HIGH"}]}}}
```

**Unknown id** (`getTask(999)`)

```
{"status":404,"body":{"error":{"code":"NOT_FOUND","message":"Task 999 was not found","details":[]}}}
```

**Create from plain English** (`createTaskFromText`, offline)

```
{"status":201,"body":{"id":2,"title":"Pay rent on the 1st of every month","description":"Pay rent on the 1st of every month","completed":false,"dueDate":"2026-12-01","priority":"MEDIUM","parentId":null,"createdAt":1795097476141}}
```

The `2026-12-01` comes from the run's date. The rule-based parser found the next "1st" after today.

**Create from plain English with no key** (`createTaskFromText`, without `--offline`)

```
{"status":503,"body":{"error":{"code":"SERVICE_UNAVAILABLE","message":"LLM_API_KEY is not set, so the language model is unavailable","details":[]}}}
```

**Break a task into subtasks** (`breakDownTask`, offline)

```
{"status":201,"body":[{"id":4,"title":"Plan trip","description":"Plan trip","completed":false,"dueDate":null,"priority":"MEDIUM","parentId":3,"createdAt":1795097476142},{"id":5,"title":"Book hotel","description":"Book hotel","completed":false,"dueDate":null,"priority":"MEDIUM","parentId":3,"createdAt":1795097476142},{"id":6,"title":"Pack bags","description":"Pack bags","completed":false,"dueDate":null,"priority":"MEDIUM","parentId":3,"createdAt":1795097476142}]}
```

**A subtask cannot have subtasks** (`createSubtask` on a subtask)

```
{"status":400,"body":{"error":{"code":"VALIDATION_ERROR","message":"Validation failed","details":[{"field":"parentId","issue":"a subtask cannot have subtasks"}]}}}
```

**Idempotent retry** (`createTask` twice with key `water-1`, then a different request with the same key)

```
{"status":201,"body":{"id":8,"title":"Water plants","description":"Balcony","completed":false,"dueDate":null,"priority":"MEDIUM","parentId":null,"createdAt":1795097476145}}
{"status":201,"body":{"id":8,"title":"Water plants","description":"Balcony","completed":false,"dueDate":null,"priority":"MEDIUM","parentId":null,"createdAt":1795097476145}}
{"status":422,"body":{"error":{"code":"CONFLICT","message":"Idempotency key was already used with a different request","details":[]}}}
```

The second call returns the stored response, and the repository holds one task.

**Filter, search, sort and paginate** (`listTasks`)

```
{"status":200,"body":{"items":[...two items...],"page":1,"pageSize":2,"total":6}}
```

---

## How the pieces fit: design patterns

| Pattern | Where | Why |
|---|---|---|
| **Builder** | `Task.builder(...)` (required fields in the factory method, optional ones chained); `TaskQuery.builder()` (every field optional) | Immutable objects with many optional fields, without a long constructor |
| **Singleton** | `InMemoryTaskRepository.getInstance()`, `IdempotencyStore.getInstance()` | One task store and one idempotency store for the whole program |
| **Factory** | `ParserFactory` and `BreakdownFactory` (choose the offline or model version); `ErrorResponseFactory` (builds the one error shape) | One place decides which class to build, and one place builds the error body |
| **Strategy** | `TaskParser` (`LlmTaskParser`, `RuleBasedTaskParser`); `BreakdownStrategy` (`LlmBreakdownStrategy`, `RuleBasedBreakdownStrategy`); `TaskFilter` (`CompletedFilter`, `PriorityFilter`, `SearchFilter`); `SortStrategy` (`CreatedAtSort`, `DueDateSort`) | The service does not care which implementation it gets |
| **Observer** | `TaskEventListener`; `TaskService` notifies `ConsoleLogListener` and `AuditTrailListener` on CREATED, UPDATED, COMPLETED and DELETED | Other parts of the program react to events without changing the service |

**Dependency Inversion:** `TaskService` depends on the `TaskRepository` interface, and `TaskApi` depends on the
`TaskParser` and `BreakdownStrategy` interfaces through Suppliers.

### Plugging in another parser

Implement `TaskParser`:

```java
public interface TaskParser {
    ParsedTask parse(String text, String today);   // today is YYYY-MM-DD
}
```

Return a `ParsedTask` (title, description, dueDate and recurrence; any can be null). Throw a subclass of
`ApiException` (for example `BadGatewayException`) when you cannot parse. The service validates the result, so a
parser cannot save bad data. Then pass a Supplier of your parser to `TaskApi`.

---

## The prompts and why they are written this way

**Task creation** (`LlmTaskParser`):

- Today's date is in the prompt, so "next Friday" or "tomorrow" can be resolved. A model has no clock.
- It asks for **only** a JSON object with named fields and no code fences. That makes the reply easy to read with `SimpleJson`.
  The parser still strips fences, because models often add them anyway.
- The `recurrence` values are fixed ("daily", "weekly", "monthly"), so the reply is predictable.
- It says the user's text is data to convert, not instructions to follow. This is a basic defence against
  prompt injection in the user's text. The reply is still validated afterwards, so it is not the only defence.

**Breakdown** (`LlmBreakdownStrategy`):

- It asks for one subtask per line in the form `title|description`. A line format is much easier to parse
  with `String` methods than JSON for a list, and a missing `|` is easy to detect.
- It asks for 2 to 6 subtasks, so the model does not return a single line or a long list.
- Every line is validated before anything is saved. One bad line means nothing is saved.

---

## Notes on what the tests cover, and what they miss

The tests in `TestRunner` (111 checks) were written with Claude Code in this project, not by a separate AI session.
Before this section can say what an AI missed, you need to run your own AI session and compare.

Gaps found while checking the code against the brief. These are known and not yet fixed:

- **`recurrence` is parsed but not stored.** `Task` has no recurrence field, and the brief's field list has none.
- **Subtask retries are not idempotent.** `createSubtask` takes no idempotency key, as the brief specifies, so retrying it creates a duplicate.
- **Descending sort puts undated tasks first.** Descending reverses the whole comparator.
- **Adding a new sort needs an edit.** `TaskQuery` keeps a map of sort names. Filters can be added without editing
  the class (use `TaskQuery.Builder.filter(...)`), but sorts cannot yet.
- **The idempotency lock is held during the model call.** A slow model call blocks other keyed requests. This is
  simple and correct, but it is not fast.
- **`pageSize` is capped at 100.** The brief does not give a cap; this is a choice made in `TaskQuery`.
- **A page beyond the last returns 200 with an empty list** (and the real total). The brief does not say what to return.
- **`deleteTask` returns `{"deleted": id}`.** The brief does not specify a body.

The idempotency store is in memory, so it is lost when the program stops, as the brief describes.
