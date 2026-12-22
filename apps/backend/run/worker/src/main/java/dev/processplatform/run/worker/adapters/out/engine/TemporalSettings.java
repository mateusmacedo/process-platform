package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Duration;

import io.smallrye.config.ConfigMapping;

/**
 * Onde o worker encontra o servidor do Temporal e em que fila de tarefas ele
 * trabalha (ADR 0029). A partida falha se o endereço ou o namespace faltarem.
 */
@ConfigMapping(prefix = "run-worker.temporal")
public interface TemporalSettings {

  /** {@code host:porta} do frontend do servidor. */
  String address();

  String namespace();

  String taskQueue();

  /**
   * Quanto o worker espera, na parada, as tarefas de workflow e de atividade
   * já recebidas terminarem.
   */
  Duration drainTimeout();
}
