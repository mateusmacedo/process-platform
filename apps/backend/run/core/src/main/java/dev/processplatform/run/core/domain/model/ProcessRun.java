package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.GroupSize;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.DecisionVerdict.Rejected;
import dev.processplatform.run.core.domain.model.EngineState.Closed;
import dev.processplatform.run.core.domain.model.EngineState.Paused;
import dev.processplatform.run.core.domain.model.EngineState.Running;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityCancelled;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityCompleted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ActivityStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.BoundariesArmed;
import dev.processplatform.run.core.domain.model.InterpreterEffect.BoundaryEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.BoundaryTriggered;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ChildClosed;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ChildStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CompensationCompleted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CompensationStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.CorrelationKeys;
import dev.processplatform.run.core.domain.model.InterpreterEffect.DecisionTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorPropagated;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ErrorThrown;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationPropagated;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationThrown;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EscalationUnresolved;
import dev.processplatform.run.core.domain.model.InterpreterEffect.EventRaceDecided;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentResolved;
import dev.processplatform.run.core.domain.model.InterpreterEffect.IncidentWithdrawn;
import dev.processplatform.run.core.domain.model.InterpreterEffect.InputsReceived;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageListeners;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageSent;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageWaitStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneReached;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MilestoneSettled;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RepetitionEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RouteEffect;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RunStartTaken;
import dev.processplatform.run.core.domain.model.InterpreterEffect.ScopeTerminated;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalCaught;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalListeners;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalThrown;
import dev.processplatform.run.core.domain.model.InterpreterEffect.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepWithdrawn;
import dev.processplatform.run.core.domain.model.InterpreterEffect.TimerStarted;
import dev.processplatform.run.core.domain.model.Intervention.Kind;
import dev.processplatform.run.core.domain.model.RunFact.CancellationRequested;
import dev.processplatform.run.core.domain.model.RunFact.DecisionRejected;
import dev.processplatform.run.core.domain.model.RunFact.MessageRejected;
import dev.processplatform.run.core.domain.model.RunFact.MessageRequested;
import dev.processplatform.run.core.domain.model.RunFact.MigrationAborted;
import dev.processplatform.run.core.domain.model.RunFact.MigrationRequested;
import dev.processplatform.run.core.domain.model.RunFact.MilestoneRequested;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.model.RunFact.ResumeRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;
import dev.processplatform.run.core.domain.model.RunFact.RunMigrated;
import dev.processplatform.run.core.domain.model.RunFact.RunPaused;
import dev.processplatform.run.core.domain.model.RunFact.RunResumed;
import dev.processplatform.run.core.domain.model.RunFact.RunStarted;
import dev.processplatform.run.core.domain.model.RunFact.SignalRejected;
import dev.processplatform.run.core.domain.model.RunFact.SignalRequested;
import dev.processplatform.run.core.domain.model.RunFact.StepDecided;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.RunFact.TaskWithdrawn;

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
 *
 * <p>
 * NOTE: {@code parent} só existe na execução filha (ADR 0043), que herda da
 * mãe o cartão, o quadro e o vínculo só para leitura e delegação, sem
 * reservar o cartão; pausar e retomar valem na mãe.
 *
 * <p>
 * NOTE: {@code correlationKeys} são os valores das chaves de correlação que a
 * execução já tem, cada um com o dono (ADR 0057); ficam depois do encerramento,
 * para a leitura e para a migração. A chave que ninguém preencheu não aparece.
 *
 * <p>
 * NOTE: {@code boundaries} são os eventos de borda que escutam agora pelas
 * atividades ativas, com o vencimento de cada um que é por tempo; o
 * encerramento as desarma.
 */
