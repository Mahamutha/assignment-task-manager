package model;

/**
 * An immutable task. Objects are created only through {@link #builder}, which is the Builder pattern:
 * the required fields go in the builder's factory method, and the optional ones are set one by one.
 */
public final class Task {

    private final int id;
    private final String title;
    private final String description;
    private final boolean completed;
    private final String dueDate;
    private final Priority priority;
    private final Integer parentId;
    private final long createdAt;

    private Task(int id, String title, String description, boolean completed, String dueDate,
                 Priority priority, Integer parentId, long createdAt) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.completed = completed;
        this.dueDate = dueDate;
        this.priority = priority;
        this.parentId = parentId;
        this.createdAt = createdAt;
    }

    public static Builder builder(String title, String description, boolean completed) {
        return new Builder(title, description, completed);
    }

    /** A copy of this task with a new id. The repository uses it when it assigns ids. */
    public Task withId(int newId) {
        return new Task(newId, title, description, completed, dueDate, priority, parentId, createdAt);
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public boolean isCompleted() {
        return completed;
    }

    /** Null when the task has no due date. Format YYYY-MM-DD. */
    public String getDueDate() {
        return dueDate;
    }

    public Priority getPriority() {
        return priority;
    }

    /** Null for a top-level task; the parent's id for a subtask. */
    public Integer getParentId() {
        return parentId;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public static final class Builder {

        private final String title;
        private final String description;
        private final boolean completed;
        private int id;
        private String dueDate;
        private Priority priority = Priority.MEDIUM;
        private Integer parentId;
        private long createdAt = System.currentTimeMillis();

        private Builder(String title, String description, boolean completed) {
            this.title = requireText(title, "title");
            this.description = requireText(description, "description");
            this.completed = completed;
        }

        public Builder id(int id) {
            this.id = id;
            return this;
        }

        public Builder dueDate(String dueDate) {
            this.dueDate = dueDate;
            return this;
        }

        public Builder priority(Priority priority) {
            this.priority = priority == null ? Priority.MEDIUM : priority;
            return this;
        }

        public Builder parentId(Integer parentId) {
            this.parentId = parentId;
            return this;
        }

        public Builder createdAt(long createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Task build() {
            return new Task(id, title, description, completed, dueDate, priority, parentId, createdAt);
        }

        private static String requireText(String value, String field) {
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(field + " must not be empty");
            }
            return value;
        }
    }
}
