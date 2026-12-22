package dev.processplatform.board.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.domain.model.AutomationTemplate;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Os modelos pré-definidos de automação, para quem pode ler o workspace. */
public final class ListAutomationTemplates {

  public static final BoardPermission REQUIRED = BoardPermission.READ;

  private final Grants grants;

  public ListAutomationTemplates(Grants grants) {
    this.grants = Objects.requireNonNull(grants, "grants");
  }

  public Uni<List<AutomationTemplate>> execute(WorkspaceId workspace) {
    return grants.in(workspace)
        .invoke(granted -> granted.require(REQUIRED))
        .map(granted -> AutomationTemplate.catalog());
  }
}
