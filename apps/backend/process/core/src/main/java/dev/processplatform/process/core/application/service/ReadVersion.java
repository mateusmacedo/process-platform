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
 * Uma versão publicada, com o grafo exato e o documento, e o nome do processo
 * dela, que quem executa a versão guarda (o {@code run}, ADR 0030).
 */
public final class ReadVersion {

  private static final String MISSING = "Versão não encontrada.";

  /** A versão lida e o nome atual do processo. */
  public record Result(String processName, StoredVersion version) {

    public Result {
      Objects.requireNonNull(processName, "processName");
      Objects.requireNonNull(version, "version");
    }
  }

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

  public Uni<Result> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(found -> versions
            .find(command.workspace(), command.process(), command.number())
            .onItem().ifNull().failWith(() -> ProcessError.notFound(MISSING))
            .map(stored -> new Result(found.definition().name(), stored)));
  }
}
