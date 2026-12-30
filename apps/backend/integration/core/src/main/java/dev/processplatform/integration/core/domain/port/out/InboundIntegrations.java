package dev.processplatform.integration.core.domain.port.out;

import java.time.Instant;
import java.util.List;

import dev.processplatform.integration.core.domain.model.IdempotencyReceipt;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As integrações de entrada do workspace. Cada escrita que tem recibo de
 * idempotência o grava na mesma transação, e o adaptador aplica o limite de
 * integrações por workspace na mesma transação do {@code add}.
 *
 * <p>
 * NOTE: {@code find} e {@code findByClientId} devolvem {@code null} quando a
 * integração não existe; quem chama traduz isso para 404 ou para "sem
 * integração".
 */
public interface InboundIntegrations {

  Uni<List<InboundIntegration>> listIn(WorkspaceId workspace);

  Uni<InboundIntegration> find(WorkspaceId workspace, IntegrationId id);

  /** Acha a integração pelo {@code clientId}, qualquer que seja o estado dela. */
  Uni<InboundIntegration> findByClientId(String clientId);

  /** Grava a integração nova e o recibo; falha se o limite já foi atingido. */
  Uni<Void> add(InboundIntegration integration, IdempotencyReceipt receipt);

  /** Troca a definição, se a revisão gravada ainda for a esperada. */
  Uni<Void> change(InboundIntegration integration, long expectedRevision,
      IdempotencyReceipt receipt);

  /** Marca a integração para remoção, se a revisão gravada for a esperada. */
  Uni<Void> markRemoval(InboundIntegration integration, long expectedRevision);

  /**
   * Apaga a integração marcada, libera a vaga do limite e grava o recibo da
   * revogação, para que a repetição devolva sucesso sem apagar de novo.
   */
  Uni<Void> remove(InboundIntegration integration, IdempotencyReceipt receipt);

  /** Desliga pelo sistema, com a condição só da revisão e sem recibo. */
  default Uni<Void> disable(InboundIntegration next, long expectedRevision) {
    throw new UnsupportedOperationException("GH-322");
  }

  default Uni<Void> markCredentialErased(InboundIntegration expected,
      Instant at) {
    throw new UnsupportedOperationException("GH-322");
  }
}
