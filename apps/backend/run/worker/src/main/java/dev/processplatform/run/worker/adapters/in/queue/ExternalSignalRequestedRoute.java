package dev.processplatform.run.worker.adapters.in.queue;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.run.core.application.service.DeliverExternalSignal;
import dev.processplatform.run.core.domain.model.ExternalSignalVerdict;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Sinal de fora pela integração ({@code run.external-signal-requested.v1}) ao
 * motor, pelo {@code DeliverExternalSignal}. A recusa de domínio reconhece a
 * mensagem, com o motivo no log, e não vai à DLQ.
 */
@ApplicationScoped
public class ExternalSignalRequestedRoute implements InboxRoute {

  private static final Logger LOG = Logger.getLogger(
      ExternalSignalRequestedRoute.class);

  private final DeliverExternalSignal deliverExternalSignal;

  public ExternalSignalRequestedRoute(
      DeliverExternalSignal deliverExternalSignal) {
    this.deliverExternalSignal = deliverExternalSignal;
  }

  @Override
  public String type() {
    return "run.external-signal-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    if (!message.workspaceId().equals(body.text("workspaceId"))) {
      throw new MalformedMessage("workspace do corpo diferente do envelope");
    }
    String runId = body.text("runId");
    String integrationId = body.text("integrationId");
    return deliverExternalSignal
        .execute(new DeliverExternalSignal.Command(
            new WorkspaceId(message.workspaceId()), new RunId(runId),
            integrationId, body.text("senderKey"), body.text("eventName"),
            message.context()))
        .map(verdict -> switch (verdict) {
          case ExternalSignalVerdict.Refused(var reason) -> {
            LogContext.during(message.logFields(),
                () -> logRefusal(reason, message, runId, integrationId));
            yield OWN_LINE;
          }
          case ExternalSignalVerdict.Delivered(var delivery) ->
            HandledMessage.ofSignal(delivery) + " integrationId="
                + integrationId;
        });
  }

  private static void logRefusal(ExternalSignalVerdict.Refused.Reason reason,
      InboxMessage message, String runId, String integrationId) {
    LOG.warnf("Sinal externo recusado sem repetir: motivo=%s execução=%s"
        + " integração=%s eventId=%s", reason.value(), runId, integrationId,
        message.eventId());
  }
}
