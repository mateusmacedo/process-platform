package dev.processplatform.run.worker.adapters.in.queue;

import dev.processplatform.run.core.application.service.DeliverSignal;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O sinal que a API do {@code run} gravou ({@code run.signal-requested.v1},
 * comando interno, ADR 0043): vai ao workflow como o update {@code signal},
 * com o identificador do sinal como id, pelo {@code DeliverSignal} do
 * {@code run-core}; a recusa do motor sai como {@code run.signal-rejected.v1}.
 */
@ApplicationScoped
public class SignalRequestedRoute implements InboxRoute {

  private final DeliverSignal deliverSignal;

  public SignalRequestedRoute(DeliverSignal deliverSignal) {
    this.deliverSignal = deliverSignal;
  }

  @Override
  public String type() {
    return "run.signal-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    Signal signal = new Signal(new IdempotencyKey(body.text("signalId")),
        new ActivationId(body.text("activationId")), body.text("eventName"));
    return deliverSignal
        .execute(new DeliverSignal.Command(
            new WorkspaceId(message.workspaceId()),
            new RunId(body.text("runId")), signal, message.context()))
        .map(HandledMessage::ofSignal);
  }
}
