package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Arquiva o processo, que continua com o nome reservado e pode voltar, sobre a
 * revisão da definição que quem pede leu.
 */
public final class ArchiveProcess {

  public record Command(WorkspaceId workspace, ProcessId process,
      Revision expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(expected, "expected");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final Clock clock;

  public ArchiveProcess(Grants grants, Definitions definitions, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessSummary> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .invoke(read -> read.definition().requireRevision(command.expected()))
        .flatMap(this::save);
  }

  private Uni<ProcessSummary> save(ProcessSummary read) {
    ProcessDefinition changed = read.definition().archive();
    if (changed.equals(read.definition())) {
      return Uni.createFrom().item(read);
    }
    return definitions.save(read, changed, clock.instant());
  }
}
