package dev.processplatform.task.core.domain.port.out;

import java.util.List;

import dev.processplatform.task.core.domain.model.TaskFile;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Os registros dos arquivos enviados nas tarefas. */
public interface TaskFiles {

  /** O máximo de envios que uma tarefa aceita. */
  int MAX_PER_TASK = 50;

  Uni<List<TaskFile>> of(WorkspaceId workspace, TaskId task);

  /**
   * Grava o registro e diz se gravou: {@code false} quando o id já existe.
   * Falha com {@code too_many_files} quando a tarefa já teve
   * {@link #MAX_PER_TASK} envios.
   */
  Uni<Boolean> add(TaskFile file);
}
