package dev.processplatform.integration.core.domain.model;

/**
 * O app client de máquina criado para uma integração de entrada. O segredo sai
 * uma vez, na criação; o {@code toString} não mostra o valor.
 */
public record MachineClient(String clientId, String clientSecret) {

  @Override
  public String toString() {
    return "MachineClient[clientId=" + clientId + ", clientSecret=redacted]";
  }
}
