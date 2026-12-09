package dev.playground.process.core.application.service;

import dev.playground.process.core.ProcessError;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessPermission;
import dev.playground.process.core.domain.model.StoredVersion;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.Definitions;
import dev.playground.process.core.domain.port.out.Grants;
import dev.playground.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;
import java.util.Objects;

/** Uma versão publicada, com o grafo exato e o documento. */
public final class ReadVersion {

  private static final String MISSING = "Versão não encontrada.";

  public record Command(WorkspaceId workspace, ProcessId process,
      int number) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final Versions versions;

  public ReadVersion(Grants grants, Definitions definitions,
      Versions versions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
  }

  public Uni<StoredVersion> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(found -> versions.find(command.workspace(),
            command.process(), command.number()))
        .onItem().ifNull().failWith(() -> ProcessError.notFound(MISSING));
  }
}
