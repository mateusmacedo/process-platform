package dev.processplatform.run.worker.adapters.out.engine;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionRequest;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.SignalDelivery;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.worker.adapters.in.engine.AdHocCancellation;
import dev.processplatform.run.worker.adapters.in.engine.AdHocOpening;
import dev.processplatform.run.worker.adapters.in.engine.CapacityExpiryInput;
import dev.processplatform.run.worker.adapters.in.engine.DecisionInput;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.MilestoneAnswer;
import dev.processplatform.run.worker.adapters.in.engine.ResolutionInput;
import dev.processplatform.run.worker.adapters.in.engine.RunInput;
import dev.processplatform.run.worker.adapters.in.engine.RunView;
import dev.processplatform.run.worker.adapters.in.engine.RunWorkflow;
import dev.processplatform.run.worker.adapters.in.engine.SignalInput;
import dev.processplatform.run.worker.adapters.in.engine.StartInput;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.enums.v1.WorkflowIdConflictPolicy;
import io.temporal.api.enums.v1.WorkflowIdReusePolicy;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowExecutionAlreadyStarted;
import io.temporal.client.WorkflowNotFoundException;
import io.temporal.client.WorkflowOptions;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.client.WorkflowUpdateStage;
import io.temporal.common.SearchAttributeKey;
import io.temporal.common.SearchAttributes;
import io.temporal.failure.ApplicationFailure;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O motor de execução sobre o Temporal (ADR 0029), atrás da porta
 * {@code ExecutionEngine} do {@code run-core}: o workflow interpretador com
 * {@code workflowId} igual ao {@code runId}, a versão do grafo na entrada e o
 * {@code workspaceId} como atributo de busca (ADR 0033).
 *
 * <p>
 * NOTE: o início repetido é sucesso: o Temporal recusa o segundo workflow com
 * o mesmo id, aberto ou encerrado, e a recusa quer dizer "já iniciado". A
 * decisão é o update {@code decide} com o {@code eventId} como id, que o
 * Temporal deduplica (ADR 0032): o handler do update só põe a decisão na
 * fila do workflow, então o update termina logo, mesmo com o workflow
 * esperando um marco. O sinal é o update {@code signal}, do mesmo jeito,
 * com o identificador do sinal como id (ADR 0043), e a resolução de um
 * incidente, o update {@code resolveIncident}, com o {@code eventId} da
 * mensagem como id; o vencimento da espera por vaga é um sinal, como a
 * resposta do marco. A mensagem do processo é o update {@code message}, sem id
 * próprio: quem reconhece a repetida é o workflow ({@link RunWorkflow}).
 * As chamadas ao Temporal bloqueiam e rodam no pool de workers do Mutiny.
 */
