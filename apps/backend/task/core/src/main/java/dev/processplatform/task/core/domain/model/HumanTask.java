package dev.processplatform.task.core.domain.model;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.TaskFact.TaskAssigned;
import dev.processplatform.task.core.domain.model.TaskFact.TaskBlocked;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClaimed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskClosed;
import dev.processplatform.task.core.domain.model.TaskFact.TaskDecided;
import dev.processplatform.task.core.domain.model.TaskFact.TaskExpired;
import dev.processplatform.task.core.domain.model.TaskFact.TaskInherited;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskPrioritized;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReleased;
import dev.processplatform.task.core.domain.model.TaskFact.TaskReopened;
import dev.processplatform.task.core.domain.model.TaskFact.TaskSuperseded;
import dev.processplatform.task.core.domain.model.TaskFact.TaskUnclaimed;

/**
 * A tarefa humana de uma etapa de execução (ADR 0030 e ADR 0040): aberta à
 * decisão, bloqueada pela pausa, decidida, superada, fechada ou vencida, com
 * os candidatos (quem pode assumi-la), quem a assumiu, o prazo e a prioridade.
 *
 * <p>
 * NOTE: a decisão da pessoa confere, nesta ordem, o que não muda mais e depois
 * o que pode mudar: o estado final ou decidido ({@code task_expired},
 * {@code task_superseded}, {@code task_closed}), o prazo vencido
 * ({@code task_expired}), quem responde pela tarefa ({@code not_assignee}), a
 * pausa ({@code run_paused}) e o formulário ({@code invalid_input}). A decisão
 * concorrente perde com {@code task_closed} (quem grava depois relê a tarefa
 * já decidida). O workflow é a guarda final; a recusa dele devolve a tarefa à
 * decisão (pausa ou decisão que não cabe na etapa, com o texto em
 * {@code rejection}) ou a supera. As mensagens da execução que chegam
 * repetidas, fora de ordem ou depois do fim não mudam nada.
 */
