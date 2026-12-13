package dev.playground.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;

/**
 * O que o workflow interpretador faz fora dele, por atividade, com o
 * resultado no histórico: carregar o grafo da versão, gravar a
 * projeção da execução com as mensagens (ADR 0040) e gravar a execução filha
 * antes de iniciá-la (ADR 0043).
 */
@ActivityInterface
public interface RunActivities {

  VersionDocuments loadVersions(VersionRequest request);

  void project(Projection projection);

  void applyResult(EngineResult result);

  void rejectDecision(Rejection rejection);

  void rejectSignal(SignalRejection rejection);

  void rejectResolution(ResolutionRejection rejection);

  void recordChild(ChildRecord record);
}
