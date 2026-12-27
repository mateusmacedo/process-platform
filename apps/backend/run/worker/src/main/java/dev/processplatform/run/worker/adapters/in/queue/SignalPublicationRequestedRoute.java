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
 * O sinal publicado de fora pela integração
 * ({@code run.signal-publication-requested.v1}) a todas as execuções do
 * workspace que o escutam e aos Inícios inscritos nele.
 *
 * <p>
 * NOTE: a entrega é identificada pela integração e pela chave do remetente,
 * para o reenvio do mesmo pedido não repetir o sinal.
 */
@ApplicationScoped
public class SignalPublicationRequestedRoute implements InboxRoute {

  private static final Logger LOG = Logger.getLogger(
      SignalPublicationRequestedRoute.class);

  private final BroadcastSignal broadcastSignal;
  private final SignalReach reached;

  @Inject
  public SignalPublicationRequestedRoute(BroadcastSignal broadcastSignal) {
    this(broadcastSignal, MetricLines.ofThisApplication());
  }

  SignalPublicationRequestedRoute(BroadcastSignal broadcastSignal,
      MetricLines metrics) {
    this.broadcastSignal = broadcastSignal;
    this.reached = new SignalReach(metrics);
  }

  @Override
  public String type() {
    return "run.signal-publication-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    if (!message.workspaceId().equals(body.text("workspaceId"))) {
      throw new MalformedMessage("workspace do corpo diferente do envelope");
    }
    String integrationId = body.text("integrationId");
    String signalName = body.text("signalName");
    return broadcastSignal
        .execute(new BroadcastSignal.Command(
            new WorkspaceId(message.workspaceId()), Optional.empty(),
            signalName, body.payload("values"),
            integrationId + ":" + body.text("senderKey"),
            message.context().chain(), message.context().correlationId()))
        .invoke(reach -> register(message, integrationId, signalName, reach))
        .replaceWith(OWN_LINE);
  }

  private void register(InboxMessage message, String integrationId,
      String signalName, BroadcastSignal.Reach reach) {
    List<String> closed = reach.closed().stream().map(RunId::value).toList();
    LogContext.during(message.logFields(),
        () -> LOG.infof("Sinal externo difundido: sinal=%s inscritas=%d"
            + " entregues=%d inícios=%d encerradas=%s integração=%s"
            + " eventId=%s", signalName, reach.subscribed(),
            reach.received().size(), reach.started(), closed, integrationId,
            message.eventId()));
    reached.measure(message, SignalReach.FROM_INTEGRATION, signalName, reach);
  }
}
