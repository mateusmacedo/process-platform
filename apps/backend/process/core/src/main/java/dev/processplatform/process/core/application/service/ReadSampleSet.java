package dev.processplatform.process.core.application.service;

import java.util.Objects;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;

/**
 * Um conjunto de exemplo com os valores.
 *
 * <p>
 * NOTE: a leitura pede a permissão de edição, porque os valores podem ser
 * pessoais.
 */
public final class ReadSampleSet {

  public record Command(WorkspaceId workspace, ProcessId process,
      SampleSetId set) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(set, "set");
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final SampleSets sets;

  public ReadSampleSet(Grants grants, Definitions definitions,
      SampleSets sets) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.sets = Objects.requireNonNull(sets, "sets");
  }

  public Uni<StoredSampleSet> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.UPDATE))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(summary -> SampleSetLookup.require(sets, command.workspace(),
            command.process(), command.set()));
  }
}
