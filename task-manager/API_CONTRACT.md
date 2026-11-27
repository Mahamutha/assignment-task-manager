# API Contract: Task Manager

Written by hand. Every operation is a method on `TaskApi` in package `api`. Each method returns an `ApiResponse`
(a numeric status and a JSON-style body) and never throws.

If the service is later exposed over HTTP, this file is the starting point for the OpenAPI document.

---

## Conventions

- Every `TaskApi` method returns an `ApiResponse`: a numeric **status** and a JSON-style **body**.
- Success bodies are a task object, a list of task objects, a page object, or a small confirmation object.
- Every failure body uses the single error shape in [Errors](#errors). `code` and `message` are always strings.
- `idempotencyKey` is optional (may be `null`). See each operation for how it behaves.
- Dates are `YYYY-MM-DD`. Priorities are `LOW`, `MEDIUM` or `HIGH`. `completed` is the string `"true"` or `"false"`.

### Task object (success body)

```json
{ "id": 1, "title": "Pay rent", "description": "Monthly rent", "completed": false,
  "dueDate": "2026-12-01", "priority": "HIGH", "parentId": null, "createdAt": 1788000000000 }
```

`parentId` is `null` for a top-level task, or the parent's id for a subtask.

---

## Operations

### createTask

| | |
|---|---|
| **Java method** | `ApiResponse createTask(TaskRequest request, String idempotencyKey)` |
| **Purpose** | Create one task from structured input |
| **Success** | `201`: the created task |
| **Errors** | `400` VALIDATION_ERROR · `422` CONFLICT (key reused with a different request) · `500` INTERNAL_ERROR |

**Parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `title` | String | yes | not empty or blank |
| `description` | String | yes | not empty or blank |
| `completed` | String | yes | exactly `"true"` or `"false"` |
| `dueDate` | String | no | a real calendar date, `YYYY-MM-DD` (`2026-02-30` is rejected). Blank means no due date |
| `priority` | String | no | `LOW`, `MEDIUM` or `HIGH`; defaults to `MEDIUM`. Case-sensitive |
| `idempotencyKey` | String | no | same key and same request returns the original response; nothing new is created |

**Example request**

```
title = "Pay rent"   description = "Monthly rent"   completed = "false"
dueDate = "2026-12-01"   priority = "HIGH"   idempotencyKey = "rent-001"
```

**Example success response**

```json
{
  "status": 201,
  "body": {
    "id": 1, "title": "Pay rent", "description": "Monthly rent", "completed": false,
    "dueDate": "2026-12-01", "priority": "HIGH", "parentId": null, "createdAt": 1788000000000
  }
}
```

**Example error response** (`title = ""`)

```json
{
  "status": 400,
  "body": {
    "error": {
      "code": "VALIDATION_ERROR",
      "message": "Validation failed",
      "details": [{ "field": "title", "issue": "must not be empty" }]
    }
  }
}
```

---

### getTask

| | |
|---|---|
| **Java method** | `ApiResponse getTask(int id)` |
| **Purpose** | Read one task |
| **Success** | `200`: the task |
| **Errors** | `404` NOT_FOUND · `500` INTERNAL_ERROR |

**Parameters:** `id` (int), the task id.

**Example request:** `getTask(1)`

**Example success response**

```json
{ "status": 200, "body": { "id": 1, "title": "Pay rent", "description": "Monthly rent", "completed": false,
  "dueDate": "2026-12-01", "priority": "HIGH", "parentId": null, "createdAt": 1788000000000 } }
```

**Example error response** (`getTask(999)`)

```json
{ "status": 404, "body": { "error": { "code": "NOT_FOUND", "message": "Task 999 was not found", "details": [] } } }
```

---

### listTasks

| | |
|---|---|
| **Java method** | `ApiResponse listTasks(TaskQuery query)` |
| **Purpose** | One page of tasks, after filtering, sorting and paging |
| **Success** | `200`: a page object |
| **Errors** | `400` VALIDATION_ERROR · `500` INTERNAL_ERROR |

**Parameters** (all optional, set through `TaskQuery.builder()`)

| Name | Type | Default | Rules |
|---|---|---|---|
| `completed` | boolean | no filter | only completed (`true`) or only open (`false`) tasks |
| `priority` | Priority | no filter | only tasks with this priority |
| `search` | String | no filter | case-insensitive match on title or description; blank is ignored |
| `sortBy` | String | `createdAt` | `createdAt` or `dueDate` |
| `descending` | boolean | `false` | reverses the order. Undated tasks come first when descending |
| `page` | int | `1` | 1 or more; page 1 is the first page |
| `pageSize` | int | `10` | 1 to 100 |

Filters are combined with AND. Sorting and paging happen after filtering.

**Success body**

```json
{ "items": [ { "id": 1, "...": "..." } ], "page": 1, "pageSize": 10, "total": 3 }
```

`total` is the number of matching tasks across all pages. A page beyond the last returns `items: []` with the real `total`.

**Example error response** (`page = 0`)

```json
{ "status": 400, "body": { "error": { "code": "VALIDATION_ERROR", "message": "Validation failed",
  "details": [{ "field": "page", "issue": "must be 1 or more" }] } } }
```

---

### listByPriority

| | |
|---|---|
| **Java method** | `ApiResponse listByPriority(String level)` |
| **Purpose** | All tasks with one priority (not paged) |
| **Success** | `200`: a list of task objects |
| **Errors** | `400` VALIDATION_ERROR (level is not `LOW`, `MEDIUM` or `HIGH`) · `500` INTERNAL_ERROR |

**Parameters:** `level` (String): `LOW`, `MEDIUM` or `HIGH`.

**Example error response** (`level = "URGENT"`)

```json
{ "status": 400, "body": { "error": { "code": "VALIDATION_ERROR", "message": "Validation failed",
  "details": [{ "field": "priority", "issue": "must be LOW, MEDIUM or HIGH" }] } } }
```

---

### updateTask

| | |
|---|---|
| **Java method** | `ApiResponse updateTask(int id, TaskRequest request)` |
| **Purpose** | Replace a task's fields. Keeps its id, parent and creation time |
| **Success** | `200`: the updated task |
| **Errors** | `400` VALIDATION_ERROR · `404` NOT_FOUND · `500` INTERNAL_ERROR |

**Parameters:** `id`, and the same fields and rules as `createTask` (without the key).

**Events:** `UPDATED` on every update. `COMPLETED` only when `completed` changes from `false` to `true`.

**Example error response** (`updateTask(999, ...)`)

```json
{ "status": 404, "body": { "error": { "code": "NOT_FOUND", "message": "Task 999 was not found", "details": [] } } }
```

---

### deleteTask

| | |
|---|---|
| **Java method** | `ApiResponse deleteTask(int id)` |
| **Purpose** | Delete a task and all of its subtasks |
| **Success** | `200`: confirmation |
| **Errors** | `404` NOT_FOUND · `500` INTERNAL_ERROR |

**Parameters:** `id`.

**Example success response** (the body lists the deleted parent; subtasks are removed too)

```json
{ "status": 200, "body": { "deleted": 3 } }
```

**Events:** one `DELETED` per removed task, subtasks first.

---

### createTaskFromText

| | |
|---|---|
| **Java method** | `ApiResponse createTaskFromText(String text, String idempotencyKey)` |
| **Purpose** | A language model turns plain English into one task. The reply is validated before anything is saved |
| **Success** | `201`: the created task |
| **Errors** | `400` VALIDATION_ERROR (text is blank) · `422` CONFLICT · `502` BAD_GATEWAY · `503` SERVICE_UNAVAILABLE · `500` INTERNAL_ERROR |

**Parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `text` | String | yes | not empty or blank, for example `"Remind me to pay rent on the 1st of every month"` |
| `idempotencyKey` | String | no | same key and same text returns the original response without calling the model again |

**Environment:** `LLM_API_KEY` (required for the model), `LLM_PROVIDER` and `LLM_MODEL` (optional). Without a key, the response is 503.

**Example request:** `createTaskFromText("Remind me to pay rent on the 1st of every month", null)`

**Example error response** (the model replied with an empty title, or timed out. Nothing was saved)

```json
{ "status": 502, "body": { "error": { "code": "BAD_GATEWAY", "message": "The language model produced an invalid task",
  "details": [{ "field": "title", "issue": "must not be empty" }] } } }
```

---

### createSubtask

| | |
|---|---|
| **Java method** | `ApiResponse createSubtask(int parentId, TaskRequest request)` |
| **Purpose** | Add a subtask to a top-level task |
| **Success** | `201`: the created subtask (with `parentId` set) |
| **Errors** | `400` VALIDATION_ERROR (the field rules, or the parent is itself a subtask) · `404` NOT_FOUND (parent) · `500` INTERNAL_ERROR |

**Parameters:** `parentId`, and the same fields and rules as `createTask`. This operation takes no idempotency key.
A retry creates a second subtask.

**Example error response** (the parent is a subtask)

```json
{ "status": 400, "body": { "error": { "code": "VALIDATION_ERROR", "message": "Validation failed",
  "details": [{ "field": "parentId", "issue": "a subtask cannot have subtasks" }] } } }
```

---

### listSubtasks

| | |
|---|---|
| **Java method** | `ApiResponse listSubtasks(int parentId)` |
| **Purpose** | The subtasks of one task (not paged) |
| **Success** | `200`: a list of task objects |
| **Errors** | `404` NOT_FOUND (parent) · `500` INTERNAL_ERROR |

**Parameters:** `parentId`.

---

### breakDownTask

| | |
|---|---|
| **Java method** | `ApiResponse breakDownTask(int id, String idempotencyKey)` |
| **Purpose** | A breakdown strategy splits a top-level task into subtasks. All subtasks are saved, or none are |
| **Success** | `201`: a list of the created subtasks |
| **Errors** | `400` VALIDATION_ERROR (the task is itself a subtask, or the rule-based split found nothing) · `404` NOT_FOUND · `422` CONFLICT · `502` BAD_GATEWAY · `503` SERVICE_UNAVAILABLE · `500` INTERNAL_ERROR |

**Parameters**

| Name | Type | Required | Rules |
|---|---|---|---|
| `id` | int | yes | the task to break down. It must be top-level |
| `idempotencyKey` | String | no | same key and same task returns the original response without calling the model again |

**Example error response** (the model replied with a line that is not `title|description`)

```json
{ "status": 502, "body": { "error": { "code": "BAD_GATEWAY", "message": "A subtask line was not in the form title|description",
  "details": [] } } }
```

---

## Errors

### Error shape

Every error, from every operation, looks exactly like this:

```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Validation failed",
    "details": [{ "field": "title", "issue": "must not be empty" }]
  }
}
```

| Field | Type | Meaning |
|---|---|---|
| `error.code` | string | Stable, machine-readable identifier (table below) |
| `error.message` | string | Short human-readable summary |
| `error.details` | array | Zero or more `{ "field", "issue" }` entries; an empty list when nothing is field-specific |

### Error codes

| Status | `code` | When it happens |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Input broke a rule; a subtask was given subtasks or broken down; an invalid priority level in `listByPriority`; a bad `sortBy`, `page` or `pageSize` in `listTasks` |
| 404 | `NOT_FOUND` | The task id (or parent id) does not exist |
| 422 | `CONFLICT` | An idempotency key was reused with a different request |
| 502 | `BAD_GATEWAY` | The model call failed or timed out, or its output failed validation. Nothing was saved |
| 503 | `SERVICE_UNAVAILABLE` | `LLM_API_KEY` is not set |
| 500 | `INTERNAL_ERROR` | Any unexpected failure. The body is always `"Unexpected error"`; no stack trace or internal text is sent |
