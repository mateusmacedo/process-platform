package dev.processplatform.process.core.application.service;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;

/** Os conjuntos de exemplo do processo, por nome, sem os valores. */
public final class ListSampleSets {

  public record Command(WorkspaceId workspace, ProcessId process) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final SampleSets sets;

  public ListSampleSets(Grants grants, Definitions definitions,
      SampleSets sets) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.sets = Objects.requireNonNull(sets, "sets");
  }

  public Uni<List<SampleSet>> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(summary -> sets.list(command.workspace(), command.process()))
        .map(found -> found.stream()
            .sorted(Comparator.comparing(SampleSet::nameKey)).toList());
  }
}
