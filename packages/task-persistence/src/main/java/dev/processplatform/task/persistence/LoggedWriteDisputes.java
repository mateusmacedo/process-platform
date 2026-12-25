package dev.processplatform.task.persistence;

import java.util.Map;
import java.util.Objects;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.WriteDisputeLines;
import dev.processplatform.task.core.domain.model.WriteDispute;
import dev.processplatform.task.core.domain.model.WriteSubject;
import dev.processplatform.task.core.domain.port.out.WriteDisputes;

/** Leva a disputa de gravação do núcleo ao registro da lib {@code outbox}. */
final class LoggedWriteDisputes implements WriteDisputes {

  private final WriteDisputeLines lines;

  LoggedWriteDisputes(WriteDisputeLines lines) {
    this.lines = Objects.requireNonNull(lines, "lines");
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    WriteSubject subject = dispute.subject();
    lines.ended(
        Map.of(LogContext.WORKSPACE_ID, subject.workspace().value(),
            LogContext.OPERATION_ID, subject.correlationId(),
            nameOf(subject.kind()), subject.id()),
        dispute.attempts(), dispute.gaveUp());
  }

  private static String nameOf(WriteSubject.Kind kind) {
    return switch (kind) {
      case RUN -> LogContext.RUN_ID;
      case TASK -> "taskId";
    };
  }
}
