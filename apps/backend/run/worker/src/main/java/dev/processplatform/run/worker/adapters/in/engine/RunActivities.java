package dev.processplatform.run.worker.adapters.in.engine;

import dev.processplatform.run.core.domain.model.AppliedDelivery;
import dev.processplatform.run.worker.adapters.out.rest.ConnectionDocument;
import dev.processplatform.run.worker.adapters.out.rest.DirectoryResolutions;
import io.temporal.activity.ActivityInterface;

/**
 * O que o workflow interpretador faz fora dele, por atividade, com o
 * resultado no histórico: carregar o grafo da versão, gravar a
 * projeção da execução com as mensagens (ADR 0040), gravar a execução filha
 * antes de iniciá-la (ADR 0043), ler a conexão que a atividade do worker Go
 * usa (ADR 0044), procurar a mensagem que chegou antes da espera (ADR 0057) e
 * achar no diretório quem recebe a tarefa (ADR 0033).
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

  void rejectAdHoc(AdHocRejection rejection);

  void recordChild(ChildRecord child);

  /** Entrega às esperas que abriram a mensagem guardada antes delas. */
  void deliverRetained(RetainedLookup lookup);

  /** Quem os candidatos da tarefa são no diretório do {@code access}. */
  DirectoryResolutions resolveCandidates(DirectoryLookup lookup);

  /** Guarda as entregas que a execução vai tirar da memória (ADR 0029). */
  void archiveDeliveries(DeliveryArchiving archiving);

  /** A entrega arquivada, ou {@code null} quando ela é nova. */
  AppliedDelivery findDelivery(DeliveryLookup lookup);

  /** A conexão do espaço, ou {@code null} quando ela não existe. */
  ConnectionDocument loadConnection(ConnectionRequest request);
}