public record ProcessRun(RunId id, WorkspaceId workspace, CardId card,
    BoardId board, ProcessRef process, Optional<String> processName,
    BindingRef binding, List<String> milestones, Trigger trigger,
    Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
    Lifecycle lifecycle,
    List<Activation> activations, List<Incident> incidents,
    Optional<StepStates> steps,
    Optional<Intervention> pending, Optional<Closing> closing,
    Revision revision, Optional<ParentRun> parent, CausalChain chain,
    Optional<RunId> migratedFrom, Optional<RunId> migratedTo,
    SignalListening listening, MessageListening messages,
    List<RunKeyValue> correlationKeys, List<ArmedBoundary> boundaries,
    Optional<StartTaken> start) {

  private static final String VERSION_MISSING = "A versão publicada do"
      + " processo não foi encontrada.";
  private static final String VERSION_INACTIVE = "A versão publicada do"
      + " processo está desativada.";
  private static final String ALREADY_CLOSED = "A execução já foi"
      + " encerrada.";
  private static final String BEING_CANCELLED = "A execução está sendo"
      + " cancelada.";
  private static final String ALREADY_PAUSED = "A execução já está pausada.";
  private static final String ANOTHER_MIGRATION = "another_migration_open";
  private static final String NOT_PAUSED = "A execução não está pausada.";
  private static final String NOT_WAITING = "A etapa não espera esse sinal.";
  private static final String MESSAGE_NOT_AWAITED = "A etapa não espera essa"
      + " mensagem.";
  private static final String PAUSED = "A execução está pausada.";
  private static final String PAST_DUE_DATE = "O prazo da tarefa já passou.";
  private static final String NO_AD_HOC = "A tarefa avulsa já não está"
      + " aberta.";
  private static final String NO_INCIDENT = "O incidente não foi encontrado.";
  private static final String NOT_OPEN = "O incidente já foi resolvido.";
  private static final String NOT_ALLOWED = "O incidente não aceita essa"
      + " resolução.";
  private static final String EXIT_NEEDED = "Escolha a saída da etapa.";
  private static final String NO_EXIT = "Essa resolução não escolhe saída.";
  private static final String UNKNOWN_EXIT = "A etapa não tem essa saída.";
  private static final String NO_VALUES = "Só a confirmação leva valores.";
  private static final String NO_ERROR_VALUES = "A confirmação do erro sem"
      + " captura não leva valores.";
  private static final String NO_FILE = "A confirmação não recebe arquivo."
      + " Repita a etapa para reabrir a tarefa e enviar o arquivo nela.";
  private static final String NO_ASSIGNEE = "Só a reatribuição leva"
      + " responsável.";
  private static final String IS_CHILD = "Esta é uma execução filha: pausar e"
      + " retomar valem na execução mãe.";
  private static final String UNDO_PREFIX = "Desfazer: ";
  private static final String MIGRATION_IN_PROGRESS = "A execução está sendo"
      + " migrada.";
  private static final String HAS_PENDING_REQUEST = "A execução já tem um"
      + " pedido pendente.";
  private static final String NO_MIGRATION = "A execução não tem migração"
      + " pendente.";
  private static final String ALREADY_MIGRATED = "A execução já foi migrada"
      + " para outra execução.";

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
    incidents = List.copyOf(incidents);
    Objects.requireNonNull(steps, "steps");
    Objects.requireNonNull(pending, "pending");
    Objects.requireNonNull(closing, "closing");
    Objects.requireNonNull(revision, "revision");
    Objects.requireNonNull(parent, "parent");
    Objects.requireNonNull(chain, "chain");
    Objects.requireNonNull(migratedFrom, "migratedFrom");
    Objects.requireNonNull(migratedTo, "migratedTo");
    Objects.requireNonNull(listening, "listening");
    Objects.requireNonNull(messages, "messages");
    correlationKeys = List.copyOf(correlationKeys);
    boundaries = List.copyOf(boundaries);
    Objects.requireNonNull(start, "start");
    if (closing.isPresent() != (lifecycle == Lifecycle.CLOSED)) {
      throw new IllegalArgumentException(
          "só a execução encerrada tem encerramento: " + id.value());
    }
    if (pending.isPresent() && !pendingFits(pending.get().kind(), lifecycle)) {
      throw new IllegalArgumentException(
          "o pedido pendente não cabe no ciclo de vida: " + id.value());
    }
  }

  /** A execução que ninguém disse por qual Início começou. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent, CausalChain chain,
      Optional<RunId> migratedFrom, Optional<RunId> migratedTo,
      SignalListening listening, MessageListening messages,
      List<RunKeyValue> correlationKeys, List<ArmedBoundary> boundaries) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        chain, migratedFrom, migratedTo, listening, messages, correlationKeys,
        boundaries, Optional.empty());
  }

  /** A execução sem borda armada, na forma de antes delas. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent, CausalChain chain,
      Optional<RunId> migratedFrom, Optional<RunId> migratedTo,
      SignalListening listening, MessageListening messages,
      List<RunKeyValue> correlationKeys) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        chain, migratedFrom, migratedTo, listening, messages, correlationKeys,
        List.of());
  }

  /** A execução sem chave de correlação, na forma de antes delas. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent, CausalChain chain,
      Optional<RunId> migratedFrom, Optional<RunId> migratedTo,
      SignalListening listening, MessageListening messages) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        chain, migratedFrom, migratedTo, listening, messages, List.of());
  }

  /** A execução sem espera de mensagem, na forma de antes das mensagens. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent, CausalChain chain,
      Optional<RunId> migratedFrom, Optional<RunId> migratedTo,
      SignalListening listening) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        chain, migratedFrom, migratedTo, listening, MessageListening.none());
  }

  /** A execução sem escuta de sinal, na forma de antes dos sinais. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent, CausalChain chain,
      Optional<RunId> migratedFrom, Optional<RunId> migratedTo) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        chain, migratedFrom, migratedTo, SignalListening.none());
  }

  /** A execução que não foi migrada, na forma de antes da migração. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent, CausalChain chain) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        chain, Optional.empty(), Optional.empty());
  }

  /** A execução sem cadeia de automações, na forma de antes da cadeia. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision, Optional<ParentRun> parent) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision, parent,
        CausalChain.person());
  }

  /** A execução que não é filha de outra. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      List<Incident> incidents, Optional<StepStates> steps,
      Optional<Intervention> pending, Optional<Closing> closing,
      Revision revision) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, incidents, steps, pending, closing, revision,
        Optional.empty());
  }

  /** A execução sem incidente, na forma de antes dos incidentes. */
  public ProcessRun(RunId id, WorkspaceId workspace, CardId card,
      BoardId board, ProcessRef process, Optional<String> processName,
      BindingRef binding, List<String> milestones, Trigger trigger,
      Optional<PersonId> cardAssignee, Actor startedBy, Instant startedAt,
      Lifecycle lifecycle, List<Activation> activations,
      Optional<StepStates> steps, Optional<Intervention> pending,
      Optional<Closing> closing, Revision revision) {
    this(id, workspace, card, board, process, processName, binding,
        milestones, trigger, cardAssignee, startedBy, startedAt, lifecycle,
        activations, List.of(), steps, pending, closing, revision);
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
        Lifecycle.ACTIVE, List.of(), List.of(), Optional.empty(),
        Optional.empty(), Optional.empty(), Revision.unsaved(),
        Optional.empty(), request.chain(), Optional.empty(), Optional.empty());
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

  /**
   * Registra a execução filha que a etapa de subprocesso da mãe inicia
   * (ADR 0043): herda o cartão, o quadro, o vínculo, o responsável do cartão
   * e o gatilho da mãe, sem marcos ligados a coluna (a filha não pede
   * movimento ao {@code board}), e nasce ativa; a versão que falta faz a
   * filha falhar no motor, e não aqui.
   */
  public static Change<ProcessRun> startChild(ChildStart start,
      ProcessRun mother, Optional<String> processName, Authorship by) {
    ProcessRun run = new ProcessRun(start.run(), start.workspace(),
        mother.card(), mother.board(), start.process(), processName,
        mother.binding(), List.of(), mother.trigger(), mother.cardAssignee(),
        by.actor(), by.at(), Lifecycle.ACTIVE, List.of(), List.of(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Revision.unsaved(), Optional.of(start.parent()), mother.chain(),
        Optional.empty(), Optional.empty());
    RunStarted started = new RunStarted(by.occurrence(run.id.value()),
        run.card.value(), run.board.value(), run.process.processId(),
        run.process.version(), run.binding.key(), run.binding.version(),
        run.trigger.value());
    return Change.of(run, started);
  }

  /** A execução é filha de outra (ADR 0043). */
  public boolean isChild() {
    return parent.isPresent();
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
      case InterpreterEffect.CandidatesUnresolved unresolved ->
        recordCandidates(unresolved, by);
      case TimerStarted started -> startTimer(started, by);
      case SignalWaitStarted started -> awaitSignal(started, by);
      case DecisionTaken taken -> takeDecision(taken, by);
      case MilestoneReached reached -> reachMilestone(reached, by);
      case MilestoneSettled settled -> settleMilestone(settled, by);
      case StepWithdrawn withdrawn -> withdrawStep(withdrawn, by);
      case IncidentOpened opened -> openIncident(opened, by);
      case IncidentResolved resolved -> applyResolution(resolved, by);
      case IncidentWithdrawn withdrawn -> withdrawIncident(withdrawn, by);
      case ChildStarted started -> awaitChild(started, by);
      case ChildClosed closed -> closeChild(closed, by);
      case ActivityStarted started -> startActivity(started, by);
      case ActivityCompleted completed -> completeActivity(completed, by);
      case CompensationStarted started -> startCompensation(started, by);
      case CompensationCompleted completed -> completeCompensation(completed,
          by);
      case ErrorEffect about -> recordError(about, by);
      case EscalationEffect about -> recordEscalation(about, by);
      case SignalListeners listeners -> listen(listeners);
      case SignalThrown thrown -> recordSignal(thrown, by);
      case SignalCaught caught -> recordSignal(caught, by);
      case MessageEffect about -> exchangeMessage(about, by);
      case RepetitionEffect about -> recordRepetition(about, by);
      case BoundaryEffect about -> attend(about, by);
      case RouteEffect about -> recordRoute(about, by);
      case ScopeTerminated terminated -> recordTermination(terminated, by);
      case Finished finished -> finish(finished, by);
    };
  }

  /**
   * Guarda o estado e os dados de cada etapa que o workflow informou com os
   * efeitos de um passo. Sozinho não é mudança: vai gravado com os fatos do
   * passo.
   *
   * <p>
   * NOTE: na execução encerrada, nenhuma etapa fica em curso nem em espera,
   * como as etapas em curso, que o encerramento esvazia.
   */
  public ProcessRun markSteps(StepStates marked) {
    Objects.requireNonNull(marked, "marked");
    return withSteps(isClosed() ? marked.settled() : marked);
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
    requireNoMigration();
    if (lifecycle == Lifecycle.CANCELLING) {
      return Change.none(this);
    }
    Intervention request = Intervention.of(Kind.CANCEL, reason, by);
    return Change.of(with(Lifecycle.CANCELLING, Optional.of(request)),
        new CancellationRequested(occurrence(by), request.reason()));
  }

  /**
   * Pede a pausa; a execução segue ativa até o motor pausar. A filha não
   * pausa sozinha: a pausa vale na mãe, e as filhas acompanham.
   */
  public Change<ProcessRun> requestPause(Optional<String> reason,
      Authorship by) {
    requireNotChild();
    requireNotClosing();
    requireNoMigration();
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

  /**
   * Pede a retomada; a execução segue pausada até o motor retomar. A filha
   * não retoma sozinha, como na pausa.
   */
  public Change<ProcessRun> requestResumption(Optional<String> reason,
      Authorship by) {
    requireNotChild();
    requireNotClosing();
    requireNoMigration();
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
   * Registra o sinal para a espera por evento, que segue ao worker; a pausada
   * também o aceita (o motor o aplica e retém o que ele abriria). Recusa com
   * {@code run_closed} a execução encerrada ou em cancelamento e com
   * {@code activation_not_waiting} a ativação que não existe, não espera
   * sinal ou espera outro evento.
   */
  public Change<ProcessRun> requestSignal(ActivationId activationId,
      String eventName, Authorship by) {
    Texts.require(eventName, "o evento do sinal");
    requireNotClosing();
    requireNoMigration();
    Activation waiting = activation(activationId)
        .filter(found -> found.awaitsSignal(eventName))
        .orElseThrow(() -> RunError.activationNotWaiting(NOT_WAITING));
    SignalRequested requested = new SignalRequested(occurrence(by),
        activationId.value(), eventName, by.cause().value());
    return Change.of(withActivations(replacing(waiting.signalled(by.at()))),
        requested);
  }

  /**
   * O recibo do sinal que esta execução registrou para a ativação: o instante
   * é o do último sinal registrado para ela, que, na execução que o pedido
   * gravou, é o dele.
   */
  public SignalReceipt signalReceipt(ActivationId activationId,
      String eventName) {
    Instant receivedAt = activation(activationId)
        .flatMap(Activation::signalReceivedAt)
        .orElseThrow(() -> new IllegalStateException(
            "a ativação não tem sinal registrado: " + activationId.value()));
    return new SignalReceipt(activationId, eventName, receivedAt);
  }

  /** Registra que o motor recusou o sinal, com o motivo. */
  public Change<ProcessRun> rejectSignal(Signal signal,
      SignalVerdict.Rejected rejected, Authorship by) {
    return Change.of(this, new SignalRejected(occurrence(by),
        signal.activation().value(), signal.eventName(), signal.id().value(),
        rejected.reason().value()));
  }

  /**
   * Registra o pedido sobre uma tarefa avulsa, que segue ao worker. Só a
   * execução ativa o aceita: recusa com {@code run_closed} a encerrada ou em
   * cancelamento, com {@code run_paused} a pausada ou com a pausa pedida, com
   * {@code invalid_input} o prazo que já passou e com
   * {@code activation_not_waiting} o cancelamento do que não é uma tarefa
   * avulsa aberta.
   */
  public Change<ProcessRun> requestAdHoc(AdHocCommand command,
      Authorship by) {
    requireNotClosing();
    requireNoMigration();
    if (lifecycle == Lifecycle.PAUSED || awaits(Kind.PAUSE)) {
      throw RunError.runPaused(PAUSED);
    }
    return Change.of(this, switch (command) {
      case AdHocCommand.Open open -> adHocRequested(open, by);
      case AdHocCommand.Cancel cancel -> adHocCancelRequested(cancel, by);
    });
  }

  private RunFact adHocRequested(AdHocCommand.Open open, Authorship by) {
    if (open.dueAt().filter(due -> !due.isAfter(by.at())).isPresent()) {
      throw RunError.invalidInput(PAST_DUE_DATE);
    }
    return new RunFact.AdHocActivityRequested(occurrence(by),
        open.requestId().value(), open.name(), open.instructions(),
        open.dueAt(), open.candidates());
  }

  private RunFact adHocCancelRequested(AdHocCommand.Cancel cancel,
      Authorship by) {
    if (activation(cancel.activation()).filter(Activation::isAdHoc)
        .isEmpty()) {
      throw RunError.activationNotWaiting(NO_AD_HOC);
    }
    return new RunFact.AdHocActivityCancelRequested(occurrence(by),
        cancel.activation().value(), cancel.requestId().value());
  }

  /** Registra que o motor recusou o pedido da tarefa avulsa, com o motivo. */
  public Change<ProcessRun> rejectAdHoc(AdHocCommand command,
      AdHocVerdict.Rejected rejected, Authorship by) {
    String requestId = command.requestId().value();
    String reason = rejected.reason().value();
    return Change.of(this, switch (command) {
      case AdHocCommand.Open open -> new RunFact.AdHocActivityRejected(
          occurrence(by), requestId, Optional.of(open.name()),
          Optional.empty(), reason);
      case AdHocCommand.Cancel cancel -> new RunFact.AdHocActivityRejected(
          occurrence(by), requestId, Optional.empty(),
          Optional.of(cancel.activation().value()), reason);
    });
  }

  /**
   * Registra a mensagem que uma pessoa manda à espera de uma ativação, que
   * segue ao worker com os valores; a pausada também a aceita, como o sinal.
   * Recusa com {@code run_closed} a execução encerrada ou em cancelamento e
   * com {@code activation_not_waiting} a ativação que não existe ou que não
   * espera aquela mensagem, nem por uma borda.
   */
  public Change<ProcessRun> requestMessage(ActivationId activationId,
      String messageName, Map<String, Object> values, Authorship by) {
    Texts.require(messageName, "o nome da mensagem");
    requireNotClosing();
    requireNoMigration();
    if (messages.find(activationId, messageName).isEmpty()) {
      throw RunError.activationNotWaiting(MESSAGE_NOT_AWAITED);
    }
    MessageRequested requested = new MessageRequested(occurrence(by),
        activationId.value(), messageName, by.cause().value(), values);
    return Change.of(withMessages(
        messages.requested(activationId, messageName, by.at())), requested);
  }

  /**
   * O recibo da mensagem que esta execução registrou para a ativação, com o
   * instante da última registrada para ela, como o do sinal.
   */
  public MessageReceipt messageReceipt(ActivationId activationId,
      String messageName) {
    Instant receivedAt = messages.find(activationId, messageName)
        .flatMap(MessageListener::requestedAt)
        .orElseThrow(() -> new IllegalStateException(
            "a ativação não tem mensagem registrada: "
                + activationId.value()));
    return new MessageReceipt(activationId, messageName, receivedAt);
  }

  /** Registra que o motor recusou a mensagem, com o motivo. */
  public Change<ProcessRun> rejectMessage(AddressedMessage message,
      MessageVerdict.Rejected rejected, Authorship by) {
    return Change.of(this, new MessageRejected(occurrence(by),
        message.activationId(), message.messageName(), message.messageId(),
        rejected.reason().value()));
  }

  /**
   * Registra a resolução que uma pessoa pediu para um incidente aberto, que
   * segue ao worker ({@code run.incident-resolution-requested.v1}); o
   * incidente fica resolvido até o motor aplicar ou recusar. Recusa com
   * {@code run_closed} a execução encerrada ou em cancelamento, com
   * {@code run_paused} a pausada ou com a pausa pedida (resolver é decisão de
   * pessoa), com {@code not_found} o incidente que não existe, com
   * {@code incident_resolved} o que não está aberto, com
   * {@code resolution_not_allowed} a resolução que a origem dele não aceita e
   * com {@code invalid_input} a saída e os campos que não cabem nela, e a
   * exceção sem campo barrado; com {@code field_check_refused}, o campo que a
   * API de conferência barra (ADR 0054).
   */
  public Change<ProcessRun> requestResolution(IncidentId incidentId,
      ResolutionRequest request, Authorship by, ResolutionChecks checks) {
    Incident found = resolvable(incidentId, request);
    FieldVerdicts.Judged judged = FieldVerdicts.judge(
        pendingChecks(found, request, checks.expressions()), checks,
        request.override().map(String::strip));
    RunFact.IncidentResolutionRequested requested = new RunFact.IncidentResolutionRequested(
        occurrence(by), incidentId.value(), found.activation().value(),
        request.kind().value(), request.exit(), request.values(),
        request.assignee(), request.note(), judged.notChecked(),
        judged.override());
    Incident resolved = found.resolvedWith(IncidentResolution.of(request, by,
        judged.notChecked(), judged.override()));
    return Change.of(withIncidents(activations, replacing(resolved)),
        requested);
  }

  /** A mesma resolução, sem vereditos: só a que não tem o que conferir. */
  public Change<ProcessRun> requestResolution(IncidentId incidentId,
      ResolutionRequest request, Authorship by) {
    return requestResolution(incidentId, request, by, ResolutionChecks.NONE);
  }

  /**
   * Os valores a conferir antes de a resolução valer: depois das mesmas
   * recusas de {@code requestResolution}, para não chamar API por um pedido que
   * não passa.
   */
  public List<PendingCheck> checksFor(IncidentId incidentId,
      ResolutionRequest request, ExpressionEngine expressions) {
    return pendingChecks(resolvable(incidentId, request), request,
        Optional.of(expressions));
  }

  private static List<PendingCheck> pendingChecks(Incident incident,
      ResolutionRequest request, Optional<ExpressionEngine> expressions) {
    if (request.kind() != ResolutionKind.CONFIRM) {
      return List.of();
    }
    return incident.form().map(
        form -> PendingChecks.of(form, request.values(), expressions))
        .orElseGet(List::of);
  }

  private Incident resolvable(IncidentId incidentId,
      ResolutionRequest request) {
    requireNotClosing();
    requireNoMigration();
    if (lifecycle == Lifecycle.PAUSED || awaits(Kind.PAUSE)) {
      throw RunError.runPaused(PAUSED);
    }
    Incident found = incident(incidentId)
        .orElseThrow(() -> RunError.notFound(NO_INCIDENT));
    if (!found.isOpen()) {
      throw RunError.incidentResolved(NOT_OPEN);
    }
    if (!found.allowedResolutions().contains(request.kind())) {
      throw RunError.resolutionNotAllowed(NOT_ALLOWED);
    }
    requireFits(found, request);
    return found;
  }

  /**
   * O recibo da resolução que esta execução registrou para o incidente, com
   * o instante do pedido.
   */
  public ResolutionReceipt resolutionReceipt(IncidentId incidentId) {
    IncidentResolution resolution = incident(incidentId)
        .flatMap(Incident::resolution)
        .orElseThrow(() -> new IllegalStateException(
            "o incidente não tem resolução registrada: "
                + incidentId.value()));
    return new ResolutionReceipt(incidentId, resolution.kind(),
        resolution.at());
  }

  /**
   * Registra que o motor recusou a resolução, com o motivo; o incidente
   * resolvido volta a ficar aberto, a não ser na execução encerrada.
   */
  public Change<ProcessRun> rejectResolution(IncidentId incidentId,
      ResolutionVerdict.Rejected rejected, Authorship by) {
    RunFact fact = new RunFact.IncidentResolutionRejected(occurrence(by),
        incidentId.value(), rejected.reason().value(), rejected.message());
    Optional<Incident> resolved = incident(incidentId)
        .filter(found -> found.state() == Incident.State.RESOLVED);
    if (isClosed() || resolved.isEmpty()) {
      return Change.of(this, fact);
    }
    return Change.of(
        withIncidents(activations, replacing(resolved.get().reopened())),
        fact);
  }

  public Optional<Incident> incident(IncidentId incidentId) {
    for (Incident incident : incidents) {
      if (incident.id().equals(incidentId)) {
        return Optional.of(incident);
      }
    }
    return Optional.empty();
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

  public boolean isPaused() {
    return lifecycle == Lifecycle.PAUSED;
  }

  /**
   * Pede a migração de uma execução pausada. O pedido {@code MIGRATE} fica
   * pendente até a migração fechar a execução ou ser abortada, e enquanto
   * isso cancelar, pausar, retomar, sinalizar, resolver e decidir são
   * recusados.
   */
  public Change<ProcessRun> requestMigration(Authorship by) {
    return requestMigration(by, null);
  }

  /**
   * Como {@link #requestMigration(Authorship)}, com o dono do pedido: o registro
   * de migração que o fez. Outro dono não recebe o pedido pendente.
   */
  public Change<ProcessRun> requestMigration(Authorship by, String owner) {
    requireNotChild();
    requireNotClosing();
    if (lifecycle != Lifecycle.PAUSED) {
      throw RunError.runNotPaused(NOT_PAUSED);
    }
    if (awaits(Kind.MIGRATE)) {
      if (owner == null || owner.equals(migrationOwner().orElse(null))) {
        return Change.none(this);
      }
      throw RunError.conflict(ANOTHER_MIGRATION);
    }
    if (pending.isPresent()) {
      throw RunError.conflict(HAS_PENDING_REQUEST);
    }
    Intervention request = Intervention.of(Kind.MIGRATE,
        Optional.ofNullable(owner), by);
    return Change.of(with(lifecycle, Optional.of(request)),
        new MigrationRequested(occurrence(by)));
  }

  /** O dono do pedido {@code MIGRATE} pendente, ou vazio se não há pedido. */
  public Optional<String> migrationOwner() {
    return pending.filter(request -> request.kind() == Kind.MIGRATE)
        .flatMap(Intervention::reason);
  }

  /**
   * Desfaz o pedido de migração pendente, se ele é do dono dado; sem dono,
   * qualquer um.
   */
  public Change<ProcessRun> abortMigration(Authorship by) {
    return abortMigration(by, null);
  }

  public Change<ProcessRun> abortMigration(Authorship by, String owner) {
    if (!awaits(Kind.MIGRATE) || owner != null
        && !owner.equals(migrationOwner().orElse(null))) {
      return Change.none(this);
    }
    return Change.of(with(lifecycle, Optional.empty()),
        new MigrationAborted(occurrence(by)));
  }

  /**
   * A execução sem o pedido {@code MIGRATE} que o dono dado fez, para a análise
   * ver o estado de antes do pedido; não é gravada.
   */
  public ProcessRun withoutMigrationOf(String owner) {
    if (!awaits(Kind.MIGRATE) || !owner.equals(migrationOwner().orElse(null))) {
      return this;
    }
    return with(lifecycle, Optional.empty());
  }

  /**
   * Fecha a antiga como migrada, com {@code run.migrated.v1} no lugar de
   * {@code run.closed.v1}, porque a migração não é fim de processo. Repetir a
   * mesma migração não muda nada; outra causa ou outro destino é recusado.
   */
  public Change<ProcessRun> closeMigrated(RunId newRun, int toVersion,
      ActivationId activationId, Actor requestedBy, String migrationId,
      Authorship by) {
    return closeMigrated(newRun, toVersion, activationId, requestedBy,
        migrationId, by, null);
  }

  public Change<ProcessRun> closeMigrated(RunId newRun, int toVersion,
      ActivationId activationId, Actor requestedBy, String migrationId,
      Authorship by, String owner) {
    if (isClosed()) {
      return closedAfterMigration(newRun);
    }
    if (!awaits(Kind.MIGRATE)) {
      throw RunError.conflict(NO_MIGRATION);
    }
    if (owner != null && !owner.equals(migrationOwner().orElse(null))) {
      throw RunError.conflict(ANOTHER_MIGRATION);
    }
    Closing closed = new Closing(Closing.Cause.MIGRATED, Optional.empty(),
        Optional.empty(), by.at());
    ProcessRun run = closedAs(closed, Optional.of(newRun));
    RunMigrated fact = new RunMigrated(occurrence(by), newRun.value(),
        process.processId(), process.version(), toVersion, card.value(),
        board.value(), activationId.value(), requestedBy.value(), migrationId);
    return Change.of(run, fact);
  }

  /**
   * Registra a execução nova que toma o lugar da antiga, fechada como migrada
   * para ela ou por outra causa, herdando cartão, vínculo, gatilho, responsável
   * e cadeia. A antiga só não pode ter sido migrada para outra execução.
   */
  public static Change<ProcessRun> startMigrated(RunId newRun,
      ProcessRun previous, ProcessRef to, Optional<PublishedVersion> version,
      List<String> milestones, Authorship by) {
    if (previous.migratedTo.filter(next -> !next.equals(newRun)).isPresent()) {
      throw new IllegalArgumentException(
          "a execução antiga foi migrada para outra execução: "
              + previous.migratedTo.get().value());
    }
    ProcessRun run = new ProcessRun(newRun, previous.workspace, previous.card,
        previous.board, to, version.map(PublishedVersion::processName),
        previous.binding, milestones, previous.trigger,
        previous.cardAssignee, by.actor(), by.at(), Lifecycle.ACTIVE,
        List.of(), List.of(), Optional.empty(), Optional.empty(),
        Optional.empty(), Revision.unsaved(), Optional.empty(), previous.chain,
        Optional.of(previous.id), Optional.empty())
        .withStart(previous.start);
    RunStarted started = new RunStarted(by.occurrence(newRun.value()),
        run.card.value(), run.board.value(), run.process.processId(),
        run.process.version(), run.binding.key(), run.binding.version(),
        run.trigger.value(), Optional.of(previous.id.value()));
    Change<ProcessRun> recorded = Change.of(run, started);
    Optional<String> refusal = startRefusal(version);
    if (refusal.isEmpty()) {
      return recorded;
    }
    return recorded.andThen(state -> state.close(Closing.Cause.FAILED,
        Optional.empty(), refusal, by.bySystem()));
  }

  /**
   * As ativações que esperam um sinal com esse evento. Um sinal de fora só é
   * entregue quando a lista tem uma ativação (ADR 0043).
   */
  public List<ActivationId> activationsAwaitingSignal(String eventName) {
    return activations.stream()
        .filter(found -> found.awaitsSignal(eventName))
        .map(Activation::id)
        .toList();
  }

  private Change<ProcessRun> openStep(StepOpened opened, Authorship by) {
    if (isClosed() || activation(opened.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofPerson(opened.activation(),
        opened.step(), opened.stepName(), opened.form());
    TaskDispatched dispatched = new TaskDispatched(occurrence(by),
        TaskId.of(id, opened.activation()).value(),
        opened.activation().value(), card.value(), board.value(),
        process.processId(), process.version(), opened.step(),
        opened.stepName(), opened.form(), opened.assignee(), opened.dueAt(),
        opened.candidates());
    return Change.of(withActivations(adding(waiting)), dispatched);
  }

  /**
   * O temporizador espera o relógio, sem tarefa: a ativação guarda o
   * vencimento para a tela, e o fato fica na linha do tempo.
   */
  private Change<ProcessRun> startTimer(TimerStarted started,
      Authorship by) {
    if (isClosed() || activation(started.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofTime(started.activation(),
        started.step(), started.stepName(), started.dueAt());
    RunFact.TimerStarted fact = new RunFact.TimerStarted(occurrence(by),
        started.activation().value(), started.step(), started.stepName(),
        started.dueAt());
    return Change.of(withActivations(adding(waiting)), fact);
  }

  /**
   * A espera por evento espera o sinal, sem tarefa: a ativação guarda o
   * evento aguardado e o vencimento, e o fato fica na linha do tempo.
   */
  private Change<ProcessRun> awaitSignal(SignalWaitStarted started,
      Authorship by) {
    if (isClosed() || activation(started.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofSignal(started.activation(),
        started.step(), started.stepName(), started.eventName(),
        started.dueAt());
    RunFact.SignalWaitStarted fact = new RunFact.SignalWaitStarted(
        occurrence(by), started.activation().value(), started.step(),
        started.stepName(), started.eventName(), started.dueAt());
    return Change.of(withActivations(adding(waiting)), fact);
  }

  /**
   * A etapa espera a mensagem, sem tarefa: a ativação guarda o vencimento, e o
   * fato, o nome de cada mensagem que serve. Quem espera o quê, com as bordas,
   * fica em {@link MessageListening}.
   */
  private Change<ProcessRun> awaitMessage(MessageWaitStarted started,
      Authorship by) {
    if (activation(started.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofMessage(started.activation(),
        started.step(), started.stepName(), started.dueAt());
    RunFact.MessageWaitStarted fact = new RunFact.MessageWaitStarted(
        occurrence(by), started.activation().value(), started.step(),
        started.stepName(), started.messageNames(), started.dueAt());
    return Change.of(withActivations(adding(waiting)), fact);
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
        taken.exits(), taken.firing());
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
   * Tira a etapa que saiu sem a decisão: a da pessoa avisa o {@code task},
   * que supera a tarefa ({@code task.withdrawn.v1}); o temporizador, a
   * espera por sinal, a de mensagem e a atividade do worker, que não têm
   * tarefa, só ficam na linha do tempo.
   */
  private Change<ProcessRun> withdrawStep(StepWithdrawn withdrawn,
      Authorship by) {
    Optional<Activation> found = activation(withdrawn.activation())
        .filter(waiting -> waiting.waiting() != Activation.Waiting.MILESTONE
            && waiting.waiting() != Activation.Waiting.INCIDENT);
    if (isClosed() || found.isEmpty()) {
      return Change.none(this);
    }
    RunFact fact = withdrawal(found.get(), withdrawn.reason().value(), by);
    return Change.of(withActivations(without(withdrawn.activation())), fact);
  }

  private RunFact withdrawal(Activation waiting, String reason,
      Authorship by) {
    String activationId = waiting.id().value();
    return switch (waiting.waiting()) {
      case TIME -> new RunFact.TimerWithdrawn(occurrence(by), activationId,
          reason);
      case SIGNAL -> new RunFact.SignalWaitWithdrawn(occurrence(by),
          activationId, reason);
      case MESSAGE -> new RunFact.MessageWaitWithdrawn(occurrence(by),
          activationId, reason);
      case CHILD -> new RunFact.ChildWithdrawn(occurrence(by), activationId,
          waiting.childRun().map(RunId::value).orElseThrow(), reason);
      case ACTIVITY -> new RunFact.ActivityWithdrawn(occurrence(by),
          activationId, reason);
      case PERSON, MILESTONE, INCIDENT -> new TaskWithdrawn(occurrence(by),
          TaskId.of(id, waiting.id()).value(), activationId, reason);
    };
  }

  /**
   * A etapa passa a esperar a execução filha que iniciou, na mesma ativação,
   * e o fato fica na linha do tempo.
   */
  private Change<ProcessRun> awaitChild(ChildStarted started,
      Authorship by) {
    if (isClosed() || activation(started.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofChild(started.activation(),
        started.step(), started.stepName(), started.child());
    RunFact.ChildStarted fact = new RunFact.ChildStarted(occurrence(by),
        started.activation().value(), started.step(), started.stepName(),
        started.child().value(), started.process().processId(),
        started.process().version());
    return Change.of(withActivations(adding(waiting)), fact);
  }

  /** A filha fechou: a ativação deixa de esperá-la, com a causa do fim. */
  private Change<ProcessRun> closeChild(ChildClosed closed, Authorship by) {
    Optional<Activation> found = activation(closed.activation())
        .filter(waiting -> waiting.waiting() == Activation.Waiting.CHILD);
    if (isClosed() || found.isEmpty()) {
      return Change.none(this);
    }
    RunFact.ChildClosed fact = new RunFact.ChildClosed(occurrence(by),
        closed.activation().value(), closed.child().value(),
        closed.cause().value());
    return Change.of(withActivations(without(closed.activation())), fact);
  }

  /**
   * A etapa passa a esperar a atividade que o worker executa (ADR 0044), na
   * mesma ativação, com o título dela para a tela, e o fato fica na linha do
   * tempo, com a chave do efeito da tentativa.
   */
  private Change<ProcessRun> startActivity(ActivityStarted started,
      Authorship by) {
    if (isClosed() || activation(started.activation()).isPresent()) {
      return Change.none(this);
    }
    Activation waiting = Activation.ofActivity(started.activation(),
        started.step(), started.stepName(), started.activityTitle());
    RunFact.ActivityStarted fact = new RunFact.ActivityStarted(occurrence(by),
        started.activation().value(), started.step(), started.stepName(),
        started.activityType(), started.activityTitle(),
        started.connectionName(), started.effectKey());
    return Change.of(withActivations(adding(waiting)), fact);
  }

  /**
   * O worker concluiu a atividade: a ativação deixa de esperá-la, e o fato
   * fica na linha do tempo, com o resumo do efeito.
   */
  private Change<ProcessRun> completeActivity(ActivityCompleted completed,
      Authorship by) {
    Optional<Activation> found = activation(completed.activation())
        .filter(waiting -> waiting.waiting() == Activation.Waiting.ACTIVITY);
    if (isClosed() || found.isEmpty()) {
      return Change.none(this);
    }
    Activation waiting = found.get();
    RunFact.ActivityCompleted fact = new RunFact.ActivityCompleted(
        occurrence(by), completed.activation().value(), waiting.step(),
        waiting.stepName(), waiting.activityTitle().orElseThrow(),
        completed.summary());
    return Change.of(withActivations(without(completed.activation())), fact);
  }

  /**
   * A execução cancelada abre a tarefa que desfaz uma etapa concluída
   * (ADR 0043), com o nome "Desfazer: <etapa>", no endereço da etapa; a
   * execução que ainda não estava em cancelamento (a filha cancelada junto
   * com a mãe, que o motor cancela sem pedido à API) passa a estar, porque é
   * esse estado que libera a decisão da compensação.
   */
  private Change<ProcessRun> startCompensation(CompensationStarted started,
      Authorship by) {
    if (isClosed() || activation(started.activation()).isPresent()) {
      return Change.none(this);
    }
    String taskName = UNDO_PREFIX + started.stepName();
    Activation undoing = Activation.ofCompensation(started.activation(),
        started.compensationOf(), taskName);
    RunFact.CompensationStarted fact = new RunFact.CompensationStarted(
        occurrence(by), started.activation().value(),
        started.compensationOf(), started.stepName());
    TaskDispatched dispatched = new TaskDispatched(occurrence(by),
        TaskId.of(id, started.activation()).value(),
        started.activation().value(), card.value(), board.value(),
        process.processId(), process.version(), started.compensationOf(),
        taskName, started.form(), started.assignee(), Optional.empty());
    ProcessRun cancelling = lifecycle == Lifecycle.CANCELLING
        ? this
        : with(Lifecycle.CANCELLING, Optional.empty());
    return new Change<>(cancelling.withActivations(
        cancelling.adding(undoing)), List.<RunFact>of(fact, dispatched));
  }

  /** A tarefa de compensação foi concluída: a ativação sai da execução. */
  private Change<ProcessRun> completeCompensation(
      CompensationCompleted completed, Authorship by) {
    Optional<Activation> found = activation(completed.activation())
        .filter(Activation::isCompensation);
    if (isClosed() || found.isEmpty()) {
      return Change.none(this);
    }
    RunFact.CompensationCompleted fact = new RunFact.CompensationCompleted(
        occurrence(by), completed.activation().value(),
        completed.compensationOf());
    return Change.of(withActivations(without(completed.activation())), fact);
  }

  /**
   * A etapa para no incidente na mesma ativação, que passa a esperar a
   * resolução; a ativação que já tinha saído (a tarefa vencida) volta como
   * incidente.
   */
  private Change<ProcessRun> openIncident(IncidentOpened opened,
      Authorship by) {
    if (isClosed() || incident(opened.incident()).isPresent()) {
      return Change.none(this);
    }
    Activation stopped = Activation.ofIncident(opened.activation(),
        opened.step(), opened.stepName(), opened.incident());
    List<Activation> next = activation(opened.activation()).isPresent()
        ? replacing(stopped)
        : adding(stopped);
    Incident stoppedAt = Incident.opened(opened.incident(),
        opened.activation(), opened.step(), opened.stepName(),
        opened.cause(), opened.milestone(), opened.form(), opened.detail(),
        by.at());
    Incident incident = opened.acceptsFailure()
        ? stoppedAt.acceptingFailure()
        : stoppedAt;
    List<Incident> nextIncidents = new ArrayList<>(incidents);
    nextIncidents.add(incident);
    RunFact.IncidentOpened fact = new RunFact.IncidentOpened(occurrence(by),
        opened.incident().value(), opened.activation().value(),
        opened.step(), opened.stepName(), opened.cause().value(),
        opened.milestone(), opened.detail());
    return Change.of(withIncidents(next, nextIncidents), fact);
  }

  /**
   * O erro lançado, capturado ou entregue a quem chamou entra na linha do
   * tempo, sem mudar o que a execução espera.
   */
  private Change<ProcessRun> recordError(ErrorEffect effect, Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.of(this, errorFact(effect, by));
  }

  private RunFact errorFact(ErrorEffect effect, Authorship by) {
    return switch (effect) {
      case ErrorThrown(var step, var stepName, var errorCode, var errorName, var origin) ->
        new RunFact.ErrorThrown(occurrence(by), step, stepName,
            errorCode, errorName, origin.value());
      case ErrorCaught(var step, var stepName, var exception, var exceptionName, var errorCode, var anyCode) ->
        new RunFact.ErrorCaught(
            occurrence(by), step, stepName, exception, exceptionName,
            errorCode, anyCode);
      case ErrorPropagated(var errorCode, var errorName) ->
        new RunFact.ErrorPropagated(occurrence(by), errorCode, errorName);
    };
  }

  private Change<ProcessRun> recordEscalation(EscalationEffect effect,
      Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.of(this, escalationFact(effect, by));
  }

  private RunFact escalationFact(EscalationEffect effect, Authorship by) {
    return switch (effect) {
      case EscalationThrown(var step, var stepName, var escalationCode, var escalationName, var origin) ->
        new RunFact.EscalationThrown(
            occurrence(by), step, stepName, escalationCode, escalationName,
            origin.value());
      case EscalationCaught(var step, var stepName, var exception, var exceptionName, var escalationCode, var interrupting, var anyCode) ->
        new RunFact.EscalationCaught(occurrence(by), step, stepName, exception,
            exceptionName, escalationCode, interrupting, anyCode);
      case EscalationUnresolved(var step, var stepName, var escalationCode, var escalationName, var origin) ->
        new RunFact.EscalationUnresolved(
            occurrence(by), step, stepName, escalationCode, escalationName,
            origin.value());
      case EscalationPropagated(var escalationCode, var escalationName) ->
        new RunFact.EscalationPropagated(occurrence(by), escalationCode,
            escalationName);
    };
  }

  /**
   * O motor aplicou a resolução: o incidente e a ativação parada saem da
   * execução, e o item do incidente guarda a resolução pedida.
   */
  private Change<ProcessRun> applyResolution(IncidentResolved resolved,
      Authorship by) {
    if (isClosed() || incident(resolved.incident()).isEmpty()) {
      return Change.none(this);
    }
    RunFact.IncidentResolved fact = new RunFact.IncidentResolved(
        occurrence(by), resolved.incident().value(),
        resolved.activation().value(), resolved.kind().value());
    return Change.of(withIncidents(withoutStopped(resolved.activation()),
        withoutIncident(resolved.incident())), fact);
  }

  /**
   * A etapa do incidente saiu por outro caminho: o incidente fecha, também
   * com a resolução a caminho do motor, que o motor vai recusar.
   */
  private Change<ProcessRun> withdrawIncident(IncidentWithdrawn withdrawn,
      Authorship by) {
    Optional<Incident> found = incident(withdrawn.incident());
    if (isClosed() || found.isEmpty()) {
      return Change.none(this);
    }
    RunFact.IncidentWithdrawn fact = new RunFact.IncidentWithdrawn(
        occurrence(by), withdrawn.incident().value(),
        withdrawn.activation().value(), withdrawn.reason().value());
    return Change.of(withIncidents(withoutStopped(withdrawn.activation()),
        replacing(found.get().withdrawn())), fact);
  }

  /**
   * A saída e os campos do pedido cabem na resolução e na etapa: o
   * {@code skip} e o {@code confirm} da etapa que escolhe pedem uma das
   * saídas dela, e as demais resoluções não escolhem saída, nem o {@code skip}
   * da instância de uma etapa que se repete, que só a termina; só o
   * {@code confirm} leva valores, e só o {@code reassign}, responsável.
   *
   * <p>
   * WHY: o arquivo entra só pela tarefa, onde o {@code task} o guarda e monta
   * a referência; aceitá-la aqui deixaria apontar um arquivo que não existe
   * (ADR 0053).
   */
  private static void requireFits(Incident incident,
      ResolutionRequest request) {
    ResolutionKind kind = request.kind();
    List<String> choices = choicesOf(incident);
    boolean chooses = kind.followsAnExit() && !choices.isEmpty()
        && !skipsAnInstance(incident, kind);
    if (chooses && request.exit().isEmpty()) {
      throw RunError.invalidInput(EXIT_NEEDED);
    }
    if (chooses && !choices.contains(request.exit().get())) {
      throw RunError.invalidInput(UNKNOWN_EXIT);
    }
    if (!chooses && request.exit().isPresent()) {
      throw RunError.invalidInput(NO_EXIT);
    }
    if (kind != ResolutionKind.CONFIRM && !request.values().isEmpty()) {
      throw RunError.invalidInput(NO_VALUES);
    }
    if (incident.cause() == Incident.Cause.UNHANDLED_ERROR
        && !request.values().isEmpty()) {
      throw RunError.invalidInput(NO_ERROR_VALUES);
    }
    if (sendsFile(incident, request)) {
      throw RunError.invalidInput(NO_FILE);
    }
    requireGroupSizes(incident, request);
    requireOverrideFits(request);
    if (kind != ResolutionKind.REASSIGN && request.assignee().isPresent()) {
      throw RunError.invalidInput(NO_ASSIGNEE);
    }
  }

  private static void requireOverrideFits(ResolutionRequest request) {
    if (request.override().isEmpty()) {
      return;
    }
    if (request.kind() != ResolutionKind.CONFIRM) {
      throw RunError.invalidInput(
          "A exceção só vale ao concluir com os valores.");
    }
    int length = request.override().get().strip().length();
    if (length < CheckOverride.MIN_JUSTIFICATION
        || length > CheckOverride.MAX_JUSTIFICATION) {
      throw RunError.invalidInput("A justificativa tem de "
          + CheckOverride.MIN_JUSTIFICATION + " a "
          + CheckOverride.MAX_JUSTIFICATION + " caracteres.");
    }
  }

  private static boolean skipsAnInstance(Incident incident,
      ResolutionKind kind) {
    return kind == ResolutionKind.SKIP
        && incident.form().flatMap(TaskForm::repetition).isPresent();
  }

  private static void requireGroupSizes(Incident incident,
      ResolutionRequest request) {
    incident.form().stream().flatMap(form -> form.fields().stream())
        .filter(field -> field.type() == TaskForm.FieldType.GROUP)
        .filter(field -> GroupSize.exceeds(request.values().get(field.id())))
        .findFirst().ifPresent(field -> {
          throw RunError.invalidInput(
              "O grupo " + field.label() + " tem dados demais.");
        });
  }

  private static boolean sendsFile(Incident incident,
      ResolutionRequest request) {
    return incident.form().stream().flatMap(form -> form.fields().stream())
        .anyMatch(field -> sendsFile(field, request.values().get(field.id())));
  }

  private static boolean sendsFile(TaskForm.FormField field, Object value) {
    if (field.type() == TaskForm.FieldType.FILE) {
      return value != null;
    }
    return field.type() == TaskForm.FieldType.GROUP
        && value instanceof List<?> rows
        && field.fields().stream()
            .filter(subfield -> subfield.type() == TaskForm.FieldType.FILE)
            .anyMatch(subfield -> rows.stream()
                .anyMatch(row -> row instanceof Map<?, ?> cells
                    && cells.get(subfield.id()) != null));
  }

  /** As saídas da etapa que escolhe; vazio na que conclui e no marco. */
  private static List<String> choicesOf(Incident incident) {
    List<String> ids = new ArrayList<>();
    Optional<TaskForm> form = incident.form()
        .filter(found -> found.resolution() == TaskForm.Resolution.CHOOSE);
    form.ifPresent(found -> found.choices()
        .forEach(choice -> ids.add(choice.id())));
    return ids;
  }

  private List<Incident> closedIncidents() {
    List<Incident> closed = new ArrayList<>();
    for (Incident incident : incidents) {
      closed.add(incident.closed());
    }
    return closed;
  }

  private List<Incident> replacing(Incident changed) {
    List<Incident> next = new ArrayList<>();
    for (Incident incident : incidents) {
      next.add(incident.id().equals(changed.id()) ? changed : incident);
    }
    return next;
  }

  private List<Incident> withoutIncident(IncidentId incidentId) {
    List<Incident> next = new ArrayList<>();
    for (Incident incident : incidents) {
      if (!incident.id().equals(incidentId)) {
        next.add(incident);
      }
    }
    return next;
  }

  /** As etapas em curso sem a ativação parada no incidente. */
  private List<Activation> withoutStopped(ActivationId activationId) {
    boolean stopped = activation(activationId)
        .filter(found -> found.waiting() == Activation.Waiting.INCIDENT)
        .isPresent();
    return stopped ? without(activationId) : activations;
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
    return closeAs(new Closing(cause, outcome, why, by.at()), author);
  }

  /** O processo chegou ao fim, pelos próprios caminhos ou por um término. */
  private Change<ProcessRun> finish(Finished finished, Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return closeAs(new Closing(Closing.Cause.COMPLETED,
        Optional.of(finished.outcome()), Optional.empty(), by.at(),
        finished.termination()), by);
  }

  private Change<ProcessRun> closeAs(Closing closed, Authorship author) {
    RunClosed fact = new RunClosed(occurrence(author), card.value(),
        board.value(), closed.cause().value(), closed.outcome(),
        closed.reason(), closed.termination());
    return Change.of(closedAs(closed, migratedTo), fact);
  }

  private void requireNotChild() {
    if (isChild()) {
      throw RunError.runIsChild(IS_CHILD);
    }
  }

  private void requireNotClosing() {
    if (lifecycle == Lifecycle.CLOSED) {
      throw RunError.runClosed(ALREADY_CLOSED);
    }
    if (lifecycle == Lifecycle.CANCELLING) {
      throw RunError.runClosed(BEING_CANCELLED);
    }
  }

  private void requireNoMigration() {
    if (awaits(Kind.MIGRATE)) {
      throw RunError.migrationInProgress(MIGRATION_IN_PROGRESS);
    }
  }

  private Change<ProcessRun> closedAfterMigration(RunId newRun) {
    boolean migrated = closing.map(Closing::cause)
        .filter(cause -> cause == Closing.Cause.MIGRATED).isPresent();
    if (!migrated) {
      throw RunError.runClosed(ALREADY_CLOSED);
    }
    if (migratedTo.equals(Optional.of(newRun))) {
      return Change.none(this);
    }
    throw RunError.runClosed(ALREADY_MIGRATED);
  }

  /**
   * Só o pedido de migração cabe na execução pausada com pedido pendente de
   * migração; os demais pedidos seguem o ciclo de vida de antes.
   */
  private static boolean pendingFits(Kind kind, Lifecycle lifecycle) {
    if (kind == Kind.MIGRATE) {
      return lifecycle == Lifecycle.PAUSED;
    }
    return Optional.of(kind).equals(requestAwaitedIn(lifecycle));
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
        activations, incidents, steps, request, closing, revision, parent,
        chain, migratedFrom, migratedTo, listening, messages,
        correlationKeys, boundaries, start);
  }

  private ProcessRun withSteps(StepStates next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, activations, incidents, Optional.of(next), pending, closing,
        revision, parent, chain, migratedFrom, migratedTo, listening,
        messages, correlationKeys, boundaries, start);
  }

  private ProcessRun closedAs(Closing closed, Optional<RunId> migratedInto) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        Lifecycle.CLOSED, List.of(), closedIncidents(),
        steps.map(StepStates::settled), Optional.empty(), Optional.of(closed),
        revision, parent, chain, migratedFrom, migratedInto,
        listening.to(List.of()), messages.to(List.of()), correlationKeys,
        List.of(), start);
  }

  private ProcessRun withActivations(List<Activation> next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, next, incidents, steps, pending, closing, revision,
        parent, chain, migratedFrom, migratedTo, listening, messages,
        correlationKeys, boundaries, start);
  }

  private ProcessRun withIncidents(List<Activation> nextActivations,
      List<Incident> nextIncidents) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, nextActivations, nextIncidents, steps, pending, closing,
        revision, parent, chain, migratedFrom, migratedTo, listening,
        messages, correlationKeys, boundaries, start);
  }

  private ProcessRun withListening(SignalListening next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, activations, incidents, steps, pending, closing, revision,
        parent, chain, migratedFrom, migratedTo, next, messages,
        correlationKeys, boundaries, start);
  }

  private ProcessRun withMessages(MessageListening next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, activations, incidents, steps, pending, closing, revision,
        parent, chain, migratedFrom, migratedTo, listening, next,
        correlationKeys, boundaries, start);
  }

  private ProcessRun withCorrelationKeys(List<RunKeyValue> next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, activations, incidents, steps, pending, closing, revision,
        parent, chain, migratedFrom, migratedTo, listening, messages, next,
        boundaries, start);
  }

  private ProcessRun withBoundaries(List<ArmedBoundary> next) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, activations, incidents, steps, pending, closing, revision,
        parent, chain, migratedFrom, migratedTo, listening, messages,
        correlationKeys, next, start);
  }

  private ProcessRun withStart(Optional<StartTaken> taken) {
    return new ProcessRun(id, workspace, card, board, process, processName,
        binding, milestones, trigger, cardAssignee, startedBy, startedAt,
        lifecycle, activations, incidents, steps, pending, closing, revision,
        parent, chain, migratedFrom, migratedTo, listening, messages,
        correlationKeys, boundaries, taken);
  }

  /**
   * Troca a escuta de sinais da execução, sem fato: a gravação reconhece a
   * mudança pela própria escuta ({@link SignalListening#changed}).
   */
  private Change<ProcessRun> listen(SignalListeners effect) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.none(withListening(listening.to(effect.listeners())));
  }

  /**
   * O que o passo fez com as mensagens: a espera que abriu, quem espera agora e
   * o valor das chaves de correlação, sem fato, como a escuta de sinais, e o
   * que entra na linha do tempo.
   */
  private Change<ProcessRun> exchangeMessage(MessageEffect effect,
      Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return switch (effect) {
      case MessageWaitStarted started -> awaitMessage(started, by);
      case MessageListeners(var listeners) -> Change
          .none(withMessages(messages.to(listeners)));
      case CorrelationKeys(var keys) -> Change.none(withCorrelationKeys(keys));
      case MessageSent(var step, var stepName, var messageName, var values, var retention) ->
        Change.of(this, new RunFact.MessageSent(occurrence(by), step,
            stepName, messageName, values, retention));
      case MessageCaught(var step, var stepName, var exception, var exceptionName, var messageName, var interrupting) ->
        Change.of(this, new RunFact.MessageCaught(occurrence(by), step,
            stepName, exception, exceptionName, messageName, interrupting));
    };
  }

  /**
   * Troca as bordas armadas, sem fato, ou registra o disparo da borda e a
   * atividade que ela cancelou.
   */
  private Change<ProcessRun> attend(BoundaryEffect effect, Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return switch (effect) {
      case BoundariesArmed(var armed) -> Change.none(withBoundaries(armed));
      case BoundaryTriggered(var step, var stepName, var boundary, var interrupting, var firing, var cancelledItems) ->
        Change.of(this, new RunFact.BoundaryTriggered(occurrence(by), step,
            stepName, boundary, interrupting, firing, cancelledItems));
      case ActivityCancelled(var activation, var step, var stepName, var activityTitle, var messageName, var boundary, var termination) ->
        Change.of(this, new RunFact.ActivityCancelled(occurrence(by),
            activation.value(), step, stepName, activityTitle, messageName,
            boundary, termination));
    };
  }

  private Change<ProcessRun> recordCandidates(
      InterpreterEffect.CandidatesUnresolved unresolved, Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.of(this,
        new RunFact.CandidatesUnresolved(occurrence(by),
            unresolved.activation().value(), unresolved.step(),
            unresolved.stepName(), unresolved.gaps()));
  }

  private Change<ProcessRun> recordRepetition(RepetitionEffect effect,
      Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.of(this, RepetitionFacts.of(effect, occurrence(by)));
  }

  /**
   * O caminho que um evento abriu: a execução guarda por qual Início começou, e
   * a corrida só entra na linha do tempo.
   */
  private Change<ProcessRun> recordRoute(RouteEffect effect, Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return switch (effect) {
      case RunStartTaken(var taken) -> start.isPresent()
          ? Change.none(this)
          : Change.of(withStart(Optional.of(taken)),
              new RunFact.RunStartTaken(occurrence(by), taken));
      case InputsReceived(var names) -> Change.of(this,
          new RunFact.InputsReceived(occurrence(by), names));
      case EventRaceDecided(var race) -> Change.of(this,
          new RunFact.EventRaceDecided(occurrence(by), race));
    };
  }

  /** O término de um nível, que só entra na linha do tempo. */
  private Change<ProcessRun> recordTermination(ScopeTerminated terminated,
      Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.of(this, new RunFact.ScopeTerminated(occurrence(by),
        terminated.by(), terminated.scope()));
  }

  private Change<ProcessRun> recordSignal(InterpreterEffect effect,
      Authorship by) {
    if (isClosed()) {
      return Change.none(this);
    }
    return Change.of(this, signalFact(effect, by));
  }

  private RunFact signalFact(InterpreterEffect effect, Authorship by) {
    return switch (effect) {
      case SignalThrown(var step, var stepName, var signalName, var values) ->
        new RunFact.SignalThrown(occurrence(by), step, stepName, signalName,
            values);
      case SignalCaught(var step, var stepName, var exception, var exceptionName, var signalName, var interrupting) ->
        new RunFact.SignalCaught(occurrence(by), step, stepName, exception,
            exceptionName, signalName, interrupting);
      default -> throw new IllegalStateException(
          "o efeito não é de sinal: " + effect);
    };
  }

  private List<Activation> adding(Activation activation) {
    List<Activation> next = new ArrayList<>(activations);
    next.add(activation);
    return next;
  }

  private List<Activation> replacing(Activation changed) {
    List<Activation> next = new ArrayList<>();
    for (Activation activation : activations) {
      next.add(activation.id().equals(changed.id()) ? changed : activation);
    }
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
