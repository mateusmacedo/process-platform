package dev.processplatform.board.adapters.in.rest;

import dev.processplatform.board.core.domain.model.TaskId;
import jakarta.validation.constraints.NotBlank;

/**
 * O corpo da delegação: a tarefa aberta do processo do cartão, no formato
 * {@code <runId>.<activationId>} que o {@code task} dá a ela.
 */
public record DelegationRequest(@NotBlank String taskId) {

  TaskId task() {
    return new TaskId(taskId);
  }
}
