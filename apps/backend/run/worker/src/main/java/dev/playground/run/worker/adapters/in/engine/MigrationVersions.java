package dev.playground.run.worker.adapters.in.engine;

import dev.playground.process.graph.domain.model.RunLevel;
import dev.playground.run.core.domain.model.ProcessRef;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.smallrye.mutiny.Uni;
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

  public Uni<RunLevel> levelOf(WorkspaceId workspace, ProcessRef version) {
    return Uni.createFrom()
        .item(() -> activities.loadVersions(new VersionRequest(
            workspace.value(), version.processId(), version.version())))
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
        .map(documents -> RunDocuments.planOfRun(documents, () -> false));
  }
}
