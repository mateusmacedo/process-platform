package dev.processplatform.integration.core.domain.model;

import java.util.Objects;

/**
 * O que a porta de aceitação grava numa só transação: a mensagem da outbox, a
 * recepção que o painel mostra e o resumo da carga, que a repetição confere.
 */
public record InboundIntake(WorkspaceId workspace, IntegrationId integration,
    SenderKey senderKey, String fingerprint, InboundMessage message,
    InboundReception reception) {

  public InboundIntake {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(integration, "integration");
    Objects.requireNonNull(senderKey, "senderKey");
    Objects.requireNonNull(fingerprint, "fingerprint");
    Objects.requireNonNull(message, "message");
    Objects.requireNonNull(reception, "reception");
  }
}
