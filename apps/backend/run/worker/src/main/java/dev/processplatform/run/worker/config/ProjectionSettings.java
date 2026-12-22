package dev.processplatform.run.worker.config;

import io.smallrye.config.ConfigMapping;

/**
 * A tabela do {@code run}, onde o worker grava a projeção da execução com a
 * outbox (ADR 0040); o nome vem do contrato SSM ({@code run/table/name}). A
 * partida falha sem ele.
 */
@ConfigMapping(prefix = "run-worker.projection")
public interface ProjectionSettings {

  String tableName();
}
