package dev.processplatform.task.consumer.adapters.in.queue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TraceParent;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * O handler de lote da fila de entrada do {@code task} na Lambda: lê cada
 * mensagem do SQS, uma por vez, entrega a {@link InboxMessages} e devolve em
 * {@code batchItemFailures} só as que falharam, que o evento do
 * serverless.yml liga com
 * {@code functionResponseType: ReportBatchItemFailures}.
 *
 * <p>
 * WHY: no SQS, a Lambda apaga da fila as mensagens que não voltam como falha;
 * as que voltam reaparecem depois da visibilidade e, esgotadas as entregas,
 * vão para a DLQ. Sem tempo para mais uma mensagem dentro do prazo da função,
 * as restantes voltam sem rodar, porque o estouro do prazo devolveria o lote
 * inteiro, inclusive o que já foi aplicado.
 */
@Named("commands")
public class CommandsHandler implements RequestStreamHandler {

  static final Duration MESSAGE_TIMEOUT = Duration.ofSeconds(20);
  private static final Logger LOG = Logger.getLogger(CommandsHandler.class);
  private static final String UNKNOWN = "unknown";

  private final ObjectMapper json;
  private final InboxMessages messages;
  private final MetricLines metrics;
  private final Clock clock;

  @Inject
  public CommandsHandler(ObjectMapper json, InboxMessages messages) {
    this(json, messages, MetricLines.ofThisApplication(), Clock.systemUTC());
  }

  CommandsHandler(ObjectMapper json, InboxMessages messages,
      MetricLines metrics, Clock clock) {
    this.json = Objects.requireNonNull(json, "json");
    this.messages = Objects.requireNonNull(messages, "messages");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  private record Queued(String messageId, String body) {
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    List<Queued> batch = queuedIn(json.readTree(input));
    List<String> failed = new ArrayList<>();
    int postponed = 0;
    for (Queued queued : batch) {
      if (!hasTimeForAnother(context)) {
        failed.add(queued.messageId());
        postponed++;
      } else if (!handled(queued)) {
        failed.add(queued.messageId());
      }
    }
    LOG.infof("Inbox batch handled messages=%d failed=%d postponed=%d",
        batch.size(), failed.size(), postponed);
    json.writeValue(output, response(failed));
  }

  private boolean handled(Queued queued) {
    JsonNode event = eventOf(queued.body());
    try (MessageSpan span = MessageSpan.process(
        event.path("detail-type").asText(""),
        TraceParent.of(event.path("detail")))) {
      return handled(queued, event, span);
    }
  }

  private boolean handled(Queued queued, JsonNode event, MessageSpan span) {
    InboxMessage message;
    try {
      message = InboxMessage.of(event);
    } catch (RuntimeException failure) {
      span.failed(failure);
      return failed(queued, null, failure);
    }
    try (LogContext scope = LogContext.open(LogContext.ofMessage(
        message.workspace().value(), message.correlationId(),
        message.body()))) {
      return applied(queued, message, span);
    }
  }

  private JsonNode eventOf(String body) {
    try {
      return json.readTree(body);
    } catch (IOException malformed) {
      return json.missingNode();
    }
  }

  private boolean applied(Queued queued, InboxMessage message,
      MessageSpan span) {
    try {
      measureAge(message);
      String left = messages.apply(message).await().atMost(MESSAGE_TIMEOUT);
      LOG.infof("Inbox message handled messageId=%s eventId=%s type=%s %s",
          queued.messageId(), message.eventId(), message.type(), left);
      warnOfDataCut(message);
      return true;
    } catch (RuntimeException failure) {
      span.failed(failure);
      return failed(queued, message, failure);
    }
  }

  /**
   * WHY: a pessoa vê a contagem na tarefa, mas quem opera só sabe pelo log que
   * um desenho leva mais dados do que cabem. A linha não traz nenhum valor.
   */
  private static void warnOfDataCut(InboxMessage message) {
    int omittedFields = ProcessDataBodies.omittedFieldsOf(message.body());
    if (omittedFields > 0) {
      LOG.warnf("Task opened with process data cut taskId=%s"
          + " omittedFields=%d", message.text("taskId"), omittedFields);
    }
  }

  private boolean failed(Queued queued, InboxMessage message,
      Exception failure) {
    LOG.warnf(failure,
        "Inbox message failed; it returns to the queue messageId=%s"
            + " type=%s eventId=%s",
        queued.messageId(), message == null ? UNKNOWN : message.type(),
        message == null ? UNKNOWN : message.eventId());
    return false;
  }

  private void measureAge(InboxMessage message) {
    message.occurredAt().ifPresent(occurredAt -> metrics.milliseconds(
        MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),
        Map.of("messageType", message.type())));
  }

  private static boolean hasTimeForAnother(Context context) {
    return context == null
        || context.getRemainingTimeInMillis() > MESSAGE_TIMEOUT.toMillis();
  }

  private static List<Queued> queuedIn(JsonNode event) {
    List<Queued> batch = new ArrayList<>();
    for (JsonNode queueRecord : event.path("Records")) {
      batch.add(new Queued(queueRecord.path("messageId").asText(),
          queueRecord.path("body").asText()));
    }
    return batch;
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
