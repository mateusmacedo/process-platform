package dev.processplatform.process.config;

import java.util.Optional;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do serviço: a tabela, o bucket e o prefixo dos segredos das
 * conexões que vêm do contrato da camada de dados (L2) e os clients do
 * provedor de identidade cujo token o serviço aceita (L1).
 */
@ConfigMapping(prefix = "process")
public interface ProcessConfig {

  String tableName();

  String draftsBucket();

  Token token();

  Connections connections();

  /** As conexões (ADR 0044): os segredos e os destinos aceitos. */
  interface Connections {

    /** O prefixo do nome de cada segredo, terminado em {@code /}. */
    String secretPrefix();

    /**
     * Libera os destinos do ambiente local: porta fora de 80 e 443 e segredo
     * em {@code http://}. Ligada só no stage local e nos testes.
     */
    boolean localDestinations();
  }

  /**
   * Os clients aceitos no {@code client_id} do token (ADR 0033): o do painel,
   * com o token da pessoa, e os de máquina, sem pessoa e com o escopo de
   * leitura: o do {@code run} e o do {@code activity-worker}.
   */
  interface Token {

    String personClientId();

    /** Vazio quando nenhum client de máquina é aceito. */
    Optional<String> machineClientId();

    /** Vazio quando o client do {@code activity-worker} não é aceito. */
    Optional<String> workerClientId();

    String machineScope();
  }
}
