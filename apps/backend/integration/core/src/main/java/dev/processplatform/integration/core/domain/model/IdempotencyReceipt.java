package dev.processplatform.integration.core.domain.model;

import java.time.Duration;
import java.time.Instant;

import dev.processplatform.integration.core.IntegrationError;

/**
 * O recibo de um pedido com {@code Idempotency-Key} (ADR 0032). Vai na mesma
 * transação da mudança; a repetição com o mesmo resumo devolve o resultado, e
 * outro resumo com a mesma chave recebe {@code 409}.
 */
public record IdempotencyReceipt(WorkspaceId workspace, PersonId actor,
    IdempotencyKey key, String fingerprint, String resultId,
    Instant expiresAt) {

  public static final Duration RETENTION = Duration.ofHours(24);

  public static IdempotencyReceipt of(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key, String fingerprint, String resultId, Instant now) {
    return new IdempotencyReceipt(workspace, actor, key, fingerprint,
        resultId, now.plus(RETENTION));
  }

  public void requireSameRequest(String requestFingerprint) {
    if (!fingerprint.equals(requestFingerprint)) {
      throw IntegrationError.idempotencyKeyReused();
    }
  }
}
