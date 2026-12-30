package dev.processplatform.access.config;

import java.util.List;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "access")
public interface AccessConfig {

  String tableName();

  String platformAdminGroup();

  Token token();

  /**
   * O que o access exige do access token além da assinatura, do emissor e da
   * validade: o client e, se o provedor emite, o tipo do token.
   */
  interface Token {

    String clientClaim();

    String clientId();

    Optional<String> useClaim();

    Optional<String> use();
  }

  Machine machine();

  /**
   * Os clients de máquina aceitos e o escopo que cada consulta exige: a do
   * diretório (ADR 0033) e a da situação do workspace (ADR 0046).
   */
  interface Machine {

    /** Vazio quando nenhum client de máquina é aceito. */
    Optional<List<String>> clientIds();

    String scope();

    String statusScope();

    /**
     * WHY: fixo, para o registro que implementa esta interface nos testes da
     * persistência não depender dele.
     */
    default String permissionsScope() {
      return "process-platform-services/permissions.read";
    }
  }
}
