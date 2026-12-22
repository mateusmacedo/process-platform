package dev.processplatform.integration.config;

import io.smallrye.config.ConfigMapping;

/**
 * A configuração do serviço, lida num único ponto (ADR 0048): o nome da tabela
 * e
 * o prefixo dos segredos dos webhooks, que vêm do SSM pelo
 * {@code serverless.yml}.
 */
@ConfigMapping(prefix = "integration")
public interface IntegrationConfig {

  String tableName();

  /**
   * WHY: o escopo que o app client de máquina recebe; é o que o núcleo usa para
   * limitar o token à entrada de eventos, e não à API de administração.
   */
  String ingestScope();

  Webhooks webhooks();

  Identity identity();

  interface Webhooks {

    String secretPrefix();

    boolean plainHttp();
  }

  /**
   * WHY: o pool onde ficam os app clients de máquina das integrações de entrada.
   * O id vem do ambiente, e o serviço não parte sem ele.
   */
  interface Identity {

    String userPoolId();

    /**
     * A base do OAuth do Cognito; o endereço de token é este mais
     * {@code /oauth2/token}.
     */
    String oauthBaseUrl();
  }
}
