package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O cofre dos segredos de assinatura (ADR 0048). Um segredo por inscrição,
 * gravado na criação e apagado na remoção. Não há rotação nesta versão: para
 * trocar, a inscrição é excluída e criada de novo.
 *
 * <p>
 * NOTE: nenhum dos dois põe o valor em log nem em mensagem de erro.
 */
public interface WebhookSecrets {

  /** Grava o segredo e devolve a referência dele, guardada na inscrição. */
  Uni<String> store(WorkspaceId workspace, WebhookId webhook,
      WebhookSecret secret);

  /** Apaga o segredo; não falha quando ele já não existe. */
  Uni<Void> remove(WorkspaceId workspace, WebhookId webhook);

  /**
   * Lê o segredo para assinar um envio; devolve {@code null} quando ele não
   * existe.
   */
  Uni<WebhookSecret> read(WorkspaceId workspace, WebhookId webhook);
}
