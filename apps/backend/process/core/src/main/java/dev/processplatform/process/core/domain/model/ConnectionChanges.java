package dev.processplatform.process.core.domain.model;

import java.util.List;

import dev.processplatform.process.core.ProcessError;

/**
 * O que muda numa conexão. Campo nulo fica como está; nos cabeçalhos, o texto
 * vazio os tira, e nos domínios de destinatário, a lista vazia os tira. O
 * segredo novo troca o guardado, e {@code removeSecret} o tira.
 */
public record ConnectionChanges(String name, String destination,
    Integer capacity, String idempotencyHeader, String authHeader,
    Integer ratePerMinute, List<String> allowedRecipientDomains,
    ConnectionSecret secret, boolean removeSecret) {

  public ConnectionChanges {
    if (secret != null && removeSecret) {
      throw ProcessError.invalidInput(
          "Troque ou tire o segredo da conexão, não os dois.");
    }
  }
}
