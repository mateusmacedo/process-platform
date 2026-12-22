package dev.processplatform.run.worker.adapters.out.rest;

import io.smallrye.config.ConfigMapping;

/**
 * Onde o worker lê o segredo do client de máquina do {@code run} (ADR 0033):
 * o ARN vem do contrato SSM ({@code run/cognito-client/secret-arn}). A
 * partida falha sem ele.
 */
@ConfigMapping(prefix = "run-worker.machine")
public interface MachineSettings {

  String secretArn();
}
