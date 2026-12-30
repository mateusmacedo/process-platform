package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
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
      int number,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(process, "process");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Definitions definitions;
  private final Versions versions;

  public DeactivateVersion(Grants grants, Definitions definitions,
      Versions versions,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.PUBLISH))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom().voidItem(),
                context -> find(command)
                    .flatMap(stored -> deactivate(command, stored, context))));
  }

  private Uni<StoredVersion> find(Command command) {
    return ProcessLookup
        .require(definitions, command.workspace(), command.process())
        .flatMap(found -> versions.find(command.workspace(),
            command.process(), command.number()))
        .onItem().ifNull().failWith(() -> ProcessError.notFound(MISSING));
  }

  private Uni<Void> deactivate(Command command, StoredVersion stored,
      CommandContext context) {
    if (!stored.version().isActive()) {
      return receipts.save(command.workspace(), context, Boolean.TRUE);
    }
    return versions.deactivate(command.workspace(), command.process(),
        command.number(), context);
  }
}
