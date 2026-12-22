package dev.processplatform.run.core.application.service;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ExternalSignalVerdict;
import dev.processplatform.run.core.domain.model.ExternalSignalVerdict.Refused;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Entrega ao motor o sinal que um sistema de fora mandou pela integração
 * ({@code run.external-signal-requested.v1}). O remetente não escolhe a
 * ativação: o sinal vai à ativação única que espera o evento. Zero ou mais de
 * uma recusa sem repetir. A execução de outro workspace responde como
 * inexistente (ADR 0033). A encerrada recusa com {@code run_closed} sem chegar
 * ao motor, porque o encerramento tira as ativações e não há a quem entregar.
 *
 * <p>
 * NOTE: a chave do sinal é {@code integrationId:senderKey}, a mesma que o
 * {@link DeliverSignal} usa para deduplicar a entrega no motor.
 */
public final class DeliverExternalSignal {

  public record Command(WorkspaceId workspace, RunId run, String integrationId,
      String senderKey, String eventName, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(integrationId, "integrationId");
      Objects.requireNonNull(senderKey, "senderKey");
      Objects.requireNonNull(eventName, "eventName");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final DeliverSignal deliverSignal;

  public DeliverExternalSignal(Runs runs, DeliverSignal deliverSignal) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.deliverSignal = Objects.requireNonNull(deliverSignal, "deliverSignal");
  }

  public Uni<ExternalSignalVerdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return runs.find(command.workspace(), command.run())
        .map(Optional::ofNullable)
        .flatMap(found -> found.isPresent()
            ? verdictOn(found.get(), command)
            : refused(Refused.Reason.RUN_NOT_FOUND));
  }

  private Uni<ExternalSignalVerdict> verdictOn(ProcessRun run,
      Command command) {
    if (run.isClosed()) {
      return refused(Refused.Reason.RUN_CLOSED);
    }
    List<ActivationId> waiting = run.activationsAwaitingSignal(
        command.eventName());
    if (waiting.isEmpty()) {
      return refused(Refused.Reason.ACTIVATION_NOT_WAITING);
    }
    if (waiting.size() > 1) {
      return refused(Refused.Reason.ACTIVATION_AMBIGUOUS);
    }
    return deliver(waiting.get(0), command);
  }

  private Uni<ExternalSignalVerdict> deliver(ActivationId activation,
      Command command) {
    Signal signal = new Signal(
        new IdempotencyKey(command.integrationId() + ":" + command.senderKey()),
        activation, command.eventName());
    return deliverSignal
        .execute(new DeliverSignal.Command(command.workspace(), command.run(),
            signal, command.context()))
        .map(ExternalSignalVerdict.Delivered::new);
  }

  private static Uni<ExternalSignalVerdict> refused(Refused.Reason reason) {
    return Uni.createFrom().item(new Refused(reason));
  }
}
