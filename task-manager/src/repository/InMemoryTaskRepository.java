package repository;

import model.Task;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Keeps tasks in a Map in memory. It is a Singleton: there is one store for the whole program.
 * Methods are synchronized so two threads cannot corrupt the map or assign the same id.
 */
public final class InMemoryTaskRepository implements TaskRepository {

    private static final InMemoryTaskRepository INSTANCE = new InMemoryTaskRepository();

    private final Map<Integer, Task> tasks = new LinkedHashMap<>();
    private int nextId = 1;

    private InMemoryTaskRepository() {
    }

    public static InMemoryTaskRepository getInstance() {
        return INSTANCE;
    }

    @Override
    public synchronized Task save(Task task) {
        Task toStore = task.getId() == 0 ? task.withId(nextId++) : task;
        tasks.put(toStore.getId(), toStore);
        return toStore;
    }

    @Override
    public synchronized Optional<Task> findById(int id) {
        return Optional.ofNullable(tasks.get(id));
    }

    @Override
    public synchronized List<Task> findAll() {
        return new ArrayList<>(tasks.values());
    }

    @Override
    public synchronized void delete(int id) {
        tasks.remove(id);
    }

    /** Empties the store and restarts ids at 1. Used by the tests so each check starts clean. */
    public synchronized void clear() {
        tasks.clear();
        nextId = 1;
    }
}
