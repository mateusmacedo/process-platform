package dev.processplatform.board.adapters.out.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.TaskResolution;
import dev.processplatform.board.core.domain.model.TaskState;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Tasks;
import dev.processplatform.process.graph.domain.model.FormVisibility;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.RequestScoped;
import jakarta.ws.rs.WebApplicationException;

/**
 * A porta {@link Tasks} pelo REST do {@code task}, com o token de quem pede: a
 * tarefa que não existe vira {@code null}; a pessoa que não pode ler tarefas,
 * {@code forbidden}; qualquer outra falha (prazo, 5xx, rede, resposta sem os
 * campos da tarefa), {@code task_unavailable}, sem efeito.
 */
@RequestScoped
public class TaskServiceTasks implements Tasks {

  private static final Logger LOG = Logger.getLogger(TaskServiceTasks.class);
  private static final int FORBIDDEN = 403;
  private static final int NOT_FOUND = 404;

  private final TaskClient task;
  private final JsonWebToken token;
  private final ExpressionEngine expressions;

  TaskServiceTasks(@RestClient TaskClient task, JsonWebToken token,
      ExpressionEngine expressions) {
    this.task = task;
    this.token = token;
    this.expressions = expressions;
  }

  @Override
  public Uni<ProcessTask> find(WorkspaceId workspace, TaskId id) {
    return task.task("Bearer " + token.getRawToken(), workspace.value(),
        id.value()).map(found -> toTask(id, found))
        .onFailure(failure -> hasStatus(failure, NOT_FOUND)).recoverWithNull()
        .onFailure(failure -> hasStatus(failure, FORBIDDEN))
        .transform(failure -> BoardError.forbidden("Você não tem permissão"
            + " para ler as tarefas neste espaço de trabalho"))
        .onFailure(failure -> !(failure instanceof BoardError))
        .transform(failure -> unavailable(id, failure));
  }

  private ProcessTask toTask(TaskId id, TaskClient.Task found) {
    Optional<TaskState> state = TaskState.of(found.state());
    Optional<TaskResolution> resolution = TaskResolution
        .of(found.resolution());
    boolean complete = found.runId() != null && !found.runId().isBlank()
        && found.cardId() != null && !found.cardId().isBlank()
        && state.isPresent() && resolution.isPresent();
    if (!complete) {
      throw new IllegalStateException("a resposta do task não tem a execução,"
          + " o cartão, o estado ou a resolução da etapa");
    }
    return new ProcessTask(id, new RunId(found.runId()),
        new CardId(found.cardId()), found.stepName(), state.get(),
        resolution.get(), asksForAField(found.fields()));
  }

  /**
   * Diz se algum campo obrigatório aparece sem nenhuma resposta, como o
   * {@code task} confere quando o cartão filho conclui a etapa (ADR 0019).
   */
  private boolean asksForAField(List<TaskClient.Field> fields) {
    if (fields == null) {
      return false;
    }
    List<StepField> form = new ArrayList<>();
    for (TaskClient.Field field : fields) {
      if (field != null) {
        form.add(new StepField(field.id(), "", field.type(),
            field.required(), List.of(), field.key(), null, null,
            field.visibleWhen()));
      }
    }
    return FormVisibility.shown(form, Map.of(), expressions).stream()
        .anyMatch(StepField::required);
  }

  private static boolean hasStatus(Throwable failure, int status) {
    return failure instanceof WebApplicationException rejected
        && rejected.getResponse().getStatus() == status;
  }

  private static BoardError unavailable(TaskId id, Throwable failure) {
    LOG.warnf(failure, "Task service did not describe the task taskId=%s",
        id.value());
    return BoardError.taskUnavailable("O serviço de tarefas não respondeu."
        + " Tente de novo em instantes.");
  }
}