@ApplicationScoped
public class TemporalExecutionEngine
    implements
      ExecutionEngine,
      SignalDelivery,
      MessageDelivery {

  static final SearchAttributeKey<String> WORKSPACE = SearchAttributeKey
      .forKeyword("workspaceId");
  private static final Set<WorkflowExecutionStatus> CLOSED = EnumSet.of(
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED,
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_FAILED,
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_CANCELED,
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TERMINATED,
      WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_TIMED_OUT);
  private static final Logger LOG = Logger
      .getLogger(TemporalExecutionEngine.class);

  private final WorkflowClient client;
  private final TemporalSettings settings;

  public TemporalExecutionEngine(WorkflowClient client,
      TemporalSettings settings) {
    this.client = client;
    this.settings = settings;
  }

  @Override
  public Uni<Void> startAt(ProcessRun run, CommandContext cause,
      StartPoint start) {
    return blocking(() -> {
      startWorkflow(run, cause,
          inputOf(run, cause, null).startingAt(StartInput.of(start)));
      return null;
    });
  }

  @Override
  public Uni<Void> start(ProcessRun run, CommandContext cause,
      Optional<ResumeEntry> resume) {
    return blocking(() -> {
      startWorkflow(run, cause, inputOf(run, cause, resume.orElse(null)));
      return null;
    });
  }

  @Override
  public Uni<Boolean> cancel(ProcessRun run, CommandContext cause) {
    return blocking(() -> cancelled(stubOf(run), run, cause));
  }

  @Override
  public Uni<Void> terminate(ProcessRun run, String reason,
      CommandContext cause) {
    return blocking(() -> {
      terminated(run, reason, cause);
      return null;
    });
  }

  @Override
  public Uni<Void> pause(ProcessRun run, CommandContext cause) {
    return blocking(() -> {
      onOpenWorkflow(run, cause, stub -> stub.signal("pause"));
      return null;
    });
  }

  @Override
  public Uni<Void> resume(ProcessRun run, CommandContext cause) {
    return blocking(() -> {
      onOpenWorkflow(run, cause, stub -> stub.signal("resume"));
      return null;
    });
  }

  @Override
  public Uni<DecisionVerdict> deliver(ProcessRun run, Decision decision,
      IdempotencyKey delivery) {
    return blocking(() -> decide(run, decision, delivery));
  }

  @Override
  public Uni<Void> confirmMilestone(ProcessRun run, MilestoneResult result,
      CommandContext cause) {
    MilestoneAnswer answer = new MilestoneAnswer(cause.key().value(),
        result.milestone(), result.result().value(), result.columnId(),
        result.reason().orElse(null));
    return blocking(() -> {
      onOpenWorkflow(run, cause,
          stub -> stub.signal("milestoneAnswered", answer));
      return null;
    });
  }

  @Override
  public Uni<SignalVerdict> signal(ProcessRun run, Signal signal,
      IdempotencyKey delivery) {
    return blocking(() -> signalled(run, signal, delivery));
  }

  @Override
  public Uni<AdHocVerdict> adHoc(ProcessRun run, AdHocCommand command,
      IdempotencyKey delivery) {
    return blocking(() -> switch (command) {
      case AdHocCommand.Open open -> askedAdHoc(run, open.requestId(),
          RunWorkflow.OPEN_AD_HOC_UPDATE, openingOf(open, delivery));
      case AdHocCommand.Cancel(IdempotencyKey request, ActivationId activation) ->
        askedAdHoc(run, request, RunWorkflow.CANCEL_AD_HOC_UPDATE,
            new AdHocCancellation(request.value(), delivery.value(),
                activation.value()));
    });
  }

  @Override
  public Uni<ResolutionVerdict> resolve(ProcessRun run, Resolution resolution,
      IdempotencyKey delivery) {
    return blocking(() -> resolved(run, resolution, delivery));
  }

  @Override
  public Uni<Void> expireCapacityWait(ProcessRun run, CapacityExpiry expiry,
      CommandContext cause) {
    CapacityExpiryInput input = new CapacityExpiryInput(cause.key().value(),
        expiry.milestone(), expiry.columnId());
    return blocking(() -> {
      onOpenWorkflow(run, cause,
          stub -> stub.signal("capacityWaitExpired", input));
      return null;
    });
  }

  @Override
  public Uni<EngineState> describe(ProcessRun run) {
    return blocking(() -> stateOf(stubOf(run)));
  }

  private static RunInput inputOf(ProcessRun run, CommandContext cause,
      ResumeEntry resume) {
    return new RunInput(run.workspace().value(), run.id().value(),
        run.process().processId(), run.process().version(), run.milestones(),
        cause.key().value(), cause.correlationId(),
        run.cardAssignee().map(PersonId::value).orElse(null), null,
        run.startedBy().person().map(PersonId::value).orElse(null), resume);
  }

  private void startWorkflow(ProcessRun run, CommandContext cause,
      RunInput input) {
    WorkflowOptions options = WorkflowOptions.newBuilder()
        .setWorkflowId(run.id().value()).setTaskQueue(settings.taskQueue())
        .setWorkflowIdReusePolicy(
            WorkflowIdReusePolicy.WORKFLOW_ID_REUSE_POLICY_REJECT_DUPLICATE)
        .setWorkflowIdConflictPolicy(
            WorkflowIdConflictPolicy.WORKFLOW_ID_CONFLICT_POLICY_FAIL)
        .setTypedSearchAttributes(SearchAttributes.newBuilder()
            .set(WORKSPACE, run.workspace().value()).build())
        .build();
    RunWorkflow workflow = client.newWorkflowStub(RunWorkflow.class, options);
    LogContext.during(logFieldsOf(run, cause),
        () -> launch(run, workflow, input));
  }

  private static Map<String, String> logFieldsOf(ProcessRun run,
      CommandContext cause) {
    return Map.of(LogContext.WORKSPACE_ID, run.workspace().value(),
        LogContext.CARD_ID, run.card().value(), LogContext.RUN_ID,
        run.id().value(), LogContext.OPERATION_ID, cause.correlationId());
  }

  private static void launch(ProcessRun run, RunWorkflow workflow,
      RunInput input) {
    try {
      WorkflowClient.start(workflow::run, input);
      LOG.infof("Workflow iniciado run=%s processo=%s versão=%d",
          run.id().value(), run.process().processId(),
          run.process().version());
    } catch (WorkflowExecutionAlreadyStarted already) {
      LOG.infof("Workflow já iniciado; o início repetido não muda nada run=%s",
          run.id().value());
    }
  }

  private DecisionVerdict decide(ProcessRun run, Decision decision,
      IdempotencyKey delivery) {
    UpdateOptions<Void> options = UpdateOptions.newBuilder(Void.class)
        .setUpdateName(RunWorkflow.DECIDE_UPDATE).setUpdateId(delivery.value())
        .setWaitForStage(WorkflowUpdateStage.COMPLETED).build();
    try {
      stubOf(run).startUpdate(options, inputOf(decision, delivery))
          .getResult();
      return new DecisionVerdict.Accepted();
    } catch (WorkflowNotFoundException closed) {
      return rejected(DecisionVerdict.Rejected.Reason.RUN_CLOSED);
    } catch (WorkflowUpdateException refused) {
      return verdictOf(refused);
    }
  }

  /**
   * A recusa do validador do update como veredito; a decisão que não serve à
   * etapa ({@code invalid_decision}) leva a frase do interpretador, para a
   * pessoa corrigir. Recusa de outro tipo é falha, e a mensagem fica na fila.
   */
  private static DecisionVerdict verdictOf(WorkflowUpdateException refused) {
    if (!(refused.getCause() instanceof ApplicationFailure failure)) {
      throw refused;
    }
    for (DecisionVerdict.Rejected.Reason reason : DecisionVerdict.Rejected.Reason
        .values()) {
      if (reason.value().equals(failure.getType())) {
        return new DecisionVerdict.Rejected(reason, messageOf(reason, failure));
      }
    }
    throw refused;
  }

  private static Optional<String> messageOf(
      DecisionVerdict.Rejected.Reason reason, ApplicationFailure failure) {
    if (reason != DecisionVerdict.Rejected.Reason.INVALID_DECISION) {
      return Optional.empty();
    }
    return Optional.ofNullable(failure.getOriginalMessage());
  }

  private static DecisionVerdict rejected(
      DecisionVerdict.Rejected.Reason reason) {
    return new DecisionVerdict.Rejected(reason);
  }

  private SignalVerdict signalled(ProcessRun run, Signal signal,
      IdempotencyKey delivery) {
    UpdateOptions<Void> options = UpdateOptions.newBuilder(Void.class)
        .setUpdateName(RunWorkflow.SIGNAL_UPDATE)
        .setUpdateId(signal.id().value())
        .setWaitForStage(WorkflowUpdateStage.COMPLETED).build();
    SignalInput input = new SignalInput(signal.id().value(), delivery.value(),
        signal.activation().value(), signal.eventName());
    try {
      stubOf(run).startUpdate(options, input).getResult();
      return new SignalVerdict.Accepted();
    } catch (WorkflowNotFoundException closed) {
      return new SignalVerdict.Rejected(
          SignalVerdict.Rejected.Reason.RUN_CLOSED);
    } catch (WorkflowUpdateException refused) {
      return signalVerdictOf(refused);
    }
  }

  /**
   * NOTE: o motivo que não é do {@link AdHocVerdict} segue como falha: é o da
   * execução que ainda não começou, e a mensagem chega de novo.
   */
  private AdHocVerdict askedAdHoc(ProcessRun run, IdempotencyKey request,
      String update, Object asked) {
    UpdateOptions<Void> options = UpdateOptions.newBuilder(Void.class)
        .setUpdateName(update).setUpdateId(request.value())
        .setWaitForStage(WorkflowUpdateStage.COMPLETED).build();
    try {
      stubOf(run).startUpdate(options, asked).getResult();
      return new AdHocVerdict.Accepted();
    } catch (WorkflowNotFoundException closed) {
      return new AdHocVerdict.Rejected(
          AdHocVerdict.Rejected.Reason.RUN_CLOSED);
    } catch (WorkflowUpdateException refused) {
      return adHocVerdictOf(refused);
    }
  }

  private static AdHocVerdict adHocVerdictOf(
      WorkflowUpdateException refused) {
    if (refused.getCause() instanceof ApplicationFailure failure) {
      for (AdHocVerdict.Rejected.Reason reason : AdHocVerdict.Rejected.Reason
          .values()) {
        if (reason.value().equals(failure.getType())) {
          return new AdHocVerdict.Rejected(reason);
        }
      }
    }
    throw refused;
  }

  private static AdHocOpening openingOf(AdHocCommand.Open open,
      IdempotencyKey delivery) {
    return new AdHocOpening(open.requestId().value(), delivery.value(),
        open.name(), open.instructions().orElse(null),
        open.dueAt().map(Instant::toString).orElse(null),
        candidatesOf(open.candidates()));
  }

  private static List<AssigneeView> candidatesOf(TaskCandidates candidates) {
    return candidates.all().stream()
        .map(candidate -> new AssigneeView(candidate.kind().value(),
            candidate.id()))
        .toList();
  }

  /**
   * A recusa do validador do update do sinal como veredito; recusa de outro
   * tipo é falha, e a mensagem fica na fila.
   */
  private static SignalVerdict signalVerdictOf(
      WorkflowUpdateException refused) {
    if (!(refused.getCause() instanceof ApplicationFailure failure)) {
      throw refused;
    }
    for (SignalVerdict.Rejected.Reason reason : SignalVerdict.Rejected.Reason
        .values()) {
      if (reason.value().equals(failure.getType())) {
        return new SignalVerdict.Rejected(reason);
      }
    }
    throw refused;
  }

  private ResolutionVerdict resolved(ProcessRun run, Resolution resolution,
      IdempotencyKey delivery) {
    UpdateOptions<Void> options = UpdateOptions.newBuilder(Void.class)
        .setUpdateName(RunWorkflow.RESOLVE_UPDATE)
        .setUpdateId(delivery.value())
        .setWaitForStage(WorkflowUpdateStage.COMPLETED).build();
    try {
      stubOf(run).startUpdate(options, inputOf(resolution, delivery))
          .getResult();
      return new ResolutionVerdict.Accepted();
    } catch (WorkflowNotFoundException closed) {
      return new ResolutionVerdict.Rejected(
          ResolutionVerdict.Rejected.Reason.RUN_CLOSED, Optional.empty());
    } catch (WorkflowUpdateException refused) {
      return resolutionVerdictOf(refused);
    }
  }

  /**
   * A recusa do validador do update da resolução como veredito; a resolução
   * que não serve à etapa ({@code invalid_resolution}) leva a frase do
   * interpretador. Recusa de outro tipo é falha, e a mensagem fica na fila.
   */
  private static ResolutionVerdict resolutionVerdictOf(
      WorkflowUpdateException refused) {
    if (!(refused.getCause() instanceof ApplicationFailure failure)) {
      throw refused;
    }
    for (ResolutionVerdict.Rejected.Reason reason : ResolutionVerdict.Rejected.Reason
        .values()) {
      if (reason.value().equals(failure.getType())) {
        Optional<String> message = reason == ResolutionVerdict.Rejected.Reason.INVALID_RESOLUTION
            ? Optional.ofNullable(failure.getOriginalMessage())
            : Optional.empty();
        return new ResolutionVerdict.Rejected(reason, message);
      }
    }
    throw refused;
  }

  private static ResolutionInput inputOf(Resolution resolution,
      IdempotencyKey delivery) {
    ResolutionRequest chosen = resolution.request();
    Optional<TaskAssignee> assignee = chosen.assignee();
    return new ResolutionInput(delivery.value(),
        resolution.incident().value(), resolution.activation().value(),
        chosen.kind().value(), chosen.exit().orElse(null), chosen.values(),
        assignee.map(found -> found.kind().value()).orElse(null),
        assignee.map(TaskAssignee::id).orElse(null),
        chosen.note().orElse(null), resolution.uncheckedFields());
  }

  private static DecisionInput inputOf(Decision decision,
      IdempotencyKey delivery) {
    return new DecisionInput(delivery.value(), decision.task().value(),
        decision.activation().value(), decision.step(),
        decision.action().value(), decision.exits(), decision.values(),
        decision.note().orElse(null), decision.exception().orElse(null),
        decision.uncheckedFields());
  }

  /**
   * O cancelamento de um workflow encerrado não muda nada; o "não encontrado"
   * de um workflow que nunca começou diz que o motor não conhece a execução.
   * WHY: o Temporal aceita calado o cancelamento de um workflow encerrado, e só
   * o estado, lido antes do pedido, permite registrar que ele não mudou nada.
   */
  private boolean cancelled(WorkflowStub stub, ProcessRun run,
      CommandContext cause) {
    try {
      WorkflowExecutionStatus found = stub.describe().getStatus();
      stub.cancel();
      if (CLOSED.contains(found)) {
        tell("Workflow encerrado; o cancelamento não muda nada", run, cause);
      }
      return true;
    } catch (WorkflowNotFoundException neverStarted) {
      tell("Workflow nunca iniciado; o cancelamento fecha a projeção", run,
          cause);
      return false;
    }
  }

  /**
   * WHY: encerrar um workflow já fechado ou que nunca começou não tem o que
   * fazer; a repetição do encerramento, depois de uma falha no meio da
   * migração, precisa seguir sem erro.
   */
  private void terminated(ProcessRun run, String reason,
      CommandContext cause) {
    try {
      stubOf(run).terminate(reason);
    } catch (WorkflowNotFoundException notOpen) {
      tell("Workflow já encerrado ou desconhecido; o encerramento não muda"
          + " nada", run, cause);
    }
  }

  /**
   * Registra o pedido que o motor não precisou cumprir, com as chaves da
   * execução e da operação. WHY: a chamada ao Temporal roda no pool de workers,
   * onde as chaves da mensagem não chegam.
   */
  private static void tell(String outcome, ProcessRun run,
      CommandContext cause) {
    LogContext.during(logFieldsOf(run, cause),
        () -> LOG.infof("%s run=%s", outcome, run.id().value()));
  }

  /**
   * NOTE: a execução já encerrada não é logada aqui; a rota que difunde o
   * sinal a cita na linha dela, com o workspace e a operação da mensagem.
   */
  @Override
  public Uni<Boolean> deliver(RunId run, SignalBroadcast broadcast) {
    return blocking(() -> {
      try {
        client.newUntypedWorkflowStub(run.value()).signal("signalBroadcast",
            broadcast);
        return true;
      } catch (WorkflowNotFoundException closed) {
        return false;
      }
    });
  }

  /**
   * NOTE: a recusa não é logada aqui: o workflow diz por que a mensagem não
   * mudou nada, e a rota, no que ela deu.
   */
  @Override
  public Uni<MessageVerdict> deliver(RunId run, AddressedMessage message) {
    return blocking(() -> verdictOn(run, message));
  }

  private MessageVerdict verdictOn(RunId run, AddressedMessage message) {
    UpdateOptions<MessageVerdict.Accepted> options = UpdateOptions
        .newBuilder(MessageVerdict.Accepted.class)
        .setUpdateName(RunWorkflow.MESSAGE_UPDATE)
        .setWaitForStage(WorkflowUpdateStage.COMPLETED).build();
    try {
      return client.newUntypedWorkflowStub(run.value())
          .startUpdate(options, message).getResult();
    } catch (WorkflowNotFoundException closed) {
      return new MessageVerdict.Rejected(
          MessageVerdict.Rejected.Reason.RUN_CLOSED);
    } catch (WorkflowUpdateException refused) {
      return messageVerdictOf(refused);
    }
  }

  /**
   * A recusa do validador do update da mensagem como veredito; recusa de outro
   * tipo é falha, e a mensagem fica na fila.
   */
  private static MessageVerdict messageVerdictOf(
      WorkflowUpdateException refused) {
    if (refused.getCause() instanceof ApplicationFailure failure) {
      for (MessageVerdict.Rejected.Reason reason : MessageVerdict.Rejected.Reason
          .values()) {
        if (reason.value().equals(failure.getType())) {
          return new MessageVerdict.Rejected(reason);
        }
      }
    }
    throw refused;
  }

  /** O sinal a um workflow já encerrado não muda nada. */
  private void onOpenWorkflow(ProcessRun run, CommandContext cause,
      Consumer<WorkflowStub> action) {
    try {
      action.accept(stubOf(run));
    } catch (WorkflowNotFoundException closed) {
      tell("Workflow encerrado; o pedido não muda nada", run, cause);
    }
  }

  private EngineState stateOf(WorkflowStub stub) {
    WorkflowExecutionStatus status = stub.describe().getStatus();
    return switch (status) {
      case WORKFLOW_EXECUTION_STATUS_RUNNING,
          WORKFLOW_EXECUTION_STATUS_CONTINUED_AS_NEW ->
        stub
            .query("view", RunView.class).paused()
                ? new EngineState.Paused()
                : new EngineState.Running();
      case WORKFLOW_EXECUTION_STATUS_COMPLETED -> closedWith(
          stub.getResult(RunView.class));
      case WORKFLOW_EXECUTION_STATUS_CANCELED -> new EngineState.Closed(
          Closing.Cause.CANCELLED, Optional.empty(), Optional.empty());
      default -> new EngineState.Closed(Closing.Cause.FAILED,
          Optional.empty(), Optional.of(failureOf(status)));
    };
  }

  /** O motivo do encerramento sem o Fim, na língua de quem lê o cartão. */
  private static String failureOf(WorkflowExecutionStatus status) {
    return switch (status) {
      case WORKFLOW_EXECUTION_STATUS_TERMINATED ->
        "A execução foi encerrada no motor.";
      case WORKFLOW_EXECUTION_STATUS_TIMED_OUT ->
        "A execução passou do prazo no motor.";
      default -> "A execução falhou no motor.";
    };
  }

  private static EngineState closedWith(RunView view) {
    if (RunView.COMPLETED.equals(view.status())) {
      return new EngineState.Closed(Closing.Cause.COMPLETED,
          Optional.of(new Outcome(kindOf(view.outcomeKind()),
              view.outcomeLabel())),
          Optional.empty());
    }
    Closing.Cause cause = RunView.CANCELLED.equals(view.status())
        ? Closing.Cause.CANCELLED
        : Closing.Cause.FAILED;
    return new EngineState.Closed(cause, Optional.empty(),
        Optional.ofNullable(view.reason()));
  }

  private static Outcome.Kind kindOf(String value) {
    for (Outcome.Kind kind : Outcome.Kind.values()) {
      if (kind.value().equals(value)) {
        return kind;
      }
    }
    return Outcome.Kind.OTHER;
  }

  private WorkflowStub stubOf(ProcessRun run) {
    return client.newUntypedWorkflowStub(run.id().value());
  }

  private static <T> Uni<T> blocking(Supplier<T> call) {
    return Uni.createFrom().item(call)
        .runSubscriptionOn(Infrastructure.getDefaultWorkerPool());
  }
}
