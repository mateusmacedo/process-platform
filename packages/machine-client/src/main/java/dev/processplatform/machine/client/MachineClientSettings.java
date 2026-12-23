package dev.processplatform.machine.client;

import io.smallrye.config.ConfigMapping;

/**
 * Onde o serviço lê o segredo do client de máquina dele (ADR 0033): o ARN vem
 * do contrato SSM ({@code <serviço>/cognito-client/secret-arn}). A partida
 * falha sem ele.
 */
@ConfigMapping(prefix = "machine-client")
public interface MachineClientSettings {

  String secretArn();
}
