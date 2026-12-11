package dev.playground.task.core.domain.model;

import dev.playground.task.core.TaskError;
import dev.playground.task.core.domain.model.TaskFact.TaskBlocked;
import dev.playground.task.core.domain.model.TaskFact.TaskClosed;
import dev.playground.task.core.domain.model.TaskFact.TaskDecided;
import dev.playground.task.core.domain.model.TaskFact.TaskOpened;
import dev.playground.task.core.domain.model.TaskFact.TaskReleased;
import dev.playground.task.core.domain.model.TaskFact.TaskReopened;
import dev.playground.task.core.domain.model.TaskFact.TaskSuperseded;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A tarefa humana mínima de uma etapa de execução (ADR 0030 e ADR 0040):
 * aberta à decisão, bloqueada pela pausa, decidida, superada ou fechada.
 *
 * <p>
 * NOTE: a decisão passa por duas barreiras aqui: a tarefa aberta e não
 * bloqueada. A decisão concorrente perde com {@code task_closed} (quem grava
 * depois relê a tarefa já decidida) e a tarefa bloqueada recusa com
 * {@code run_paused}. O workflow é a guarda final; a recusa dele devolve a
 * tarefa à decisão (pausa ou decisão que não cabe na etapa, com o texto em
 * {@code rejection}) ou a supera. As mensagens da execução que chegam
 * repetidas, fora de ordem ou depois do fim não mudam nada.
 */
