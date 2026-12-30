package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Renomeia e descreve o processo, sobre a revisão da definição que quem pede
 * leu. Nome ou descrição nulos ficam como estão; descrição vazia a limpa.
 */
public final class EditProcess {

  public record Command(WorkspaceId workspace, ProcessId process,
      String name, String description, Revision expected,
      CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(expected, "expected");
    }
  }

  private final Grants grants;
  private final CommandReceipts receipts;
  private final Definitions definitions;
  private final Clock clock;

  public EditProcess(Grants grants, Definitions definitions, Clock clock,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<ProcessSummary> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom()
                .item(stored.result(ProcessSummary.class)),
                context -> edit(command, context)));
  }

  private Uni<ProcessSummary> edit(Command command, CommandContext context) {
    return ProcessLookup
        .require(definitions, command.workspace(), command.process())
        .invoke(read -> read.definition().requireRevision(command.expected()))
        .flatMap(read -> definitions.names(command.workspace())
            .flatMap(names -> save(command, read, names, context)));
  }

  private Uni<ProcessSummary> save(Command command, ProcessSummary read,
      ProcessNames names, CommandContext context) {
    ProcessDefinition changed = read.definition();
    if (command.name() != null) {
      changed = changed.rename(command.name(), names);
    }
    if (command.description() != null) {
      changed = changed.describe(command.description());
    }
    if (changed.equals(read.definition())) {
      return receipts.save(read.workspace(), context, read).replaceWith(read);
    }
    return definitions.save(read, changed, clock.instant(), context);
  }
}
