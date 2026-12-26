package dev.processplatform.access.config;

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
   * O client de máquina do {@code run} e o escopo que o Cognito dá a ele, para
   * a consulta ao diretório (ADR 0033).
   */
  interface Machine {

    /** Vazio quando nenhum client de máquina é aceito. */
    Optional<String> clientId();

    String scope();
  }
}
