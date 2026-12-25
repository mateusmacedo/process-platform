package dev.processplatform.board.persistence;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.WriteDispute;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.WriteDisputes;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.WriteDisputeLines;

/** Leva a disputa de gravação do núcleo ao registro da lib {@code outbox}. */
final class LoggedWriteDisputes implements WriteDisputes {

  private final WriteDisputeLines lines;

  LoggedWriteDisputes(WriteDisputeLines lines) {
    this.lines = Objects.requireNonNull(lines, "lines");
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    lines.ended(idsOf(dispute.subject()), dispute.attempts(),
        dispute.gaveUp());
  }

  private static Map<String, String> idsOf(WriteSubject subject) {
    Map<String, String> ids = new HashMap<>();
    ids.put(LogContext.WORKSPACE_ID, subject.workspace().value());
    ids.put(nameOf(subject.kind()), subject.id());
    subject.correlationId()
        .ifPresent(operation -> ids.put(LogContext.OPERATION_ID, operation));
    return ids;
  }

  private static String nameOf(WriteSubject.Kind kind) {
    return switch (kind) {
      case BOARD -> "boardId";
      case CARD -> LogContext.CARD_ID;
      case TASK -> "taskId";
    };
  }
}
