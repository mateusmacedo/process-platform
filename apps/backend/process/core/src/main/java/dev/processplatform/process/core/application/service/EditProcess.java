package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Renomeia e descreve o processo, sobre a revisão da definição que quem pede
 * leu. Nome ou descrição nulos ficam como estão; descrição vazia a limpa.
 */
public final class EditProcess {

  public record Command(WorkspaceId workspace, ProcessId process,
      String name, String description, Revision expected) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(expected, "expected");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final Clock clock;

  public EditProcess(Grants grants, Definitions definitions, Clock clock) {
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
        .flatMap(read -> definitions.names(command.workspace())
            .flatMap(names -> save(command, read, names)));
  }

  private Uni<ProcessSummary> save(Command command, ProcessSummary read,
      ProcessNames names) {
    ProcessDefinition changed = read.definition();
    if (command.name() != null) {
      changed = changed.rename(command.name(), names);
    }
    if (command.description() != null) {
      changed = changed.describe(command.description());
    }
    if (changed.equals(read.definition())) {
      return Uni.createFrom().item(read);
    }
    return definitions.save(read, changed, clock.instant());
  }
}
