package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.FillCard;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê no {@code board} o cartão da tarefa a preencher, com a permissão da pessoa
 * do pedido. Falha com {@code not_found}, {@code forbidden} ou, em qualquer
 * outra falha, como fonte sem responder.
 */
public interface FillCards {

  Uni<FillCard> read(WorkspaceId workspace, String cardId);
}
