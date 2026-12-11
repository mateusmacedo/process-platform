package dev.playground.task.core.domain.port.out;

import dev.playground.task.core.domain.model.BoardId;
import dev.playground.task.core.domain.model.Change;
import dev.playground.task.core.domain.model.CommandContext;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.TaskState;
import dev.playground.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * As tarefas humanas do serviço.
 *
 * <p>
 * NOTE: {@code find} emite a tarefa do workspace, com leitura forte, ou
 * {@code null} quando ela não existe; {@code ofRun} emite todas as tarefas da
 * execução, em qualquer estado e ordem. As escritas recebem a mudança com os
 * fatos e o contexto, e gravam numa só transação a tarefa, um item de outbox
 * por fato e o registro da chave do contexto (ADR 0032); a mudança nunca
 * chega vazia. O registro da chave é por tarefa, porque uma mensagem da
 * execução muda todas as tarefas dela, cada uma na sua gravação.
 * {@code create} e {@code save} emitem a tarefa com a revisão nova;
 * {@code create} falha com {@code conflict} quando a tarefa já existe, e
 * {@code save} quando a revisão do estado da mudança já não é a gravada.
 * {@code list} emite as tarefas do workspace, ou só as do quadro, num estado
 * ou em todos, ordenadas pelo estado e, dentro dele, da aberta há mais tempo
 * para a mais nova, até {@code limit} por página; o cursor da página
 * seguinte é {@code null} na última, e um cursor que ela não emitiu é entrada
 * inválida. A lista é eventual: a tarefa gravada agora pode demorar a
 * aparecer.
 */
public interface Tasks {

  Uni<HumanTask> find(WorkspaceId workspace, TaskId id);

  Uni<List<HumanTask>> ofRun(WorkspaceId workspace, RunId run);

  Uni<HumanTask> create(WorkspaceId workspace, Change<HumanTask> creation,
      CommandContext context);

  Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /**
   * NOTE: sem {@code state}, todos os estados; sem {@code board}, o workspace
   * inteiro; {@code cursor} é {@code null} na primeira página.
   */
  record Listing(Optional<TaskState> state, Optional<BoardId> board,
      String cursor, int limit) {

    public Listing {
      Objects.requireNonNull(state, "state");
      Objects.requireNonNull(board, "board");
    }
  }

  record Results(List<HumanTask> tasks, String nextCursor) {

    public Results {
      tasks = List.copyOf(tasks);
    }
  }
}
