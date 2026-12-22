package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;

/**
 * Tira a versão de novos inícios; ela continua legível. Desativar de novo não
 * muda nada.
 */
public final class DeactivateVersion {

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

  public DeactivateVersion(Grants grants, Definitions definitions,
      Versions versions) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.PUBLISH))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(found -> versions.find(command.workspace(),
            command.process(), command.number()))
        .onItem().ifNull().failWith(() -> ProcessError.notFound(MISSING))
        .flatMap(stored -> deactivate(command, stored));
  }

  private Uni<Void> deactivate(Command command, StoredVersion stored) {
    if (!stored.version().isActive()) {
      return Uni.createFrom().voidItem();
    }
    return versions.deactivate(command.workspace(), command.process(),
        command.number());
  }
}
