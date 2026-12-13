package dev.playground.run.core.domain.model;

import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.DecisionVerdict.Rejected;
import dev.playground.run.core.domain.model.EngineState.Closed;
import dev.playground.run.core.domain.model.EngineState.Paused;
import dev.playground.run.core.domain.model.EngineState.Running;
import dev.playground.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.playground.run.core.domain.model.InterpreterEffect.Finished;
import dev.playground.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.playground.run.core.domain.model.InterpreterEffect.MilestoneSettled;
import dev.playground.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.playground.run.core.domain.model.InterpreterEffect.StepWithdrawn;
import dev.playground.run.core.domain.model.Intervention.Kind;
import dev.playground.run.core.domain.model.RunFact.CancellationRequested;
import dev.playground.run.core.domain.model.RunFact.DecisionRejected;
import dev.playground.run.core.domain.model.RunFact.MilestoneRequested;
import dev.playground.run.core.domain.model.RunFact.PauseRequested;
import dev.playground.run.core.domain.model.RunFact.ResumeRequested;
import dev.playground.run.core.domain.model.RunFact.RunClosed;
import dev.playground.run.core.domain.model.RunFact.RunPaused;
import dev.playground.run.core.domain.model.RunFact.RunResumed;
import dev.playground.run.core.domain.model.RunFact.RunStarted;
import dev.playground.run.core.domain.model.RunFact.StepDecided;
import dev.playground.run.core.domain.model.RunFact.TaskDispatched;
import dev.playground.run.core.domain.model.RunFact.TaskWithdrawn;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A execução de um processo para um cartão (ADR 0030 e ADR 0040): a projeção
 * que a API lê e que o workflow mantém, com o ciclo de vida, as etapas em
 * curso, o estado e os dados de cada etapa, o pedido de intervenção que o
 * motor ainda não cumpriu e o encerramento.
 *
 * <p>
 * NOTE: {@code cardAssignee} é o responsável do cartão no pedido de início,
 * que o workflow usa nas etapas atribuídas ao responsável do cartão; a troca
 * do responsável depois do início não chega à execução.
 *
 * <p>
 * NOTE: cada ciclo de vida admite um só pedido pendente: a ativa espera a
 * pausa, a pausada espera a retomada, a em cancelamento espera o cancelamento
 * e a encerrada não espera nada.
 *
 * <p>
 * NOTE: o motor é a verdade. A execução recebe o que o workflow fez (efeitos
 * do interpretador e estado do motor) e só recusa, com código próprio, o
 * pedido de uma pessoa que o ciclo de vida não comporta. O efeito repetido, ou
 * que chega depois do encerramento, não muda nada, para a atividade não
 * tentar de novo sem fim; o reconciliador do worker corrige a divergência.
 */
