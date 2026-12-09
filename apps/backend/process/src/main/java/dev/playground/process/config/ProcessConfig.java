package dev.playground.process.config;

import io.smallrye.config.ConfigMapping;

/** A configuração do serviço que vem do contrato da camada de dados (L2). */
@ConfigMapping(prefix = "process")
public interface ProcessConfig {

  String tableName();

  String draftsBucket();
}
