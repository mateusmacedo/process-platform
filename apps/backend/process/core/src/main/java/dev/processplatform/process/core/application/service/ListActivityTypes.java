package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ActivityType;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.ActivityCatalog;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * O catálogo das atividades automáticas, com todas as versões de cada uma
 * (ADR 0044), para quem lê processos no workspace.
 */
public final class ListActivityTypes {

  public record Command(WorkspaceId workspace) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  private final Grants grants;
  private final ActivityCatalog catalog;

  public ListActivityTypes(Grants grants, ActivityCatalog catalog) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.catalog = Objects.requireNonNull(catalog, "catalog");
  }

  public Uni<List<ActivityType>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .map(granted -> catalog.all());
  }
}
