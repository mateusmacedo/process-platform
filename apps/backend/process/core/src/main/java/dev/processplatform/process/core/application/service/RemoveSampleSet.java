package dev.processplatform.process.core.application.service;

import java.util.Objects;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;

/** Exclui um conjunto de exemplo, sobre a revisão lida. */
public final class RemoveSampleSet {

  private static final String CHANGED = "O conjunto de exemplo mudou desde a "
      + "última leitura. Recarregue e tente de novo.";

  public record Command(WorkspaceId workspace, ProcessId process,
      SampleSetId set, long expected, CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(set, "set");
      Objects.requireNonNull(key, "key");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final SampleSets sets;
  private final CommandReceipts receipts;

  public RemoveSampleSet(Grants grants, Definitions definitions,
      SampleSets sets, CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.sets = Objects.requireNonNull(sets, "sets");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<Void> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .<Void>run(stored -> Uni.createFrom().voidItem(),
                context -> ProcessLookup
                    .require(definitions, command.workspace(),
                        command.process())
                    .flatMap(process -> SampleSetLookup.require(sets,
                        command.workspace(), command.process(),
                        command.set()))
                    .flatMap(read -> remove(command, read.set(), context))));
  }

  private Uni<Void> remove(Command command, SampleSet read,
      CommandContext context) {
    if (read.revision() != command.expected()) {
      throw ProcessError.preconditionFailed(CHANGED);
    }
    return sets.remove(read, context);
  }
}
