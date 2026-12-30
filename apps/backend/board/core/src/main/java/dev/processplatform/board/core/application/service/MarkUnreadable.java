package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.WorkspaceStatusNotices;

/** A marca do workspace não pôde ser lida, e a ocorrência ficou na fila. */
final class MarkUnreadable extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final transient OccurrenceOutcome outcome;
  private final transient WorkspaceStatusUnanswered unanswered;

  MarkUnreadable(WorkspaceId workspace, OccurrenceWait wait,
      WorkspaceStatusUnanswered unanswered) {
    super(unanswered);
    this.unanswered = unanswered;
    this.outcome = new OccurrenceOutcome(workspace, wait,
        Handling.ignored(Handling.STATUS_UNANSWERED));
  }

  OccurrenceOutcome outcome() {
    return outcome;
  }

  void tell(WorkspaceStatusNotices notices) {
    notices.unanswered(outcome.workspace(), unanswered.getCause());
  }
}
