package repository;

import model.Task;

import java.util.List;
import java.util.Optional;

/** Storage for tasks. Services depend on this interface, not on the in-memory class (Dependency Inversion). */
public interface TaskRepository {

    /** Stores the task. A task with id 0 gets a new id. Returns the stored task. */
    Task save(Task task);

    Optional<Task> findById(int id);

    /** All tasks, in id order. */
    List<Task> findAll();

    void delete(int id);
}
