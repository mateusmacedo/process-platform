package dev.processplatform.run.worker.adapters.in.queue;

import java.util.List;
import java.util.Optional;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.DeliverMessage;
import dev.processplatform.run.core.application.service.PublishMessage.Outcome;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * A mensagem que uma pessoa registrou pela tela da execução
 * ({@code run.message-requested.v1}) à ativação que ela endereça, com o
 * {@code DeliverMessage}; a recusa do motor sai como
 * {@code run.message-rejected.v1}.
 */
@ApplicationScoped
public class MessageRequestedRoute implements InboxRoute {

  private final DeliverMessage deliverMessage;
  private final MessageReport report;

  @Inject
  public MessageRequestedRoute(DeliverMessage deliverMessage) {
    this(deliverMessage, MetricLines.ofThisApplication());
  }

  MessageRequestedRoute(DeliverMessage deliverMessage, MetricLines metrics) {
    this.deliverMessage = deliverMessage;
    this.report = new MessageReport(metrics);
  }

  @Override
  public String type() {
    return "run.message-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    MessageTarget target = new MessageTarget(new RunId(body.text("runId")),
        new ActivationId(body.text("activationId")));
    AddressedMessage addressed = new AddressedMessage(body.text("messageId"),
        message.eventId(), target.activation().value(),
        body.text("messageName"), body.values("values"));
    return deliverMessage
        .execute(new DeliverMessage.Command(
            new WorkspaceId(message.workspaceId()), target.run(), addressed,
            message.context()))
        .invoke(verdict -> report.register(message,
            entryOf(message, addressed, target, MessageResult.of(verdict))))
        .replaceWith(OWN_LINE);
  }

  /**
   * NOTE: a mensagem endereçada só tem uma espera, a que a recebeu; quem a
   * registrou está na linha do tempo da execução, e não na linha de log.
   */
  private static MessageReport.Entry entryOf(InboxMessage message,
      AddressedMessage addressed, MessageTarget target,
      MessageResult result) {
    int received = result.received() ? 1 : 0;
    Outcome outcome = new Outcome(result, received, received,
        List.of(target), Optional.empty(), Optional.empty());
    return new MessageReport.Entry(MessageReport.Origin.SCREEN, "-",
        addressed.messageId(), addressed.messageName(), outcome);
  }
}
