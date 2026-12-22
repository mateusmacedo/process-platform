package dev.processplatform.process.adapters.out.persistence;

import java.util.Objects;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;

/**
 * O prefixo dos nomes dos segredos das conexões no Secrets Manager, que a raiz
 * de composição produz a partir da configuração (SSM
 * {@code process/connections-secret-prefix/name}, ADR 0044). As roles do
 * {@code process} e do worker só alcançam segredos com esse prefixo.
 */
public record ConnectionSecretPrefix(String value) {

  public ConnectionSecretPrefix {
    Objects.requireNonNull(value, "value");
    if (value.isBlank() || !value.endsWith("/")) {
      throw new IllegalArgumentException(
          "o prefixo dos segredos das conexões termina em /: " + value);
    }
  }

  /** O nome do segredo da conexão: {@code <prefixo><workspace>/<conexão>}. */
  public String nameOf(WorkspaceId workspace, ConnectionId connection) {
    return value + workspace.value() + "/" + connection.value();
  }
}
