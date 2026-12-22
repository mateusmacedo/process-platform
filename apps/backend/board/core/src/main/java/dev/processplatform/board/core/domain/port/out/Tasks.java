package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Consulta ao serviço {@code task}, com a credencial de quem pede (ADR 0024 e
 * ADR 0040): a tarefa que a pessoa quer delegar a um cartão filho, e a que o
 * cartão filho executa quando a pessoa o leva para a coluna de conclusão.
 */
public interface Tasks {

  /**
   * A tarefa; {@code null} quando ela não existe. A pessoa que não pode ler
   * tarefas é {@code forbidden}, e o serviço que não responde é
   * {@code task_unavailable}, sem efeito.
   */
  Uni<ProcessTask> find(WorkspaceId workspace, TaskId task);
}
