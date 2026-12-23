package dev.processplatform.task.config;

import io.smallrye.config.ConfigMapping;

/** A configuração do serviço que vem do contrato da camada de dados (L2). */
@ConfigMapping(prefix = "task")
public interface TaskConfig {

  String tableName();

  /** O bucket dos arquivos dos formulários. */
  String filesBucket();
}
