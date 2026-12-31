package dev.processplatform.assistance.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.PathExplanationPage;
import dev.processplatform.assistance.core.domain.model.PathExplanationTask;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Lê as tarefas no {@code task}, com a permissão da pessoa do pedido. Falha com
 * {@code not_found} (também para a tarefa que ela não pode ver),
 * {@code forbidden} ou, em qualquer outra falha, como fonte sem responder.
 */
public interface ExplainedTasks {

  Uni<PathExplanationTask> read(WorkspaceId workspace, String taskId);

  /** Uma página das tarefas abertas do quadro. */
  Uni<PathExplanationPage<PathExplanationTask>> openOf(WorkspaceId workspace,
      String boardId, Optional<String> cursor);
}
