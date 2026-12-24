package dev.processplatform.task.adapters.in.rest;

import dev.processplatform.task.core.domain.model.TaskPriority;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * A prioridade nova da tarefa: um inteiro de 0, a mais alta, a 10, a mais
 * baixa.
 */
public record PriorityRequest(
    @NotNull @Min(TaskPriority.HIGHEST) @Max(TaskPriority.LOWEST) Integer priority) {

  TaskPriority toPriority() {
    return new TaskPriority(priority);
  }
}
