package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import io.temporal.activity.ActivityInterface;

/**
 * O que o workflow interpretador faz fora dele, por atividade, com o
 * resultado no histórico: carregar o grafo da versão, gravar a
 * projeção da execução com as mensagens (ADR 0040), gravar a execução filha
 * antes de iniciá-la (ADR 0043) e ler a conexão que a atividade do worker Go
 * usa (ADR 0044).
 */
@ActivityInterface
public interface RunActivities {

  VersionDocuments loadVersions(VersionRequest request);

  void project(Projection projection);

  void applyResult(EngineResult result);

  void rejectDecision(Rejection rejection);

  void rejectSignal(SignalRejection rejection);

  void rejectMessage(MessageRejection rejection);

  void rejectResolution(ResolutionRejection rejection);

  void recordChild(ChildRecord child);

  /** A conexão do espaço, ou {@code null} quando ela não existe. */
  ConnectionDocument loadConnection(ConnectionRequest request);
}