public record ProcessRun(RunId id, WorkspaceId workspace, CardId card,
    BoardId board, ProcessRef process, Optional<String> processName,
    BindingRef binding, List<String> milestones, Trigger trigger,
    Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
    Lifecycle lifecycle,
    List<Activation> activations, Optional<StepStates> steps,
    Optional<Intervention> pending, Optional<Closing> closing,
    Revision revision) {

  private static final String VERSION_MISSING = "A versão publicada do"
      + " processo não foi encontrada.";
  private static final String VERSION_INACTIVE = "A versão publicada do"
      + " processo está desativada.";
  private static final String ALREADY_CLOSED = "A execução já foi"
      + " encerrada.";
  private static final String BEING_CANCELLED = "A execução está sendo"
      + " cancelada.";
  private static final String ALREADY_PAUSED = "A execução já está pausada.";
  private static final String NOT_PAUSED = "A execução não está pausada.";

  public ProcessRun {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(process, "process");
    Objects.requireNonNull(processName, "processName");
    Objects.requireNonNull(binding, "binding");
    milestones = List.copyOf(milestones);
    Objects.requireNonNull(trigger, "trigger");
    Objects.requireNonNull(cardAssignee, "cardAssignee");
    Objects.requireNonNull(startedBy, "startedBy");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(lifecycle, "lifecycle");
    activations = List.copyOf(activations);
    Objects.requireNonNull(steps, "steps");
    Objects.requireNonNull(pending, "pending");
    Objects.requireNonNull(closing, "closing");
    Objects.requireNonNull(revision, "revision");
    if (closing.isPresent() != (lifecycle == Lifecycle.CLOSED)) {
      throw new IllegalArgumentException(
          "só a execução encerrada tem encerramento: " + id.value());
    }
    Optional<Kind> awaited = pending.map(Intervention::kind);
    if (awaited.isPresent() && !awaited.equals(requestAwaitedIn(lifecycle))) {
      throw new IllegalArgumentException(
          "o pedido pendente não cabe no ciclo de vida: " + id.value());
    }
  }

  /**
   * Registra a execução que o {@code board} reservou. Sem a versão publicada,
   * ou com ela desativada, a execução já nasce encerrada com falha e o motivo,
   * para o cartão mostrar a falha e liberar a reserva (ADR 0030).
   */
  public static Change<ProcessRun> start(StartRequest request,
      Optional<PublishedVersion> version, Authorship by) {
    ProcessRun run = new ProcessRun(request.run(), request.workspace(),
        request.card(), request.board(), request.process(),
        version.map(PublishedVersion::processName), request.binding(),
        request.milestones(), request.trigger(), request.cardAssignee(),
        by.actor(), by.at(),
        Lifecycle.ACTIVE, List.of(), Optional.empty(), Optional.empty(),
        Optional.empty(), Revision.unsaved());
    RunStarted started = new RunStarted(by.occurrence(run.id.value()),
        run.card.value(), run.board.value(), run.process.processId(),
        run.process.version(), run.binding.key(), run.binding.version(),
        run.trigger.value());
    Change<ProcessRun> recorded = Change.of(run, started);
    Optional<String> refusal = startRefusal(version);
    if (refusal.isEmpty()) {
      return recorded;
    }
    return recorded.andThen(state -> state.close(Closing.Cause.FAILED,
        Optional.empty(), refusal, by.bySystem()));
  }

  private static Optional<String> startRefusal(
      Optional<PublishedVersion> version) {
    if (version.isEmpty()) {
      return Optional.of(VERSION_MISSING);
    }
    if (!version.get().active()) {
      return Optional.of(VERSION_INACTIVE);
    }
    return Optional.empty();
  }

  /** Projeta um efeito do interpretador que o workflow informou. */
  public Change<ProcessRun> project(InterpreterEffect effect, Authorship by) {
    return switch (effect) {
      case StepOpened opened -> openStep(opened, by);
      case DecisionTaken taken -> takeDecision(taken, by);
      case MilestoneReached reached -> reachMilestone(reached, by);
      case MilestoneSettled settled -> settleMilestone(settled, by);
      case StepWithdrawn withdrawn -> withdrawStep(withdrawn, by);
      case Finished(Outcome outcome) -> close(Closing.Cause.COMPLETED,
          Optional.of(outcome), Optional.empty(), by);
    };
  }

  /**
   * Guarda o estado e os dados de cada etapa que o workflow informou com os
   * efeitos de um passo. Sozinho não é mudança: vai gravado com os fatos do passo.
   *
   * <p>
   * NOTE: na execução encerrada, nenhuma etapa fica em curso nem em espera,
   * como as etapas em curso, que o encerramento esvazia.
   */
  public ProcessRun markSteps(StepStates marked) {
    Objects.requireNonNull(marked, "marked");
    StepStates kept = isClosed() ? marked.settled() : marked;
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle,
        activations, Optional.of(kept), pending, closing, revision);
  }

  /**
   * Põe a execução no estado que o motor informou: pausada, em andamento (a
   * retomada da pausada) ou encerrada. O fato sai assinado por quem fez o
   * pedido que o motor cumpriu.
   */
  public Change<ProcessRun> reconcile(EngineState state, Authorship by) {
    return switch (state) {
      case Running running -> resumed(by);
      case Paused paused -> paused(by);
      case Closed(Closing.Cause cause, Optional<Outcome> outcome, Optional<String> reason) ->
        close(cause, outcome, reason, by);
    };
  }

  /** Pede o cancelamento; a execução fica em cancelamento até o motor. */
  public Change<ProcessRun> requestCancellation(Optional<String> reason,
      Authorship by) {
    if (lifecycle == Lifecycle.CLOSED) {
      throw RunError.runClosed(ALREADY_CLOSED);
    }
    if (lifecycle == Lifecycle.CANCELLING) {
      return Change.none(this);
    }
    Intervention request = Intervention.of(Kind.CANCEL, reason, by);
    return Change.of(with(Lifecycle.CANCELLING, Optional.of(request)),
        new CancellationRequested(occurrence(by), request.reason()));
  }

  /** Pede a pausa; a execução segue ativa até o motor pausar. */
  public Change<ProcessRun> requestPause(Optional<String> reason,
      Authorship by) {
    requireNotClosing();
    if (lifecycle == Lifecycle.PAUSED) {
      throw RunError.runPaused(ALREADY_PAUSED);
    }
    if (awaits(Kind.PAUSE)) {
      return Change.none(this);
    }
    Intervention request = Intervention.of(Kind.PAUSE, reason, by);
    return Change.of(with(lifecycle, Optional.of(request)),
        new PauseRequested(occurrence(by), request.reason()));
  }

  /** Pede a retomada; a execução segue pausada até o motor retomar. */
  public Change<ProcessRun> requestResumption(Optional<String> reason,
      Authorship by) {
    requireNotClosing();
    if (lifecycle == Lifecycle.ACTIVE) {
      throw RunError.runNotPaused(NOT_PAUSED);
    }
    if (awaits(Kind.RESUME)) {
      return Change.none(this);
    }
    Intervention request = Intervention.of(Kind.RESUME, reason, by);
    return Change.of(with(lifecycle, Optional.of(request)),
        new ResumeRequested(occurrence(by), request.reason()));
  }

  /**
   * Registra que o motor recusou a decisão de uma tarefa, com o motivo e, na
   * decisão que não serve à etapa, a frase do interpretador.
   */
  public Change<ProcessRun> rejectDecision(TaskId task, Rejected rejected,
      Authorship by) {
    return Change.of(this, new DecisionRejected(occurrence(by), task.value(),
        rejected.reason().value(), rejected.message()));
  }

  /** Há um pedido desse tipo gravado e ainda não cumprido pelo motor. */
  public boolean awaits(Kind kind) {
    return pending.filter(request -> request.kind() == kind).isPresent();
  }

  /** Alguma etapa em curso espera a resposta do {@code board} a esse marco. */
  public boolean awaitsMilestone(String milestone) {
    for (Activation activation : activations) {
      if (activation.awaits(milestone)) {
        return true;
      }
    }
    return false;
  }

  public Optional<Activation> activation(ActivationId activationId) {
    for (Activation activation : activations) {
      if (activation.id().equals(activationId)) {
        return Optional.of(activation);
      }
    }
    return Optional.empty();
  }

  public boolean isClosed() {
    return lifecycle == Lifecycle.CLOSED;
  }

  private Change<ProcessRun> openStep(StepOpened opened, Authorship by) {
    if (isClosed() || activation(opened.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofPerson(opened.activation(),
        opened.step(), opened.stepName(), opened.form().item());
    TaskDispatched dispatched = new TaskDispatched(occurrence(by),
        TaskId.of(id, opened.activation()).value(),
        opened.activation().value(), card.value(), board.value(),
        process.processId(), process.version(), opened.step(),
        opened.stepName(), opened.form(), opened.assignee(), opened.dueAt());
    return Change.of(withActivations(adding(waiting)), dispatched);
  }

  private Change<ProcessRun> takeDecision(DecisionTaken taken,
      Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    Optional<ActivationId> resolved = taken.activation();
    if (resolved.isPresent() && activation(resolved.get()).isEmpty()) {
      return Change.none(this);
    }
    List<Activation> remaining = resolved.map(this::without)
        .orElse(activations);
    StepDecided decided = new StepDecided(occurrence(by),
        resolved.map(ActivationId::value), taken.step(), taken.stepName(),
        taken.exits());
    return Change.of(withActivations(remaining), decided);
  }

  private Change<ProcessRun> reachMilestone(MilestoneReached reached,
      Authorship by) {
    boolean linked = milestones.contains(reached.milestone());
    if (isClosed() || !linked
        || activation(reached.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofMilestone(reached.activation(),
        reached.step(), reached.stepName(), reached.milestone());
    MilestoneRequested requested = new MilestoneRequested(occurrence(by),
        reached.activation().value(), card.value(), board.value(),
        reached.milestone());
    return Change.of(withActivations(adding(waiting)), requested);
  }

  private Change<ProcessRun> settleMilestone(MilestoneSettled settled,
      Authorship by) {
    Optional<String> milestone = activation(settled.activation())
        .flatMap(Activation::milestone);
    if (milestone.isEmpty()) {
      return Change.none(this);
    }
    MilestoneResult answer = settled.answer();
    RunFact.MilestoneSettled fact = new RunFact.MilestoneSettled(
        occurrence(by), settled.activation().value(), milestone.get(),
        answer.result().value(), answer.columnId(), answer.reason());
    return Change.of(withActivations(without(settled.activation())), fact);
  }

  /**
   * Tira a etapa da pessoa que saiu sem a decisão dela e avisa o
   * {@code task}, que supera a tarefa ({@code task.withdrawn.v1}).
   */
  private Change<ProcessRun> withdrawStep(StepWithdrawn withdrawn,
      Authorship by) {
    boolean waitsForPerson = activation(withdrawn.activation())
        .filter(found -> found.waiting() == Activation.Waiting.PERSON)
        .isPresent();
    if (isClosed() || !waitsForPerson) {
      return Change.none(this);
    }
    TaskWithdrawn fact = new TaskWithdrawn(occurrence(by),
        TaskId.of(id, withdrawn.activation()).value(),
        withdrawn.activation().value(), withdrawn.reason().value());
    return Change.of(withActivations(without(withdrawn.activation())), fact);
  }

  private Change<ProcessRun> paused(Authorship by) {
    if (lifecycle != Lifecycle.ACTIVE) {
      return Change.none(this);
    }
    Authorship author = requestedBy(by);
    return Change.of(with(Lifecycle.PAUSED, Optional.empty()),
        new RunPaused(occurrence(author)));
  }

  private Change<ProcessRun> resumed(Authorship by) {
    if (lifecycle != Lifecycle.PAUSED) {
      return Change.none(this);
    }
    Authorship author = requestedBy(by);
    return Change.of(with(Lifecycle.ACTIVE, Optional.empty()),
        new RunResumed(occurrence(author)));
  }

  /**
   * Encerra a execução, sem etapas em curso nem pedido pendente. O
   * cancelamento que o motor cumpriu sai assinado por quem pediu, com o motivo
   * que a pessoa deu quando o motor não traz outro.
   */
  private Change<ProcessRun> close(Closing.Cause cause,
      Optional<Outcome> outcome, Optional<String> reason, Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    Optional<Intervention> cancellation = pending
        .filter(request -> request.kind() == Kind.CANCEL
            && cause == Closing.Cause.CANCELLED);
    Authorship author = cancellation.map(by::onBehalfOf).orElse(by);
    Optional<String> why = Texts.optional(reason)
        .or(() -> cancellation.flatMap(Intervention::reason));
    Closing closed = new Closing(cause, outcome, why, by.at());
    ProcessRun run = new ProcessRun(id, workspace, card, board, process,
        processName, binding, milestones, trigger, cardAssignee, startedBy,
        startedAt,
        Lifecycle.CLOSED, List.of(), steps.map(StepStates::settled),
        Optional.empty(), Optional.of(closed), revision);
    RunClosed fact = new RunClosed(occurrence(author), card.value(),
        board.value(), cause.value(), outcome, closed.reason());
    return Change.of(run, fact);
  }

  private void requireNotClosing() {
    if (lifecycle == Lifecycle.CLOSED) {
      throw RunError.runClosed(ALREADY_CLOSED);
    }
    if (lifecycle == Lifecycle.CANCELLING) {
      throw RunError.runClosed(BEING_CANCELLED);
    }
  }

  /** Quem fez o pedido que o motor cumpriu; sem pedido, quem informou. */
  private Authorship requestedBy(Authorship by) {
    return pending.map(by::onBehalfOf).orElse(by);
  }

  /** O único pedido que cabe em cada ciclo de vida. */
  private static Optional<Kind> requestAwaitedIn(Lifecycle lifecycle) {
    return switch (lifecycle) {
      case ACTIVE -> Optional.of(Kind.PAUSE);
      case PAUSED -> Optional.of(Kind.RESUME);
      case CANCELLING -> Optional.of(Kind.CANCEL);
      case CLOSED -> Optional.empty();
    };
  }

  private Occurrence occurrence(Authorship by) {
    return by.occurrence(id.value());
  }

  private ProcessRun with(Lifecycle next, Optional<Intervention> request) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt, next,
        activations,
        steps, request, closing, revision);
  }

  private ProcessRun withActivations(List<Activation> next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, next,
        steps, pending, closing, revision);
  }

  private List<Activation> adding(Activation activation) {
    List<Activation> next = new ArrayList<>(activations);
    next.add(activation);
    return next;
  }

  private List<Activation> without(ActivationId activationId) {
    List<Activation> next = new ArrayList<>();
    for (Activation activation : activations) {
      if (!activation.id().equals(activationId)) {
        next.add(activation);
      }
    }
    return next;
  }
}
