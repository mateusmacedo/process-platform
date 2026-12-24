package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O sinal que uma execução lançou ({@code run.signal-thrown.v1}) às outras
 * execuções do workspace que o escutam, pelo {@code BroadcastSignal}.
 */
@ApplicationScoped
public class SignalThrownRoute implements InboxRoute {

  private static final Logger LOG = Logger.getLogger(SignalThrownRoute.class);

  private final BroadcastSignal broadcastSignal;

  public SignalThrownRoute(BroadcastSignal broadcastSignal) {
    this.broadcastSignal = broadcastSignal;
  }

  @Override
  public String type() {
    return "run.signal-thrown.v1";
  }

  @Override
  public Uni<Void> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    String runId = body.text("runId");
    String signalName = body.text("signalName");
    return broadcastSignal
        .execute(new BroadcastSignal.Command(
            new WorkspaceId(message.workspaceId()),
            Optional.of(new RunId(runId)), signalName, body.values("values"),
            message.eventId()))
        .invoke(heard -> LogContext.during(message.logFields(),
            () -> LOG.infof("Sinal difundido: sinal=%s execuções=%d"
                + " lançou=%s eventId=%s", signalName, heard, runId,
                message.eventId())))
        .replaceWithVoid();
  }
}
