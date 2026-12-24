package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O sinal publicado de fora pela integração
 * ({@code run.signal-publication-requested.v1}) a todas as execuções do
 * workspace que o escutam.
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

  public SignalPublicationRequestedRoute(BroadcastSignal broadcastSignal) {
    this.broadcastSignal = broadcastSignal;
  }

  @Override
  public String type() {
    return "run.signal-publication-requested.v1";
  }

  @Override
  public Uni<Void> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    if (!message.workspaceId().equals(body.text("workspaceId"))) {
      throw new MalformedMessage("workspace do corpo diferente do envelope");
    }
    String integrationId = body.text("integrationId");
    String signalName = body.text("signalName");
    return broadcastSignal
        .execute(new BroadcastSignal.Command(
            new WorkspaceId(message.workspaceId()), Optional.empty(),
            signalName, body.values("values"),
            integrationId + ":" + body.text("senderKey")))
        .invoke(heard -> LogContext.during(message.logFields(),
            () -> LOG.infof("Sinal externo difundido: sinal=%s execuções=%d"
                + " integração=%s eventId=%s", signalName, heard,
                integrationId, message.eventId())))
        .replaceWithVoid();
  }
}
