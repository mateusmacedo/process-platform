package dev.processplatform.board.core.application.service;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.WorkspaceStatusNotices;
import io.smallrye.mutiny.Uni;

/**
 * A situação de cada workspace, perguntada uma vez por rodada, para um
 * {@code access} lento não consumir o tempo dela item a item. A falta de
 * resposta é avisada na hora, porque a rodada pode estourar o prazo.
 */
final class WorkspaceRound {

  private final DeletedWorkspaces deletedWorkspaces;
  private final WorkspaceStatusNotices notices;
  private final Map<WorkspaceId, Uni<Boolean>> asked = new HashMap<>();
  private final Set<WorkspaceId> deleted = new LinkedHashSet<>();

  WorkspaceRound(DeletedWorkspaces deletedWorkspaces,
      WorkspaceStatusNotices notices) {
    this.deletedWorkspaces = deletedWorkspaces;
    this.notices = notices;
  }

  Uni<Boolean> contains(WorkspaceId workspace) {
    return asked.computeIfAbsent(workspace, this::ask);
  }

  private Uni<Boolean> ask(WorkspaceId workspace) {
    return deletedWorkspaces.contains(workspace).invoke(found -> {
      if (found.booleanValue()) {
        deleted.add(workspace);
      }
    }).onFailure(WorkspaceStatusUnanswered.class)
        .invoke(failure -> notices.unanswered(workspace, failure.getCause()))
        .memoize().indefinitely();
  }

  List<WorkspaceId> found() {
    return List.copyOf(deleted);
  }
}
