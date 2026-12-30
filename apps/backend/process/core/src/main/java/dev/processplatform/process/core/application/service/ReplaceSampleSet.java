package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.SampleData;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceGrants;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.CommandReceipts;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;

/**
 * Troca o nome e os valores de um conjunto, sobre a revisão lida, e renova o
 * vencimento.
 */
public final class ReplaceSampleSet {

  private static final String CHANGED = "O conjunto de exemplo mudou desde a "
      + "última leitura. Recarregue e tente de novo.";

  public record Command(WorkspaceId workspace, ProcessId process,
      SampleSetId set, long expected, SampleData data, CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(set, "set");
      Objects.requireNonNull(data, "data");
      Objects.requireNonNull(key, "key");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final SampleSets sets;
  private final Clock clock;
  private final CommandReceipts receipts;

  public ReplaceSampleSet(Grants grants, Definitions definitions,
      SampleSets sets, Clock clock, CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.sets = Objects.requireNonNull(sets, "sets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<SampleSet> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom()
                .item(stored.result(SampleSet.class)),
                context -> ProcessLookup
                    .require(definitions, command.workspace(),
                        command.process())
                    .flatMap(process -> SampleSetLookup.require(sets,
                        command.workspace(), command.process(),
                        command.set()))
                    .flatMap(read -> replace(command, granted, read.set(),
                        context))));
  }

  private Uni<SampleSet> replace(Command command, WorkspaceGrants granted,
      SampleSet read, CommandContext context) {
    if (read.revision() != command.expected()) {
      throw ProcessError.preconditionFailed(CHANGED);
    }
    SampleSet changed = new SampleSet(read.id(), read.workspace(),
        read.process(), command.data().name(), granted.person(),
        clock.instant(), read.revision() + 1);
    return sets
        .replace(read, new StoredSampleSet(changed, command.data().content()),
            context)
        .replaceWith(changed);
  }
}
