package dev.processplatform.run.core.application.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartableProcesses;
import io.smallrye.mutiny.Uni;

/** As versões publicadas com o desenho, como o {@code process} responderia. */
public class InMemoryStartableProcesses implements StartableProcesses {

  private final Map<ProcessRef, StartableProcess> published = new HashMap<>();

  public void publish(ProcessRef version, String name, Graph graph) {
    published.put(version,
        new StartableProcess(name, true, graph, Semantics.CURRENT));
  }

  /** A versão continua publicada, e não aceita mais começos. */
  public void deactivate(ProcessRef version) {
    published.computeIfPresent(version,
        (ref, process) -> new StartableProcess(process.name(), false,
            process.graph(), process.semantics()));
  }

  @Override
  public Uni<Optional<StartableProcess>> find(WorkspaceId workspace,
      ProcessRef version, String correlationId) {
    return Uni.createFrom()
        .item(() -> Optional.ofNullable(published.get(version)));
  }
}
