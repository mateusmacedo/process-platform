package dev.processplatform.run.worker.adapters.out.rest;

import java.util.Optional;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartableProcesses;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As versões publicadas que um evento inicia, lidas no {@code process} pelo
 * {@link ProcessApi}, com o desenho no formato do interpretador.
 */
@ApplicationScoped
public class StartableProcessDocuments implements StartableProcesses {

  private final ProcessApi process;

  public StartableProcessDocuments(ProcessApi process) {
    this.process = process;
  }

  @Override
  public Uni<Optional<StartableProcess>> find(WorkspaceId workspace,
      ProcessRef version, String correlationId) {
    return process
        .document(workspace.value(), version.processId(), version.version(),
            correlationId)
        .map(found -> Optional.ofNullable(found)
            .map(StartableProcessDocuments::startable));
  }

  private static StartableProcess startable(VersionDocument document) {
    return new StartableProcess(document.processName(), document.active(),
        GraphDocument.read(document.document()).graph(),
        Semantics.of(document.semantics()));
  }
}
