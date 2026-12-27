package dev.processplatform.run.worker.adapters.in.queue;

import java.util.List;
import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * O sinal que uma execução lançou ({@code run.signal-thrown.v1}) às outras
 * execuções do workspace que o escutam e aos Inícios inscritos nele, pelo
 * {@code BroadcastSignal}.
 */
@ApplicationScoped
public class SignalThrownRoute implements InboxRoute {

  private static final Logger LOG = Logger.getLogger(SignalThrownRoute.class);

  private final BroadcastSignal broadcastSignal;
  private final SignalReach reached;

  @Inject
  public SignalThrownRoute(BroadcastSignal broadcastSignal) {
    this(broadcastSignal, MetricLines.ofThisApplication());
  }

  SignalThrownRoute(BroadcastSignal broadcastSignal, MetricLines metrics) {
    this.broadcastSignal = broadcastSignal;
    this.reached = new SignalReach(metrics);
  }

  @Override
  public String type() {
    return "run.signal-thrown.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    String runId = body.text("runId");
    String signalName = body.text("signalName");
    return broadcastSignal
        .execute(new BroadcastSignal.Command(
            new WorkspaceId(message.workspaceId()),
            Optional.of(new RunId(runId)), signalName, body.payload("values"),
            message.eventId(), message.context().chain(),
            message.context().correlationId()))
        .invoke(reach -> register(message, runId, signalName, reach))
        .replaceWith(OWN_LINE);
  }

  private void register(InboxMessage message, String runId,
      String signalName, BroadcastSignal.Reach reach) {
    List<String> closed = reach.closed().stream().map(RunId::value).toList();
    LogContext.during(message.logFields(),
        () -> LOG.infof("Sinal difundido: sinal=%s inscritas=%d entregues=%d"
            + " inícios=%d encerradas=%s lançou=%s eventId=%s", signalName,
            reach.subscribed(), reach.received().size(), reach.started(),
            closed, runId, message.eventId()));
    reached.measure(message, SignalReach.FROM_RUN, signalName, reach);
  }
}
