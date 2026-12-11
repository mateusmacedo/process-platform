package dev.playground.process.config;

import io.smallrye.config.ConfigMapping;
import java.util.Optional;

/**
 * A configuração do serviço: a tabela e o bucket que vêm do contrato da camada
 * de dados (L2) e os clients do provedor de identidade cujo token o serviço
 * aceita (L1).
 */
@ConfigMapping(prefix = "process")
public interface ProcessConfig {

  String tableName();

  String draftsBucket();

  Token token();

  /**
   * Os clients aceitos no {@code client_id} do token (ADR 0033): o do painel,
   * com o token da pessoa, e o de máquina do {@code run}, sem pessoa, que só
   * lê versões publicadas com o escopo dele.
   */
  interface Token {

    String personClientId();

    /** Vazio quando nenhum client de máquina é aceito. */
    Optional<String> machineClientId();

    String machineScope();
  }
}
