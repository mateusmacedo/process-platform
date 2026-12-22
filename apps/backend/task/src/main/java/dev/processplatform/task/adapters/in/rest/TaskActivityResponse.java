package dev.processplatform.task.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.task.core.domain.port.out.TaskActivities;

/**
 * Uma página do histórico da tarefa, do registro mais recente ao mais antigo;
 * o {@code nextCursor} pede a seguinte e é {@code null} na última.
 */
public record TaskActivityResponse(List<TaskActivityEntryResponse> items,
    @Schema(nullable = true) String nextCursor) {

  static TaskActivityResponse of(TaskActivities.Results results) {
    return new TaskActivityResponse(results.entries().stream()
        .map(TaskActivityEntryResponse::of).toList(), results.nextCursor());
  }
}
