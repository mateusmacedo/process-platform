package dev.processplatform.task.core.domain.port.out;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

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
 * inválida. {@code assigned} emite, na mesma ordem e com as mesmas páginas, as
 * tarefas que têm algum dos responsáveis pedidos entre os candidatos, cada uma
 * uma vez só, e a página pode vir com menos de {@code limit}. As duas listas
 * são eventuais: a tarefa gravada agora pode demorar a aparecer. Os candidatos
 * e quem assumiu a tarefa são gravados pelo {@code save}, com a mesma condição
 * de revisão.
 *
 * <p>
 * NOTE: {@code runStatus} emite, com leitura forte, o que se sabe do controle
 * da execução, ou {@link RunStatus#unknown} quando nenhum controle chegou;
 * {@code saveRunStatus} o grava com o registro da chave do contexto numa só
 * transação, emite o registro com a revisão nova e falha com {@code conflict}
 * quando a revisão lida já não é a gravada. {@code create} grava também a
 * condição de o controle da execução ainda ser o de {@code runSeen}, a revisão
 * lida antes de abrir: a pausa ou o encerramento gravados nesse meio fazem a
 * criação falhar com {@code conflict}, e a abertura lê de novo.
 *
 * <p>
 * NOTE: os dados do processo entram só no {@code create}, na mesma transação da
 * tarefa, e não mudam mais. A tarefa não os traz em nenhuma leitura:
 * {@code processData} os emite, com leitura forte, ou {@link ProcessData#NONE}
 * quando a tarefa não os tem.
 */
public interface Tasks extends WriteDisputes {

  Uni<HumanTask> find(WorkspaceId workspace, TaskId id);

  Uni<List<HumanTask>> ofRun(WorkspaceId workspace, RunId run);

  Uni<RunStatus> runStatus(WorkspaceId workspace, RunId run);

  Uni<RunStatus> saveRunStatus(WorkspaceId workspace, RunStatus status,
      CommandContext context);

  Uni<HumanTask> create(WorkspaceId workspace, Change<HumanTask> creation,
      ProcessData data, RunStatus runSeen, CommandContext context);

  Uni<ProcessData> processData(WorkspaceId workspace, TaskId id);

  Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  Uni<Results> assigned(WorkspaceId workspace, AssigneeListing listing);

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

  /**
   * NOTE: as tarefas de cada responsável de {@code assignees}, num estado ou
   * em todos; {@code cursor} é {@code null} na primeira página. O cursor
   * guarda até onde cada responsável já foi lido: o responsável que entra
   * numa página seguinte (o papel ou o agrupamento ganho entre duas leituras)
   * começa do início, e a tarefa que outro responsável já entregou pode voltar
   * por ele; o que sai é esquecido.
   */
  record AssigneeListing(Set<TaskAssignee> assignees,
      Optional<TaskState> state, String cursor, int limit) {

    public AssigneeListing {
      assignees = Set.copyOf(assignees);
      Objects.requireNonNull(state, "state");
      if (assignees.isEmpty()) {
        throw new IllegalArgumentException(
            "a lista por responsável precisa de ao menos um responsável");
      }
    }
  }

  record Results(List<HumanTask> tasks, String nextCursor) {

    public Results {
      tasks = List.copyOf(tasks);
    }
  }
}
