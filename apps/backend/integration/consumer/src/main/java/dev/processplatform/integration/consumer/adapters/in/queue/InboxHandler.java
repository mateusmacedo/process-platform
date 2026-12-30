package dev.processplatform.integration.consumer.adapters.in.queue;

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

import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.core.application.service.ShutDownWorkspace;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceClosure;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TraceParent;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * A função {@code inbox}: o lote da {@code integration-inbox}. Cada evento vai
 * ao fan-out, que cria uma entrega por inscrição assinante e a põe na fila de
 * entregas. A resposta lista em {@code batchItemFailures} só as mensagens que
 * falharam, e a que não é um evento do barramento também falha, para não sumir
 * em silêncio: a fila a entrega de novo e, depois das tentativas, leva à DLQ.
 *
 * <p>
 * WHY: o lote é conservador (5 mensagens) para o pior caso caber no tempo da
 * função. Repetir uma mensagem não duplica entrega: o fan-out é idempotente
 * pelo id derivado do par (inscrição, evento).
 */
@Named("inbox")
public class InboxHandler implements RequestStreamHandler {

  static final Duration MESSAGE_TIMEOUT = Duration.ofSeconds(10);

  private static final Logger LOG = Logger.getLogger(InboxHandler.class);
  private static final String MALFORMED_MESSAGE = "malformed_message";
  private static final String MESSAGE_TYPE = "messageType";
  private static final String WORKSPACE_DELETED = "workspace.deleted.v1";

  private final ObjectMapper json;
  private final FanOutEvent fanOut;
  private final ShutDownWorkspace shutDown;
  private final MetricLines metrics;
  private final Clock clock;

  @Inject
  public InboxHandler(ObjectMapper json, FanOutEvent fanOut,
      ShutDownWorkspace shutDown) {
    this(json, fanOut, shutDown, MetricLines.ofThisApplication(),
        Clock.systemUTC());
  }

  /**
   * NOTE: sem o desligamento, a exclusão de workspace volta para a fila em vez
   * de ser confirmada.
   */
  public InboxHandler(ObjectMapper json, FanOutEvent fanOut) {
    this(json, fanOut, null, MetricLines.ofThisApplication(),
        Clock.systemUTC());
  }

  InboxHandler(ObjectMapper json, FanOutEvent fanOut, MetricLines metrics,
      Clock clock) {
    this(json, fanOut, null, metrics, clock);
  }

  InboxHandler(ObjectMapper json, FanOutEvent fanOut,
      ShutDownWorkspace shutDown, MetricLines metrics, Clock clock) {
    this.shutDown = shutDown;
    this.json = Objects.requireNonNull(json, "json");
    this.fanOut = Objects.requireNonNull(fanOut, "fanOut");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    JsonNode batch = json.readTree(input);
    List<String> failed = new ArrayList<>();
    for (JsonNode sqsRecord : batch.path("Records")) {
      String messageId = sqsRecord.path("messageId").asText("");
      if (!handled(messageId, sqsRecord.path("body").asText(""))) {
        failed.add(messageId);
      }
    }
    LOG.infof("Inbox batch handled messages=%d failed=%d",
        batch.path("Records").size(), failed.size());
    json.writeValue(output, BatchResponse.of(json, failed));
  }

  private boolean handled(String messageId, String body) {
    JsonNode message = messageOf(body);
    try (
        MessageSpan span = MessageSpan.process(
            message.path("detail-type").asText(""),
            TraceParent.of(message.path("detail")));
        LogContext scope = LogContext.open(BusEvent.logFieldsOf(message))) {
      return fannedOut(messageId, message, span);
    }
  }

  /** O corpo da mensagem; vazio, que não é um evento, quando não é JSON. */
  private JsonNode messageOf(String body) {
    try {
      return json.readTree(body);
    } catch (JsonProcessingException malformed) {
      return json.missingNode();
    }
  }

  private boolean fannedOut(String messageId, JsonNode message,
      MessageSpan span) {
    try {
      Optional<FanOutEvent.InboundEvent> event = BusEvent.of(message);
      if (event.isEmpty()) {
        span.failed(MALFORMED_MESSAGE);
        LOG.warnf("Inbox message without the bus event; it goes back to the"
            + " queue and then to the DLQ messageId=%s", messageId);
        return false;
      }
      measureAge(event.get());
      if (WORKSPACE_DELETED.equals(event.get().type())) {
        return shutDownWorkspace(messageId, message, event.get(), span);
      }
      int receivers = fanOut.execute(event.get()).await()
          .atMost(MESSAGE_TIMEOUT);
      LOG.infof("Inbox message fanned out messageId=%s eventId=%s type=%s"
          + " subscriptions=%d", messageId, event.get().eventId(),
          event.get().type(), receivers);
      return true;
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Inbox message failed; SQS delivers it again"
          + " messageId=%s", messageId);
      return false;
    }
  }

  /**
   * WHY: a exclusão de workspace não vai para o fan-out: o destino dela é este
   * serviço, que desliga o que recebe e envia.
   */
  private boolean shutDownWorkspace(String messageId, JsonNode message,
      FanOutEvent.InboundEvent event, MessageSpan span) {
    JsonNode body = message.path("detail").path("body");
    String deletedBy = body.path("deletedBy").asText("");
    if (!event.workspace().value().equals(body.path("workspaceId").asText(""))
        || deletedBy.isBlank()) {
      span.failed(MALFORMED_MESSAGE);
      LOG.warnf("Workspace deletion with an unreadable body; it goes back to"
          + " the queue and then to the DLQ messageId=%s", messageId);
      return false;
    }
    Objects.requireNonNull(shutDown, "shutDown");
    ShutDownWorkspace.Progress progress = new ShutDownWorkspace.Progress();
    try {
      ShutDownWorkspace.Report report = shutDown
          .execute(new WorkspaceClosure(event.workspace(),
              new PersonId(deletedBy), event.eventId(), event.occurredAt()),
              progress)
          .await().atMost(MESSAGE_TIMEOUT);
      LOG.infof("Workspace closed workspaceId=%s eventId=%s integrations=%d"
          + " subscriptions=%d", event.workspace().value(), event.eventId(),
          report.integrations(), report.subscriptions());
      return true;
    } finally {
      ShutDownWorkspace.Report done = progress.report();
      LOG.infof("Workspace shutdown progressed workspaceId=%s erased=%d"
          + " disabled=%d", event.workspace().value(), done.erased(),
          done.integrations() + done.subscriptions());
    }
  }

  /** A idade do evento ao chegar: o tempo entre o fato e este consumo. */
  private void measureAge(FanOutEvent.InboundEvent event) {
    metrics.milliseconds(MetricLines.MESSAGE_AGE,
        Duration.between(event.occurredAt(), clock.instant()),
        Map.of(MESSAGE_TYPE, event.type()));
  }
}
