package dev.processplatform.board.consumer.adapters.in.queue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TraceParent;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code commands}: o lote da {@code board-inbox} (ADR 0040), com o
 * evento do barramento no corpo de cada mensagem. Cada mensagem é aplicada
 * sozinha, uma por vez, e a resposta lista em {@code batchItemFailures} só as
 * que falharam, que o SQS entrega de novo e, depois das tentativas, leva para
 * a DLQ; a repetição de uma mensagem já aplicada cai no recibo do
 * {@code eventId} e não muda nada.
 *
 * <p>
 * Cada mensagem loga com as chaves de correlação dela no MDC e mede a idade
 * do fato ao chegar ({@code MessageAge}); o marco aplicado mede também o
 * atraso até o cartão atualizado ({@code MilestoneToCardDelay}).
 */
@Named("commands")
public class CommandsHandler implements RequestStreamHandler {

  static final Duration MESSAGE_TIMEOUT = Duration.ofSeconds(10);
  private static final Logger LOG = Logger.getLogger(CommandsHandler.class);
  private static final String MALFORMED_MESSAGE = "malformed_message";

  private final ObjectMapper json;
  private final Inbox inbox;
  private final MetricLines metrics;
  private final Clock clock;

  @Inject
  public CommandsHandler(ObjectMapper json, Inbox inbox) {
    this(json, inbox, MetricLines.ofThisApplication(), Clock.systemUTC());
  }

  CommandsHandler(ObjectMapper json, Inbox inbox, MetricLines metrics,
      Clock clock) {
    this.json = Objects.requireNonNull(json, "json");
    this.inbox = Objects.requireNonNull(inbox, "inbox");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    JsonNode batch = json.readTree(input);
    List<String> failed = new ArrayList<>();
    int messages = 0;
    for (JsonNode queueRecord : batch.path("Records")) {
      messages++;
      String messageId = queueRecord.path("messageId").asText("");
      if (!handled(messageId, queueRecord.path("body").asText(""))) {
        failed.add(messageId);
      }
    }
    LOG.infof("Inbox batch handled messages=%d failed=%d", messages,
        failed.size());
    json.writeValue(output, response(failed));
  }

  private boolean handled(String messageId, String body) {
    JsonNode event = eventOf(body);
    try (MessageSpan span = MessageSpan.process(
        event.path("detail-type").asText(""),
        TraceParent.of(event.path("detail")))) {
      return handled(messageId, event, span);
    }
  }

  private boolean handled(String messageId, JsonNode event, MessageSpan span) {
    Optional<InboxMessage> message = InboxMessage.of(messageId, event);
    if (message.isEmpty()) {
      span.failed(MALFORMED_MESSAGE);
      LOG.warnf("Inbox message without the bus event; it goes back to the"
          + " queue and then to the DLQ messageId=%s", messageId);
      return false;
    }
    InboxMessage received = message.get();
    try (LogContext scope = LogContext.open(LogContext.ofMessage(
        received.workspaceId(), received.correlationId(), received.body()))) {
      measureAge(received, MetricLines.MESSAGE_AGE);
      return applied(received, span);
    }
  }

  private void measureAge(InboxMessage message, String metric) {
    message.occurredAt().ifPresent(occurredAt -> metrics.milliseconds(metric,
        Duration.between(occurredAt, clock.instant()),
        Map.of("messageType", message.type())));
  }

  private JsonNode eventOf(String body) {
    try {
      return json.readTree(body);
    } catch (JsonProcessingException malformed) {
      return json.missingNode();
    }
  }

  private boolean applied(InboxMessage message, MessageSpan span) {
    try {
      Handling handling = inbox.apply(message).await()
          .atMost(MESSAGE_TIMEOUT);
      LOG.infof("Inbox message handled messageId=%s eventId=%s type=%s"
          + " result=%s detail=%s", message.messageId(), message.eventId(),
          message.type(), handling.kind(), handling.detail());
      if (InboxCommands.MILESTONE_REQUESTED.equals(message.type())
          && handling.kind() == Handling.Kind.APPLIED) {
        measureAge(message, MetricLines.MILESTONE_TO_CARD_DELAY);
      }
      return true;
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Inbox message failed; SQS delivers it again"
          + " messageId=%s eventId=%s type=%s", message.messageId(),
          message.eventId(), message.type());
      return false;
    }
  }

  private ObjectNode response(List<String> failed) {
    ObjectNode response = json.createObjectNode();
    ArrayNode failures = response.putArray("batchItemFailures");
    for (String messageId : failed) {
      failures.addObject().put("itemIdentifier", messageId);
    }
    return response;
  }
}
