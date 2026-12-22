package dev.processplatform.integration.core.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * O registro de uma mensagem recebida por uma integração de entrada: quando
 * chegou, de quem (a chave do remetente, não o valor), o resultado e o motivo
 * quando não foi aceita.
 */
public record InboundReception(Instant receivedAt, String senderKey,
    Outcome outcome, String reason, InboundKind kind, String summary) {

  /** O que aconteceu com a mensagem. */
  public enum Outcome {
    ACCEPTED,
    DUPLICATE,
    REJECTED
  }

  /**
   * WHY: as recepções antigas, sem tipo nem resumo, continuam válidas; a tela
   * mostra o que houver.
   */
  public InboundReception(Instant receivedAt, String senderKey,
      Outcome outcome, String reason) {
    this(receivedAt, senderKey, outcome, reason, null, null);
  }

  public InboundReception {
    Objects.requireNonNull(receivedAt, "receivedAt");
    Objects.requireNonNull(outcome, "outcome");
  }
}
