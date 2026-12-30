package dev.processplatform.process.core.application.service;

import java.util.Objects;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.Page;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/** Uma página do histórico de revisões, da mais nova para a mais antiga. */
public final class PageRevisions {

  public record Command(WorkspaceId workspace, ProcessId process, int limit,
      String cursor) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
    }
  }

  private final Grants grants;
  private final Definitions definitions;

  public PageRevisions(Grants grants, Definitions definitions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
  }

  public Uni<Page<DraftRevision>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(summary -> definitions.revisions(command.workspace(),
            command.process(), command.limit(), command.cursor()));
  }
}
