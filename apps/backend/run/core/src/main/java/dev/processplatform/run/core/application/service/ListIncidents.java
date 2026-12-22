package dev.processplatform.run.core.application.service;

import java.util.Objects;

import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Grants;
import dev.processplatform.run.core.domain.port.out.Incidents;
import io.smallrye.mutiny.Uni;

/**
 * Lista os incidentes abertos do workspace (ADR 0043), em páginas, com a
 * permissão {@code executions:read}.
 */
public final class ListIncidents {

  public static final int PAGE_SIZE = 20;

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  public record Command(WorkspaceId workspace, String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
    }
  }

  private final Grants grants;
  private final Incidents incidents;

  public ListIncidents(Grants grants, Incidents incidents) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.incidents = Objects.requireNonNull(incidents, "incidents");
  }

  public Uni<Incidents.Page> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(RunPermission.READ))
        .flatMap(granted -> incidents.listOpen(command.workspace(),
            command.cursor(), PAGE_SIZE));
  }
}
