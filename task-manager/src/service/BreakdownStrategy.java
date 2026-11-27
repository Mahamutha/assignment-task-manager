package service;

import model.Task;
import model.TaskRequest;

import java.util.List;

/**
 * Strategy: splits a task into subtask requests. The service validates every item before saving any of them,
 * so an implementation only has to return something; it does not have to be perfect.
 * Throw a subclass of ApiException (for example BadGatewayException) when it cannot produce a list.
 */
public interface BreakdownStrategy {

    List<TaskRequest> breakDown(Task parent);
}
