package service;

import model.Task;

import java.util.List;

/** One page of results. total is the number of tasks that matched, across all pages. */
public record Page(List<Task> items, int page, int pageSize, int total) {
}
