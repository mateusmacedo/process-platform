package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Optional;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.PublishMessage;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * A mensagem publicada de fora pela integração
 * ({@code run.message-publication-requested.v1}) à espera de uma execução do
 * workspace, pelo nome e pelas chaves de correlação, com o
 * {@code PublishMessage}.
 *
 * <p>
 * NOTE: a mensagem é identificada pela integração e pela chave do remetente,
 * para o reenvio do mesmo pedido não entregá-la de novo.
 */
@ApplicationScoped
public class MessagePublicationRequestedRoute implements InboxRoute {

  private final PublishMessage publishMessage;
  private final MessageReport report;

  @Inject
  public MessagePublicationRequestedRoute(PublishMessage publishMessage) {
    this(publishMessage, MetricLines.ofThisApplication());
  }

  MessagePublicationRequestedRoute(PublishMessage publishMessage,
      MetricLines metrics) {
    this.publishMessage = publishMessage;
    this.report = new MessageReport(metrics);
  }

  @Override
  public String type() {
    return "run.message-publication-requested.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    if (!message.workspaceId().equals(body.text("workspaceId"))) {
      throw new MalformedMessage("workspace do corpo diferente do envelope");
    }
    String integrationId = body.text("integrationId");
    String messageName = body.text("messageName");
    String messageId = integrationId + ":" + body.text("senderKey");
    return publishMessage
        .execute(new PublishMessage.Command(
            new WorkspaceId(message.workspaceId()), Optional.empty(),
            messageName, body.payload("values"), messageId,
            message.eventId(), Optional.empty(), message.context().chain(),
            message.context().correlationId()))
        .invoke(outcome -> report.register(message,
            new MessageReport.Entry(MessageReport.Origin.INTEGRATION,
                integrationId, messageId, messageName, outcome)))
        .replaceWith(OWN_LINE);
  }
}
