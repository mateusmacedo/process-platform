package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Entrega ao motor a mensagem que a API registrou para uma ativação
 * ({@code run.message-requested.v1}) e grava a recusa como
 * {@code run.message-rejected.v1}.
 *
 * <p>
 * NOTE: o motor é a guarda final da ativação que já não espera a mensagem; a
 * execução encerrada recusa com {@code run_closed} sem ir a ele. A mesma
 * mensagem entregue de novo depois do encerramento não grava recusa quando a
 * entrega já deixou um fato causado por ela ({@link HandledDeliveries}).
 */
public final class DeliverMessage {

  public record Command(WorkspaceId workspace, RunId run,
      AddressedMessage message, CommandContext context) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      Objects.requireNonNull(message, "message");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final RunTimeline timeline;
  private final MessageDelivery delivery;
  private final RejectMessage rejectMessage;

  public DeliverMessage(Runs runs, RunTimeline timeline,
      MessageDelivery delivery, Clock clock) {
    this.runs = Objects.requireNonNull(runs, "runs");
    this.timeline = Objects.requireNonNull(timeline, "timeline");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
    this.rejectMessage = new RejectMessage(runs, clock);
  }

  public Uni<MessageVerdict> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return RunLookup.require(runs, command.workspace(), command.run())
        .flatMap(run -> verdictOn(run, command));
  }

  private Uni<MessageVerdict> verdictOn(ProcessRun run, Command command) {
    if (run.isClosed()) {
      return onClosedRun(command);
    }
    return delivery.deliver(command.run(), command.message())
        .call(verdict -> recorded(verdict, command));
  }

  private Uni<MessageVerdict> onClosedRun(Command command) {
    MessageVerdict closed = new Rejected(Rejected.Reason.RUN_CLOSED);
    return HandledDeliveries
        .before(timeline, command.workspace(), command.run(),
            command.context().key())
        .call(handled -> Boolean.TRUE.equals(handled)
            ? Uni.createFrom().voidItem()
            : recorded(closed, command))
        .replaceWith(closed);
  }

  private Uni<?> recorded(MessageVerdict verdict, Command command) {
    return switch (verdict) {
      case Accepted accepted -> Uni.createFrom().voidItem();
      case Rejected rejected -> rejectMessage
          .execute(new RejectMessage.Command(command.workspace(),
              command.run(), command.message(), rejected,
              command.context()));
    };
  }
}
