package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.FillTask;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê no {@code task} a tarefa a preencher, com a permissão da pessoa do pedido.
 * Falha com {@code not_found} (também para a tarefa que ela não pode ver),
 * {@code forbidden} ou, em qualquer outra falha, como fonte sem responder.
 */
public interface FillTasks {

  Uni<FillTask> read(WorkspaceId workspace, String taskId);
}
