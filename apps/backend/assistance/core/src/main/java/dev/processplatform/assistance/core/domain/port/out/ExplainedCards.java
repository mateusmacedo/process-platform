package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.PathExplanationCard;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê o cartão no {@code board}, com a permissão da pessoa do pedido. Falha com
 * {@code not_found} quando ele não existe no espaço e com {@code forbidden}
 * quando ela não pode lê-lo; qualquer outra falha é a fonte sem responder.
 */
public interface ExplainedCards {

  Uni<PathExplanationCard> read(WorkspaceId workspace, String cardId);
}
