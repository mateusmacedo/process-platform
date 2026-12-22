package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * A conexão nova: nome, tipo ({@code http} ou {@code email}), destino (no
 * e-mail, o endereço que recebe as respostas), capacidade (padrão 5), limite
 * de chamadas por minuto (padrão 60), só no HTTP, os cabeçalhos e o segredo,
 * que só é escrito, e, só no e-mail, os domínios de destinatário permitidos
 * (nenhum = qualquer um).
 *
 * <p>
 * WHY: o {@code toString} gerado do record levaria o segredo a qualquer log
 * que imprimisse o pedido; este o esconde.
 */
public record CreateConnectionRequest(String name, String type,
    String destination, @Schema(nullable = true) Integer capacity,
    @Schema(nullable = true) String idempotencyHeader,
    @Schema(nullable = true) String authHeader,
    @Schema(nullable = true) Integer ratePerMinute,
    @Schema(nullable = true) List<String> allowedRecipientDomains,
    @Schema(nullable = true, writeOnly = true) String secret) {

  @Override
  public String toString() {
    return "CreateConnectionRequest[name=" + name + ", type=" + type
        + ", destination=" + destination + ", capacity=" + capacity
        + ", idempotencyHeader=" + idempotencyHeader + ", authHeader="
        + authHeader + ", ratePerMinute=" + ratePerMinute
        + ", allowedRecipientDomains=" + allowedRecipientDomains + ", secret="
        + SecretInput.redacted(secret) + "]";
  }
}
