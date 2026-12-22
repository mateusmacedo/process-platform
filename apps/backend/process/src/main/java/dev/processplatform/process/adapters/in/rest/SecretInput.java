package dev.processplatform.process.adapters.in.rest;

import dev.processplatform.process.core.domain.model.ConnectionChanges;
import dev.processplatform.process.core.domain.model.ConnectionSecret;

/**
 * O segredo da conexão como chega no corpo do pedido: ausente, vazio (no
 * {@code PATCH}, tira o segredo) ou o valor, que vira
 * {@link ConnectionSecret} logo na entrada para não circular como texto.
 */
final class SecretInput {

  private static final String REDACTED = "[redacted]";

  private SecretInput() {
  }

  /** O segredo da criação, ou {@code null} quando não veio. */
  static ConnectionSecret ofCreation(String secret) {
    if (secret == null) {
      return null;
    }
    return ConnectionSecret.of(secret);
  }

  /** As mudanças do {@code PATCH}, com o segredo trocado ou tirado. */
  static ConnectionChanges changesOf(ChangeConnectionRequest request) {
    String secret = request.secret();
    boolean remove = secret != null && secret.isEmpty();
    ConnectionSecret replacement = secret == null || remove
        ? null
        : ConnectionSecret.of(secret);
    return new ConnectionChanges(request.name(), request.destination(),
        request.capacity(), request.idempotencyHeader(), request.authHeader(),
        request.ratePerMinute(), request.allowedRecipientDomains(),
        replacement, remove);
  }

  /** O que um {@code toString} mostra no lugar do segredo. */
  static String redacted(String secret) {
    return secret == null ? "null" : REDACTED;
  }
}
