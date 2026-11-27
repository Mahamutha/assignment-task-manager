package service;

import exception.FieldIssue;
import exception.ValidationException;
import model.Priority;
import model.Task;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builder: every field is optional. Filters are added by the builder and combined with AND.
 * Sorting and paging are applied by TaskService.query, in that order: filter, sort, then page.
 */
public final class TaskQuery {

    /** Sort names the API accepts, mapped to their strategy. */
    private static final Map<String, SortStrategy> SORTS = Map.of(
            "createdAt", new CreatedAtSort(),
            "dueDate", new DueDateSort());

    static final int MAX_PAGE_SIZE = 100;

    private final List<TaskFilter> filters;
    private final String sortBy;
    private final boolean descending;
    private final int page;
    private final int pageSize;

    private TaskQuery(List<TaskFilter> filters, String sortBy, boolean descending, int page, int pageSize) {
        this.filters = List.copyOf(filters);
        this.sortBy = sortBy;
        this.descending = descending;
        this.page = page;
        this.pageSize = pageSize;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Checks sortBy, page and pageSize. Throws 400 with every problem listed. */
    public void validate() {
        List<FieldIssue> issues = new ArrayList<>();
        if (!SORTS.containsKey(sortBy)) {
            issues.add(new FieldIssue("sortBy", "must be createdAt or dueDate"));
        }
        if (page < 1) {
            issues.add(new FieldIssue("page", "must be 1 or more"));
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            issues.add(new FieldIssue("pageSize", "must be between 1 and " + MAX_PAGE_SIZE));
        }
        if (!issues.isEmpty()) {
            throw new ValidationException(issues);
        }
    }

    public boolean matches(Task task) {
        for (TaskFilter filter : filters) {
            if (!filter.matches(task)) {
                return false;
            }
        }
        return true;
    }

    /** The sort strategy for sortBy. Call validate() first. */
    public SortStrategy sortStrategy() {
        return SORTS.get(sortBy);
    }

    public boolean isDescending() {
        return descending;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public static final class Builder {

        private final List<TaskFilter> extraFilters = new ArrayList<>();
        private Boolean completed;
        private Priority priority;
        private String search;
        private String sortBy = "createdAt";
        private boolean descending;
        private int page = 1;
        private int pageSize = 10;

        private Builder() {
        }

        public Builder completed(boolean completed) {
            this.completed = completed;
            return this;
        }

        public Builder priority(Priority priority) {
            this.priority = priority;
            return this;
        }

        /** Case-insensitive text match on title or description. Blank text is ignored. */
        public Builder search(String text) {
            this.search = text;
            return this;
        }

        /** Adds your own filter. This is how a new filter is added without editing this class. */
        public Builder filter(TaskFilter filter) {
            extraFilters.add(Objects.requireNonNull(filter, "filter must not be null"));
            return this;
        }

        /** "createdAt" (default) or "dueDate". */
        public Builder sortBy(String sortBy) {
            this.sortBy = sortBy;
            return this;
        }

        public Builder descending(boolean descending) {
            this.descending = descending;
            return this;
        }

        public Builder page(int page) {
            this.page = page;
            return this;
        }

        public Builder pageSize(int pageSize) {
            this.pageSize = pageSize;
            return this;
        }

        public TaskQuery build() {
            List<TaskFilter> filters = new ArrayList<>();
            if (completed != null) {
                filters.add(new CompletedFilter(completed));
            }
            if (priority != null) {
                filters.add(new PriorityFilter(priority));
            }
            if (search != null && !search.isBlank()) {
                filters.add(new SearchFilter(search.trim()));
            }
            filters.addAll(extraFilters);
            return new TaskQuery(filters, sortBy, descending, page, pageSize);
        }
    }
}
