package dev.processplatform.run.config;

import io.smallrye.config.ConfigMapping;

/** A configuração do serviço que vem do contrato da camada de dados (L2). */
@ConfigMapping(prefix = "run")
public interface RunConfig {

  String tableName();
}
