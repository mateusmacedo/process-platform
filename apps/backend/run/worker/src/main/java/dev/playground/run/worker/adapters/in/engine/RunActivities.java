package dev.playground.run.worker.adapters.in.engine;

import io.temporal.activity.ActivityInterface;

/**
 * O que o workflow interpretador faz fora dele, por atividade, com o
 * resultado no histórico: carregar o grafo da versão e gravar a
 * projeção da execução com as mensagens (ADR 0040).
 */
@ActivityInterface
public interface RunActivities {

  VersionDocuments loadVersions(VersionRequest request);

  void project(Projection projection);

  void applyResult(EngineResult result);

  void rejectDecision(Rejection rejection);
}
