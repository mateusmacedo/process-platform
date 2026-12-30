package dev.processplatform.integration.core.domain.port.out;

import java.util.List;

import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookSubscription;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As inscrições de webhook do workspace. Cada escrita que tem recibo de
 * idempotência o grava na mesma transação (ADR 0032).
 *
 * <p>
 * NOTE: {@code find} devolve {@code null} quando a inscrição não existe no
 * workspace; quem chama traduz isso para 404.
 */
public interface WebhookSubscriptions {

  Uni<List<WebhookSubscription>> listIn(WorkspaceId workspace);

  Uni<WebhookSubscription> find(WorkspaceId workspace, WebhookId id);

  /** Grava a inscrição nova, respeitando o limite do workspace. */
  Uni<Void> add(WebhookSubscription subscription, IdempotencyReceipt receipt);

  /** Troca a definição, se a revisão gravada ainda for a esperada. */
  Uni<Void> change(WebhookSubscription subscription, long expectedRevision,
      IdempotencyReceipt receipt);

  /** Marca a inscrição para remoção, se a revisão gravada for a esperada. */
  Uni<Void> markRemoval(WebhookSubscription subscription,
      long expectedRevision);

  /** Apaga a inscrição marcada e libera a vaga do limite. */
  Uni<Void> remove(WebhookSubscription subscription,
      IdempotencyReceipt receipt);

  /** Desliga pelo sistema, com a condição só da revisão e sem recibo. */
  default Uni<Void> disable(WebhookSubscription next, long expectedRevision) {
    throw new UnsupportedOperationException("GH-322");
  }
}
