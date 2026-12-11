package dev.playground.task.adapters.in.rest;

import dev.playground.task.core.application.service.ListTasks;
import dev.playground.task.core.domain.model.HumanTask;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/** Uma página da lista; {@code nextCursor} é nulo na última. */
public record TasksResponse(List<TaskResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static TasksResponse of(ListTasks.Page page) {
    List<TaskResponse> items = new ArrayList<>();
    for (HumanTask task : page.tasks()) {
      items.add(TaskResponse.of(task));
    }
    return new TasksResponse(items, page.nextCursor());
  }
}
