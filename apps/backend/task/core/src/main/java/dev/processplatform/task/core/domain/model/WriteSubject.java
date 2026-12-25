package dev.processplatform.task.core.domain.model;

import java.util.Objects;

/**
 * O que uma gravação muda, para contar a disputa dela ({@link WriteDispute}):
 * a tarefa ou o controle da execução, e a operação que pediu a gravação.
 */
public record WriteSubject(WorkspaceId workspace, Kind kind, String id,
    String correlationId) {

  /** O tipo do recurso que o {@code id} aponta. */
  public enum Kind {
    TASK,
    RUN
  }

  public WriteSubject {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(correlationId, "correlationId");
  }

  public static WriteSubject ofTask(WorkspaceId workspace, TaskId task,
      CommandContext context) {
    return new WriteSubject(workspace, Kind.TASK, task.value(),
        context.correlationId());
  }

  public static WriteSubject ofRun(WorkspaceId workspace, RunId run,
      CommandContext context) {
    return new WriteSubject(workspace, Kind.RUN, run.value(),
        context.correlationId());
  }
}
