package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O plano de uma versão publicada, lido com a mesma leitura da atividade que
 * carrega o grafo para o motor.
 *
 * <p>
 * NOTE: a leitura da atividade espera o {@code process} de forma bloqueante,
 * então roda no pool de trabalho, fora da thread que recebe a mensagem.
 */
@ApplicationScoped
public class MigrationVersions {

  private final EngineActivities activities;

  public MigrationVersions(EngineActivities activities) {
    this.activities = activities;
  }

  public Uni<RunLevel> levelOf(WorkspaceId workspace, ProcessRef version,
      String correlationId) {
    return Uni.createFrom()
        .item(() -> activities.loadVersions(new VersionRequest(
            workspace.value(), version.processId(), version.version(), null,
            correlationId)))
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .map(documents -> RunDocuments.planOfRun(documents, () -> false));
  }
}
