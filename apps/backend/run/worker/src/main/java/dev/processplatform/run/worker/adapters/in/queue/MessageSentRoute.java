package dev.processplatform.run.worker.adapters.in.queue;

import java.util.Optional;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.application.service.PublishMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * A mensagem que uma execução enviou ({@code run.message-sent.v1}) à espera de
 * outra execução do workspace, pelo nome e pelas chaves de correlação, com o
 * {@code PublishMessage}. O {@code eventId} do envio é o identificador da
 * mensagem, e o {@code retention}, o prazo que o processo de quem enviou
 * declara para ela.
 */
@ApplicationScoped
public class MessageSentRoute implements InboxRoute {

  private final PublishMessage publishMessage;
  private final MessageReport report;

  @Inject
  public MessageSentRoute(PublishMessage publishMessage) {
    this(publishMessage, MetricLines.ofThisApplication());
  }

  MessageSentRoute(PublishMessage publishMessage, MetricLines metrics) {
    this.publishMessage = publishMessage;
    this.report = new MessageReport(metrics);
  }

  @Override
  public String type() {
    return "run.message-sent.v1";
  }

  @Override
  public Uni<String> deliver(InboxMessage message) {
    MessageBody body = new MessageBody(message.body());
    String sender = body.text("runId");
    String messageName = body.text("messageName");
    return publishMessage
        .execute(new PublishMessage.Command(
            new WorkspaceId(message.workspaceId()),
            Optional.of(new RunId(sender)), messageName,
            body.payload("values"), message.eventId(), message.eventId(),
            body.optionalText("retention"), message.context().chain(),
            message.context().correlationId()))
        .invoke(outcome -> report.register(message,
            new MessageReport.Entry(MessageReport.Origin.RUN, sender,
                message.eventId(), messageName, outcome)))
        .replaceWith(OWN_LINE);
  }
}
