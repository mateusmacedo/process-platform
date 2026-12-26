package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.run.core.application.service.RejectAdHocActivity;
import dev.processplatform.run.core.application.service.RejectDecision;
import dev.processplatform.run.core.application.service.RejectMessage;
import dev.processplatform.run.core.application.service.RejectResolution;
import dev.processplatform.run.core.application.service.RejectSignal;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TaskId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O que o workflow aceitou e não pôde aplicar (a decisão, o sinal, a mensagem,
 * a resolução e o pedido de tarefa avulsa), traduzido no caso de uso do {@code run-core} que grava a
 * recusa.
 */
@ApplicationScoped
public class EngineRejections {

  private final RejectDecision rejectDecision;
  private final RejectSignal rejectSignal;
  private final RejectMessage rejectMessage;
  private final RejectResolution rejectResolution;
  private final RejectAdHocActivity rejectAdHocActivity;

  public EngineRejections(RejectDecision rejectDecision,
      RejectSignal rejectSignal, RejectMessage rejectMessage,
      RejectResolution rejectResolution,
      RejectAdHocActivity rejectAdHocActivity) {
    this.rejectDecision = rejectDecision;
    this.rejectSignal = rejectSignal;
    this.rejectMessage = rejectMessage;
    this.rejectResolution = rejectResolution;
    this.rejectAdHocActivity = rejectAdHocActivity;
  }

  Uni<ProcessRun> save(Rejection rejection) {
    DecisionVerdict.Rejected.Reason reason = byValue(
        DecisionVerdict.Rejected.Reason.values(),
        DecisionVerdict.Rejected.Reason::value, rejection.reason());
    return rejectDecision.execute(new RejectDecision.Command(
        new WorkspaceId(rejection.workspaceId()),
        new RunId(rejection.runId()), new TaskId(rejection.taskId()),
        new DecisionVerdict.Rejected(reason,
            Optional.ofNullable(rejection.message())),
        ActivityContexts.of(rejection.cause(), rejection.correlationId(),
            rejection)));
  }

  Uni<ProcessRun> save(SignalRejection rejection) {
    SignalVerdict.Rejected.Reason reason = byValue(
        SignalVerdict.Rejected.Reason.values(),
        SignalVerdict.Rejected.Reason::value, rejection.reason());
    return rejectSignal.execute(new RejectSignal.Command(
        new WorkspaceId(rejection.workspaceId()),
        new RunId(rejection.runId()),
        new Signal(new IdempotencyKey(rejection.signalId()),
            new ActivationId(rejection.activationId()),
            rejection.eventName()),
        new SignalVerdict.Rejected(reason),
        ActivityContexts.of(rejection.cause(), rejection.correlationId(),
            rejection)));
  }

  Uni<ProcessRun> save(MessageRejection rejection) {
    MessageVerdict.Rejected.Reason reason = byValue(
        MessageVerdict.Rejected.Reason.values(),
        MessageVerdict.Rejected.Reason::value, rejection.reason());
    return rejectMessage.execute(new RejectMessage.Command(
        new WorkspaceId(rejection.workspaceId()),
        new RunId(rejection.runId()),
        new AddressedMessage(rejection.messageId(), rejection.cause(),
            rejection.activationId(), rejection.messageName(), Map.of()),
        new MessageVerdict.Rejected(reason),
        ActivityContexts.of(rejection.cause(), rejection.correlationId(),
            rejection)));
  }

  Uni<ProcessRun> save(ResolutionRejection rejection) {
    ResolutionVerdict.Rejected.Reason reason = byValue(
        ResolutionVerdict.Rejected.Reason.values(),
        ResolutionVerdict.Rejected.Reason::value, rejection.reason());
    return rejectResolution.execute(new RejectResolution.Command(
        new WorkspaceId(rejection.workspaceId()),
        new RunId(rejection.runId()),
        new IncidentId(rejection.incidentId()),
        new ResolutionVerdict.Rejected(reason,
            Optional.ofNullable(rejection.message())),
        ActivityContexts.of(rejection.cause(), rejection.correlationId(),
            rejection)));
  }

  Uni<ProcessRun> save(AdHocRejection rejection) {
    AdHocVerdict.Rejected.Reason reason = byValue(
        AdHocVerdict.Rejected.Reason.values(),
        AdHocVerdict.Rejected.Reason::value, rejection.reason());
    return rejectAdHocActivity.execute(new RejectAdHocActivity.Command(
        new WorkspaceId(rejection.workspaceId()),
        new RunId(rejection.runId()), askedIn(rejection),
        new AdHocVerdict.Rejected(reason),
        ActivityContexts.of(rejection.cause(), rejection.correlationId(),
            rejection)));
  }

  /** NOTE: a recusa só leva o nome da tarefa pedida, e não o que ela dizia. */
  private static AdHocCommand askedIn(AdHocRejection rejection) {
    IdempotencyKey request = new IdempotencyKey(rejection.requestId());
    return rejection.activationId() == null
        ? new AdHocCommand.Open(request, rejection.name(), Optional.empty(),
            Optional.empty(), new TaskCandidates(List.of()))
        : new AdHocCommand.Cancel(request,
            new ActivationId(rejection.activationId()));
  }

  private static <R> R byValue(R[] reasons, Function<R, String> valueOf,
      String reason) {
    for (R known : reasons) {
      if (valueOf.apply(known).equals(reason)) {
        return known;
      }
    }
    throw new IllegalArgumentException("motivo de recusa desconhecido: "
        + reason);
  }
}
