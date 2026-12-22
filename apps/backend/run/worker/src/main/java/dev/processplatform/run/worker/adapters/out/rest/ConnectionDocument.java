package dev.processplatform.run.worker.adapters.out.rest;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * O que o worker lê da conexão do espaço no {@code process} para a atividade
 * (ADR 0044): o nome, que a linha do tempo mostra, o tipo, o destino, a
 * capacidade, os cabeçalhos de idempotência e de autenticação, que faltam
 * ({@code null}) quando não configurados, e se o segredo existe; o valor do
 * segredo nunca vem. Traz também o limite de chamadas por minuto e os
 * domínios de destinatário permitidos (só no e-mail).
 *
 * <p>
 * NOTE: {@code ratePerMinute} e {@code allowedRecipientDomains} faltam
 * ({@code null}) quando a resposta do {@code process} não os traz; o worker
 * Go aplica então o padrão dele.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ConnectionDocument(String connectionId, String name,
    String type, String destination, int capacity, String idempotencyHeader,
    String authHeader, boolean secretConfigured, Integer ratePerMinute,
    List<String> allowedRecipientDomains) {

  public ConnectionDocument {
    if (allowedRecipientDomains != null) {
      allowedRecipientDomains = List.copyOf(allowedRecipientDomains);
    }
  }
}
