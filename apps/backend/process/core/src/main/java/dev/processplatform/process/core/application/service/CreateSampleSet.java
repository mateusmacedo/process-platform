package dev.processplatform.process.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;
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

/** Guarda um conjunto de exemplo novo no processo. */
public final class CreateSampleSet {

  public record Command(WorkspaceId workspace, ProcessId process,
      SampleData data, CommandKey key) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(data, "data");
      Objects.requireNonNull(key, "key");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final SampleSets sets;
  private final Clock clock;
  private final Supplier<SampleSetId> ids;
  private final CommandReceipts receipts;

  public CreateSampleSet(Grants grants, Definitions definitions,
      SampleSets sets, Clock clock, Supplier<SampleSetId> ids,
      CommandReceipts receipts) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.sets = Objects.requireNonNull(sets, "sets");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.receipts = Objects.requireNonNull(receipts, "receipts");
  }

  public Uni<SampleSet> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> KeyedCommand
            .of(receipts, command.workspace(), granted.person(), command.key())
            .run(stored -> Uni.createFrom()
                .item(stored.result(SampleSet.class)),
                context -> create(command, granted, context)));
  }

  private Uni<SampleSet> create(Command command, WorkspaceGrants granted,
      CommandContext context) {
    return ProcessLookup
        .require(definitions, command.workspace(), command.process())
        .flatMap(process -> {
          SampleSet created = new SampleSet(ids.get(), command.workspace(),
              command.process(), command.data().name(), granted.person(),
              clock.instant(), 1);
          return sets
              .add(new StoredSampleSet(created, command.data().content()),
                  context)
              .replaceWith(created);
        });
  }
}
