package dev.processplatform.task.core.domain.port.out;

import java.util.List;
import java.util.Objects;

import dev.processplatform.task.core.domain.model.TaskActivity;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: o histórico da tarefa, que a transação de cada gravação escreve a
 * partir dos fatos dela, sem expiração (ADR 0045); esta porta só o lê.
 * {@code list} emite os registros do mais recente ao mais antigo, os do mesmo
 * instante pelo {@code eventId}, do maior ao menor, até {@code limit} por
 * página, com leitura forte; o cursor da página seguinte é {@code null} na
 * última, e um cursor que ela não emitiu é entrada inválida.
 */
public interface TaskActivities {

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(TaskId task, String cursor, int limit) {

    public Listing {
      Objects.requireNonNull(task, "task");
    }
  }

  record Results(List<TaskActivity> entries, String nextCursor) {

    public Results {
      entries = List.copyOf(entries);
    }
  }
}
