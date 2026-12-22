package dev.processplatform.process.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;

/** As versões publicadas do processo, da mais nova para a mais antiga. */
public final class ListVersions {

  public record Command(WorkspaceId workspace, ProcessId process) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final Versions versions;

  public ListVersions(Grants grants, Definitions definitions,
      Versions versions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
  }

  public Uni<List<VersionSummary>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(found -> versions.list(command.workspace(),
            command.process()));
  }
}