public record HumanTask(TaskId id, WorkspaceId workspace, RunId run,
    ActivationId activation, CardId card, BoardId board, ProcessRef process,
    String step, String stepName, TaskForm form, TaskState state,
    RunPause runPause, Optional<Decided> decided, Instant openedAt,
    Revision revision, Optional<String> rejection) {

  private static final String PAUSED = "A execução está pausada; a tarefa"
      + " não aceita decisão agora.";
  private static final String NOT_OPEN = "A tarefa já foi decidida ou"
      + " fechada.";
  private static final String REFUSED = "O processo recusou a decisão:"
      + " decida a etapa de novo.";

  public HumanTask {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(run, "run");
    Objects.requireNonNull(activation, "activation");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(process, "process");
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(form, "form");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(runPause, "runPause");
    Objects.requireNonNull(decided, "decided");
    Objects.requireNonNull(openedAt, "openedAt");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(rejection, "rejection");
    if (state == TaskState.DECIDED && decided.isEmpty()) {
      throw new IllegalArgumentException(
          "a tarefa decidida guarda a decisão: " + id.value());
    }
  }

  /** A tarefa sem recusa do processo à vista da pessoa. */
  public HumanTask(TaskId id, WorkspaceId workspace, RunId run,
      ActivationId activation, CardId card, BoardId board, ProcessRef process,
      String step, String stepName, TaskForm form, TaskState state,
      RunPause runPause, Optional<Decided> decided, Instant openedAt,
      Revision revision) {
    this(id, workspace, run, activation, card, board, process, step, stepName,
        form, state, runPause, decided, openedAt, revision, Optional.empty());
  }

  /** Abre a tarefa que a execução pediu, aberta à decisão. */
  public static Change<HumanTask> open(TaskDispatch dispatch, Authorship by) {
    HumanTask task = new HumanTask(dispatch.task(), dispatch.workspace(),
        dispatch.run(), dispatch.activation(), dispatch.card(),
        dispatch.board(), dispatch.process(), dispatch.step(),
        dispatch.stepName(), dispatch.form(), TaskState.OPEN,
        RunPause.unknown(), Optional.empty(), by.at(), Revision.unsaved());
    TaskOpened opened = new TaskOpened(by.occurrence(task.id.value()),
        task.run.value(), task.activation.value(), task.card.value(),
        task.board.value(), task.process.processId(),
        task.process.version(), task.step, task.stepName);
    return Change.of(task, opened);
  }

  /**
   * Decide a etapa: a tarefa precisa estar aberta e a decisão precisa caber
   * na etapa; o {@code task.decided.v1} leva a decisão ao workflow. A exceção
   * não interruptiva acionada deixa a tarefa aberta, porque a etapa continua
   * à espera da decisão.
   */
  public Change<HumanTask> decide(TaskDecision decision, Authorship by) {
    if (state == TaskState.BLOCKED) {
      throw TaskError.runPaused(PAUSED);
    }
    if (state != TaskState.OPEN) {
      throw TaskError.taskClosed(NOT_OPEN);
    }
    form.check(decision);
    Decided made = new Decided(decision, by.actor(), by.at());
    boolean endsStep = form.endsStep(decision);
    Optional<Boolean> interrupting = Optional.empty();
    if (decision.action() == TaskDecision.Action.RAISE) {
      interrupting = Optional.of(endsStep);
    }
    TaskDecided fact = new TaskDecided(occurrence(by), run.value(),
        activation.value(), step, decision.action().value(), decision.exits(),
        decision.values(), decision.note(), decision.exception(),
        interrupting);
    TaskState next = endsStep ? TaskState.DECIDED : TaskState.OPEN;
    return Change.of(with(next, runPause, Optional.of(made), Optional.empty()),
        fact);
  }

  /**
   * Conclui a tarefa a pedido do {@code board}, porque o cartão filho que
   * executava a etapa da execução {@code from} chegou à coluna de conclusão;
   * a tarefa que já não está aberta, ou de outra execução, fica como está.
   */
  public Change<HumanTask> completeForChild(RunId from, String childTitle,
      Authorship by) {
    if (state != TaskState.OPEN || !run.equals(from)) {
      return Change.none(this);
    }
    TaskDecision completion = new TaskDecision(TaskDecision.Action.COMPLETE,
        List.of(), Map.of(),
        Optional.of("Concluída pelo cartão filho " + childTitle + "."),
        Optional.empty());
    return decide(completion, by);
  }

  /**
   * A execução foi pausada: a tarefa aberta fica bloqueada, e a decidida
   * lembra a pausa, para voltar bloqueada se o workflow recusar a decisão.
   */
  public Change<HumanTask> block(long runVersion, Authorship by) {
    if (state.isFinal() || !runPause.isOlderThan(runVersion)) {
      return Change.none(this);
    }
    TaskState next = state;
    if (state == TaskState.OPEN) {
      next = TaskState.BLOCKED;
    }
    return Change.of(with(next, new RunPause(true, runVersion), decided,
        rejection), new TaskBlocked(occurrence(by), runVersion));
  }

  /** A execução foi retomada: a tarefa bloqueada volta a aceitar decisão. */
  public Change<HumanTask> release(long runVersion, Authorship by) {
    if (state.isFinal() || !runPause.isOlderThan(runVersion)) {
      return Change.none(this);
    }
    TaskState next = state;
    if (state == TaskState.BLOCKED) {
      next = TaskState.OPEN;
    }
    return Change.of(with(next, new RunPause(false, runVersion), decided,
        rejection), new TaskReleased(occurrence(by), runVersion));
  }

  /** A recusa do workflow sem texto para a pessoa. */
  public Change<HumanTask> rejectDecision(RejectionReason reason,
      Authorship by) {
    return rejectDecision(reason, Optional.empty(), by);
  }

  /**
   * O workflow recusou a decisão: pela pausa, a tarefa volta à decisão
   * (bloqueada enquanto a execução seguir pausada); pela decisão que não cabe
   * na etapa, também, com o texto da recusa (ou um genérico) à vista da
   * pessoa; pelo fim da execução ou pela etapa já resolvida, fica superada.
   */
  public Change<HumanTask> rejectDecision(RejectionReason reason,
      Optional<String> message, Authorship by) {
    if (state != TaskState.DECIDED) {
      return Change.none(this);
    }
    if (reason.reopens()) {
      TaskState back = TaskState.OPEN;
      if (runPause.paused()) {
        back = TaskState.BLOCKED;
      }
      Optional<String> shown = Optional.empty();
      if (reason == RejectionReason.INVALID_DECISION) {
        shown = Optional.of(message.filter(text -> !text.isBlank())
            .orElse(REFUSED));
      }
      return Change.of(with(back, runPause, Optional.empty(), shown),
          new TaskReopened(occurrence(by), back.value(), reason.value(),
              shown));
    }
    return Change.of(with(TaskState.SUPERSEDED, runPause, decided, rejection),
        new TaskSuperseded(occurrence(by), reason.value()));
  }

  /**
   * A etapa fechou sem a decisão da pessoa ({@code task.withdrawn.v1}): a
   * tarefa que ainda não é final fica superada; a de outra execução ou
   * ativação fica como está.
   */
  public Change<HumanTask> withdraw(RunId from, ActivationId closed,
      WithdrawalReason reason, Authorship by) {
    boolean same = run.equals(from) && activation.equals(closed);
    if (state.isFinal() || !same) {
      return Change.none(this);
    }
    return Change.of(with(TaskState.SUPERSEDED, runPause, decided, rejection),
        new TaskSuperseded(occurrence(by), reason.value()));
  }

  /** A execução terminou: a tarefa que não é final fecha. */
  public Change<HumanTask> close(Authorship by) {
    if (state.isFinal()) {
      return Change.none(this);
    }
    return Change.of(with(TaskState.CLOSED, runPause, decided, rejection),
        new TaskClosed(occurrence(by)));
  }

  private Occurrence occurrence(Authorship by) {
    return by.occurrence(id.value());
  }

  private HumanTask with(TaskState next, RunPause pause,
      Optional<Decided> decision, Optional<String> shown) {
    return new HumanTask(id, workspace, run, activation, card, board, process,
        step, stepName, form, next, pause, decision, openedAt, revision,
        shown);
  }
}