public record HumanTask(TaskId id, WorkspaceId workspace, RunId run,
    ActivationId activation, CardId card, BoardId board, ProcessRef process,
    String step, String stepName, TaskForm form, TaskState state,
    RunPause runPause, Optional<Decided> decided, Instant openedAt,
    Revision revision, Optional<String> rejection, TaskCandidates candidates,
    Optional<TaskClaim> claim, Optional<Instant> dueAt,
    Optional<TaskId> successor, boolean handedOver, TaskPriority priority) {

  private static final String MIGRATED_REASON = "migrated";
  private static final String MIGRATED = "A execução foi migrada para outra"
      + " versão; a tarefa foi substituída pela tarefa da execução nova.";
  private static final String PAUSED = "A execução está pausada; a tarefa"
      + " não aceita decisão agora.";
  private static final String NOT_OPEN = "A tarefa já foi decidida ou"
      + " fechada.";
  private static final String SUPERSEDED = "A etapa desta tarefa já foi"
      + " resolvida sem ela.";
  private static final String EXPIRED = "O prazo desta tarefa venceu.";
  private static final String REFUSED = "O processo recusou a decisão:"
      + " decida a etapa de novo.";
  private static final String NOT_ELIGIBLE = "Você não responde por esta"
      + " tarefa.";
  private static final String CLAIMED_BY_OTHER = "Outra pessoa já assumiu"
      + " esta tarefa.";
  private static final String ONLY_THE_CLAIMANT = "Só quem assumiu a tarefa"
      + " pode devolvê-la.";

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
    Objects.requireNonNull(candidates, "candidates");
    Objects.requireNonNull(claim, "claim");
    Objects.requireNonNull(dueAt, "dueAt");
    Objects.requireNonNull(successor, "successor");
    Objects.requireNonNull(priority, "priority");
    if (state == TaskState.DECIDED && decided.isEmpty()) {
      throw new IllegalArgumentException(
          "a tarefa decidida guarda a decisão: " + id.value());
    }
  }

  /**
   * A tarefa que ainda não foi superada por migração de versão, com a
   * prioridade padrão.
   */
  public HumanTask(TaskId id, WorkspaceId workspace, RunId run,
      ActivationId activation, CardId card, BoardId board, ProcessRef process,
      String step, String stepName, TaskForm form, TaskState state,
      RunPause runPause, Optional<Decided> decided, Instant openedAt,
      Revision revision, Optional<String> rejection, TaskCandidates candidates,
      Optional<TaskClaim> claim, Optional<Instant> dueAt) {
    this(id, workspace, run, activation, card, board, process, step, stepName,
        form, state, runPause, decided, openedAt, revision, rejection,
        candidates, claim, dueAt, Optional.empty(), false,
        TaskPriority.DEFAULT);
  }

  /** A tarefa de qualquer membro, sem quem a assumiu e sem prazo. */
  public HumanTask(TaskId id, WorkspaceId workspace, RunId run,
      ActivationId activation, CardId card, BoardId board, ProcessRef process,
      String step, String stepName, TaskForm form, TaskState state,
      RunPause runPause, Optional<Decided> decided, Instant openedAt,
      Revision revision, Optional<String> rejection) {
    this(id, workspace, run, activation, card, board, process, step, stepName,
        form, state, runPause, decided, openedAt, revision, rejection,
        TaskCandidates.anyone(), Optional.empty(), Optional.empty());
  }

  /** A tarefa de qualquer membro, sem recusa do processo à vista da pessoa. */
  public HumanTask(TaskId id, WorkspaceId workspace, RunId run,
      ActivationId activation, CardId card, BoardId board, ProcessRef process,
      String step, String stepName, TaskForm form, TaskState state,
      RunPause runPause, Optional<Decided> decided, Instant openedAt,
      Revision revision) {
    this(id, workspace, run, activation, card, board, process, step, stepName,
        form, state, runPause, decided, openedAt, revision, Optional.empty());
  }

  /**
   * Abre a tarefa que a execução pediu, sem pausa nem encerramento conhecidos
   * da execução.
   */
  public static Change<HumanTask> open(TaskDispatch dispatch, Authorship by) {
    return open(dispatch, RunStatus.unknown(dispatch.run()), by);
  }

  /**
   * Abre a tarefa que a execução pediu, com os candidatos e o prazo do pedido,
   * no estado que o controle já conhecido da execução daria a ela: fechada
   * (encerrada), bloqueada (pausada) ou aberta à decisão, com a revisão da
   * última pausa ou retomada.
   */
  public static Change<HumanTask> open(TaskDispatch dispatch, RunStatus status,
      Authorship by) {
    return open(dispatch, status, Optional.empty(), by);
  }

  /** Abre a tarefa; com a antiga da migração, herda dela os candidatos. */
  public static Change<HumanTask> open(TaskDispatch dispatch, RunStatus status,
      Optional<HumanTask> predecessor, Authorship by) {
    Optional<TaskId> successor = status.migratedTo()
        .map(run -> TaskId.of(run, dispatch.activation()));
    TaskState initial = successor.isPresent()
        ? TaskState.SUPERSEDED
        : TaskState.OPEN;
    HumanTask task = new HumanTask(dispatch.task(), dispatch.workspace(),
        dispatch.run(), dispatch.activation(), dispatch.card(),
        dispatch.board(), dispatch.process(), dispatch.step(),
        dispatch.stepName(), dispatch.form(), initial, status.pause(),
        Optional.empty(), by.at(), Revision.unsaved(), Optional.empty(),
        dispatch.candidates(), Optional.empty(),
        dispatch.dueAt(), successor, false, dispatch.priority());
    TaskOpened opened = new TaskOpened(task.occurrence(by), task.run.value(),
        task.activation.value(), task.card.value(), task.board.value(),
        task.process.processId(), task.process.version(), task.step,
        task.stepName, task.priority.value(),
        task.candidates.assignees().size());
    Change<HumanTask> opening = openingChange(task, status, opened, by);
    if (predecessor.isEmpty()) {
      return opening;
    }
    Change<HumanTask> inherited = opening.state()
        .inherit(predecessor.get(), by);
    return new Change<>(inherited.state(), concat(opening.facts(),
        inherited.facts()));
  }

  private static Change<HumanTask> openingChange(HumanTask task,
      RunStatus status, TaskOpened opened, Authorship by) {
    if (task.successor.isPresent()) {
      return new Change<>(task, List.of(opened, new TaskSuperseded(
          task.occurrence(by), MIGRATED_REASON,
          task.successor.map(TaskId::value))));
    }
    if (status.closed()) {
      return new Change<>(task.inState(TaskState.CLOSED),
          List.of(opened, new TaskClosed(task.occurrence(by))));
    }
    if (status.pause().paused()) {
      return new Change<>(task.inState(TaskState.BLOCKED), List.of(opened,
          new TaskBlocked(task.occurrence(by), status.pause().runVersion())));
    }
    return Change.of(task, opened);
  }

  private static List<TaskFact> concat(List<TaskFact> first,
      List<TaskFact> second) {
    List<TaskFact> all = new ArrayList<>(first);
    all.addAll(second);
    return all;
  }

  /** Herda da antiga os candidatos, a assunção, o prazo e a prioridade. */
  public Change<HumanTask> inherit(HumanTask predecessor, Authorship by) {
    if (state.isFinal() || state == TaskState.DECIDED || handedOver
        || claim.isPresent()) {
      return Change.none(this);
    }
    if (candidates.equals(predecessor.candidates)
        && claim.equals(predecessor.claim)
        && dueAt.equals(predecessor.dueAt)
        && priority.equals(predecessor.priority)) {
      return Change.none(this);
    }
    HumanTask next = new HumanTask(id, workspace, run, activation, card, board,
        process, step, stepName, form, state, runPause, decided, openedAt,
        revision, rejection, predecessor.candidates, predecessor.claim,
        predecessor.dueAt, successor, true, predecessor.priority);
    return Change.of(next, new TaskInherited(occurrence(by),
        predecessor.id.value(), predecessor.candidates.keys(),
        predecessor.priority.value()));
  }

  /** Supera a tarefa não final pela migração, com a sucessora. */
  public Change<HumanTask> supersededByMigration(TaskId successorTask,
      Authorship by) {
    if (state.isFinal()) {
      return Change.none(this);
    }
    HumanTask next = new HumanTask(id, workspace, run, activation, card, board,
        process, step, stepName, form, TaskState.SUPERSEDED, runPause, decided,
        openedAt, revision, rejection, candidates, claim, dueAt,
        Optional.of(successorTask), handedOver, priority);
    return Change.of(next, new TaskSuperseded(occurrence(by), MIGRATED_REASON,
        Optional.of(successorTask.value())));
  }

  /**
   * Diz se quem pede responde pela tarefa: algum dos candidatos é essa pessoa,
   * um dos papéis ou dos agrupamentos dela no workspace, ou qualquer membro.
   */
  public boolean isEligible(Caller caller) {
    return candidates.admit(caller);
  }

  /**
   * O dono efetivo da tarefa, o {@code actualOwner} da User Task: quem a
   * assumiu, inclusive ao decidir.
   */
  public Optional<PersonId> actualOwner() {
    return claim.map(TaskClaim::person);
  }

  /** O assunto calculado na abertura ou, sem ele, o nome da etapa. */
  public String subject() {
    return form.presentation().subject().orElse(stepName);
  }

  /** O {@code state} da atividade no ciclo de vida do BPMN. */
  public ActivityState activityState() {
    return ActivityState.of(state);
  }

  /** Recusa a mudança pedida sobre uma versão que já não é a gravada. */
  public void requireRevision(Revision read) {
    if (!revision.equals(read)) {
      throw TaskError.preconditionFailed(
          "A tarefa mudou desde a leitura. Recarregue e tente outra vez.");
    }
  }

  /** Vê a tarefa quem responde por ela ou quem distribui as tarefas. */
  public boolean isVisibleTo(Caller caller) {
    return caller.assigns() || isEligible(caller);
  }

  /**
   * Diz se o prazo da tarefa já venceu no instante dado.
   *
   * <p>
   * WHY: o prazo da tarefa avulsa só informa. Ela não tem caminho de
   * vencimento e segura o fim da execução: vencida, ninguém mais a
   * responderia.
   */
  public boolean isDue(Instant now) {
    return form.kind() != TaskForm.StepKind.AD_HOC
        && dueAt.filter(due -> !due.isAfter(now)).isPresent();
  }

  /**
   * A pessoa assume a tarefa aberta ou bloqueada pela pausa, se responde por
   * ela; assumir de novo a que já é dela não muda nada.
   */
  public Change<HumanTask> claim(Caller caller, Authorship by) {
    requireActionable();
    requireNotDue(by.at());
    if (!isEligible(caller)) {
      throw TaskError.notEligible(NOT_ELIGIBLE);
    }
    PersonId person = caller.person();
    if (claim.isPresent()) {
      if (claim.get().isOf(person)) {
        return Change.none(this);
      }
      throw TaskError.taskAlreadyClaimed(CLAIMED_BY_OTHER);
    }
    TaskClaim made = new TaskClaim(person, by.at());
    return Change.of(handledBy(candidates, Optional.of(made)),
        new TaskClaimed(occurrence(by)));
  }

  /**
   * Quem assumiu a tarefa a devolve, e ela volta a quem responde por ela; a
   * tarefa que ninguém assumiu fica como está.
   */
  public Change<HumanTask> releaseClaim(PersonId person, Authorship by) {
    if (claim.isEmpty()) {
      return Change.none(this);
    }
    if (!claim.get().isOf(person)) {
      throw TaskError.notAssignee(ONLY_THE_CLAIMANT);
    }
    requireActionable();
    return Change.of(handledBy(candidates, Optional.empty()),
        new TaskUnclaimed(occurrence(by)));
  }

  /**
   * Troca os candidatos e solta a tarefa de quem a tinha assumido; a tarefa
   * em estado final recusa com o erro do estado, e a que já tem esses
   * candidatos e está livre fica como está. A indicação diz ao menos um.
   */
  public Change<HumanTask> reassign(TaskCandidates next, Authorship by) {
    Objects.requireNonNull(next, "next").requireSomeone();
    if (state.isFinal()) {
      throw endedBy(state);
    }
    if (candidates.equals(next) && claim.isEmpty()) {
      return Change.none(this);
    }
    return Change.of(handledBy(next, Optional.empty()),
        new TaskAssigned(occurrence(by), next.keys(), candidates.keys()));
  }

  /**
   * Troca a prioridade; a tarefa em estado final recusa com o erro do estado,
   * e a que já tem essa prioridade fica como está.
   */
  public Change<HumanTask> prioritize(TaskPriority next, Authorship by) {
    Objects.requireNonNull(next, "next");
    if (state.isFinal()) {
      throw endedBy(state);
    }
    if (priority.equals(next)) {
      return Change.none(this);
    }
    return Change.of(prioritized(next),
        new TaskPrioritized(occurrence(by), next.value()));
  }

  /**
   * Recusa quem não pode decidir a tarefa agora: a que não está aberta, com o
   * prazo vencido ou pausada, e a pessoa que não responde por ela ou não a
   * assumiu quando outra assumiu.
   */
  public void requireDecidableBy(Caller caller, Instant now) {
    requireActionable();
    requireNotDue(now);
    if (!isEligible(caller)) {
      throw TaskError.notAssignee(NOT_ELIGIBLE);
    }
    if (claim.filter(held -> !held.isOf(caller.person())).isPresent()) {
      throw TaskError.notAssignee(CLAIMED_BY_OTHER);
    }
    requireNotPaused();
  }

  /**
   * Decide a etapa em nome da pessoa: além do que a decisão confere, a pessoa
   * precisa responder pela tarefa, livre ou assumida por ela; decidir assume
   * a tarefa.
   */
  public Change<HumanTask> decide(TaskDecision decision, Caller caller,
      Authorship by, ExpressionEngine expressions) {
    return decide(decision, caller, by, expressions, Map.of());
  }

  /**
   * A decisão com o veredito de cada campo que a etapa confere numa API
   * (ADR 0054). Recusa com {@code field_check_refused} o campo recusado e com
   * {@code field_check_unavailable} o que exige resposta e não a teve.
   */
  public Change<HumanTask> decide(TaskDecision decision, Caller caller,
      Authorship by, ExpressionEngine expressions,
      Map<String, FieldVerdict> verdicts) {
    requireDecidableBy(caller, by.at());
    return applied(decision, by, expressions, verdicts);
  }

  /**
   * As recusas de quem não pode decidir agora, inclusive a de execução
   * pausada.
   */
  public void requireAnswerableBy(Caller caller, Instant at) {
    requireDecidableBy(caller, at);
    requireNotPaused();
  }

  /**
   * Os campos a conferir antes de a decisão valer: depois das mesmas recusas
   * de {@link #decide}, para não chamar API por uma decisão que não passa.
   */
  public List<PendingCheck> checksFor(TaskDecision decision, Caller caller,
      Instant at, ExpressionEngine expressions) {
    requireAnswerableBy(caller, at);
    return form.pendingChecks(form.accept(decision, expressions));
  }

  /**
   * Decide a etapa sem conferir quem responde pela tarefa: o caminho do
   * cartão filho, em que o {@code board} conferiu a permissão. A tarefa
   * precisa estar aberta e no prazo, e a decisão precisa caber na etapa; o
   * {@code task.decided.v1} leva a decisão ao workflow. A exceção não
   * interruptiva acionada deixa a tarefa aberta, porque a etapa continua à
   * espera da decisão. A pessoa que decide fica como quem assumiu a tarefa.
   */
  public Change<HumanTask> decide(TaskDecision decision, Authorship by,
      ExpressionEngine expressions) {
    requireActionable();
    requireNotDue(by.at());
    return applied(decision, by, expressions, Map.of());
  }

  /**
   * Conclui a tarefa a pedido do {@code board}, porque o cartão filho que
   * executava a etapa da execução {@code from} chegou à coluna de conclusão;
   * a tarefa que já não está aberta, de outra execução ou com o prazo vencido
   * fica como está.
   */
  public Change<HumanTask> completeForChild(RunId from, String childTitle,
      Authorship by, ExpressionEngine expressions) {
    if (state != TaskState.OPEN || !run.equals(from) || isDue(by.at())) {
      return Change.none(this);
    }
    TaskDecision completion = new TaskDecision(TaskDecision.Action.COMPLETE,
        List.of(), Map.of(),
        Optional.of("Concluída pelo cartão filho " + childTitle + "."),
        Optional.empty());
    return decide(completion, by, expressions);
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
   * pessoa; pelo fim da execução ou pela etapa já resolvida, fica superada. A
   * tarefa que já não está decidida, como a vencida, fica como está.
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
   * A etapa fechou sem a decisão da pessoa ({@code task.withdrawn.v1}): pelo
   * prazo, a tarefa que ainda não é final fica vencida; pelos outros motivos,
   * superada. A de outra execução ou ativação fica como está.
   */
  public Change<HumanTask> withdraw(RunId from, ActivationId closed,
      WithdrawalReason reason, Authorship by) {
    boolean same = run.equals(from) && activation.equals(closed);
    if (state.isFinal() || !same) {
      return Change.none(this);
    }
    if (reason == WithdrawalReason.EXPIRED) {
      return Change.of(with(TaskState.EXPIRED, runPause, decided, rejection),
          new TaskExpired(occurrence(by)));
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

  /** O erro de quem tenta agir sobre a tarefa no estado final dado. */
  private TaskError endedBy(TaskState ended) {
    return switch (ended) {
      case EXPIRED -> TaskError.taskExpired(EXPIRED);
      case SUPERSEDED -> TaskError.taskSuperseded(
          successor.isPresent() ? MIGRATED : SUPERSEDED);
      default -> TaskError.taskClosed(NOT_OPEN);
    };
  }

  /** Só a tarefa aberta, ou bloqueada pela pausa, aceita a ação da pessoa. */
  private void requireActionable() {
    if (state.isFinal() || state == TaskState.DECIDED) {
      throw endedBy(state);
    }
  }

  private void requireNotPaused() {
    if (state == TaskState.BLOCKED) {
      throw TaskError.runPaused(PAUSED);
    }
  }

  private void requireNotDue(Instant now) {
    if (isDue(now)) {
      throw TaskError.taskExpired(EXPIRED);
    }
  }

  /**
   * NOTE: a decisão que vale é a que o formulário aceita, e não a pedida: o
   * valor de um campo oculto não fica no registro nem no evento (ADR 0019).
   */
  private Change<HumanTask> applied(TaskDecision requested, Authorship by,
      ExpressionEngine expressions, Map<String, FieldVerdict> verdicts) {
    requireNotPaused();
    TaskDecision decision = form.accept(requested, expressions);
    List<String> unchecked = FieldVerdicts
        .unchecked(form.pendingChecks(decision), verdicts);
    Decided made = new Decided(decision, by.actor(), by.at(), unchecked);
    boolean endsStep = form.endsStep(decision);
    Optional<Boolean> interrupting = Optional.empty();
    if (decision.action() == TaskDecision.Action.RAISE) {
      interrupting = Optional.of(endsStep);
    }
    TaskDecided fact = new TaskDecided(occurrence(by), run.value(),
        activation.value(), step, decision.action().value(), decision.exits(),
        decision.values(), decision.note(), decision.exception(),
        interrupting, unchecked);
    TaskState next = endsStep ? TaskState.DECIDED : TaskState.OPEN;
    return Change.of(with(next, runPause, Optional.of(made), Optional.empty())
        .handledBy(candidates, claimOf(by)), fact);
  }

  /**
   * WHY: decidir assume a tarefa; quem já a tinha assumido guarda o instante
   * em que assumiu, e o sistema não assume nada.
   */
  private Optional<TaskClaim> claimOf(Authorship by) {
    Optional<PersonId> person = by.actor().person();
    if (person.isEmpty() || claim.filter(held -> held.isOf(person.get()))
        .isPresent()) {
      return claim;
    }
    return Optional.of(new TaskClaim(person.get(), by.at()));
  }

  private Occurrence occurrence(Authorship by) {
    return by.occurrence(id.value());
  }

  private HumanTask inState(TaskState next) {
    return with(next, runPause, decided, rejection);
  }

  private HumanTask with(TaskState next, RunPause pause,
      Optional<Decided> decision, Optional<String> shown) {
    return new HumanTask(id, workspace, run, activation, card, board, process,
        step, stepName, form, next, pause, decision, openedAt, revision, shown,
        candidates, claim, dueAt, successor, handedOver, priority);
  }

  private HumanTask handledBy(TaskCandidates nextCandidates,
      Optional<TaskClaim> nextClaim) {
    return new HumanTask(id, workspace, run, activation, card, board, process,
        step, stepName, form, state, runPause, decided, openedAt, revision,
        rejection, nextCandidates, nextClaim, dueAt, successor, true,
        priority);
  }

  private HumanTask prioritized(TaskPriority next) {
    return new HumanTask(id, workspace, run, activation, card, board, process,
        step, stepName, form, state, runPause, decided, openedAt, revision,
        rejection, candidates, claim, dueAt, successor, true, next);
  }
}
