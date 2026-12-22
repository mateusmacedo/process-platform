package dev.processplatform.integration.persistence;

import java.util.Objects;

import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;

/**
 * O prefixo dos nomes dos segredos dos webhooks no Secrets Manager, que a raiz
 * de
 * composição lê da configuração (SSM
 * {@code integration/webhooks-secret-prefix/name},
 * ADR 0048). A role do serviço só alcança segredos com esse prefixo.
 */
public record WebhookSecretPrefix(String value) {

  public WebhookSecretPrefix {
    Objects.requireNonNull(value, "value");
    if (value.isBlank() || !value.endsWith("/")) {
      throw new IllegalArgumentException(
          "o prefixo dos segredos dos webhooks termina em /: " + value);
    }
  }

  /** O nome do segredo: {@code <prefixo><workspace>/<inscrição>}. */
  public String nameOf(WorkspaceId workspace, WebhookId webhook) {
    return value + workspace.value() + "/" + webhook.value();
  }
}
