package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.inject.Named;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.assistance.core.application.service.CloseWorkspaceSuggestions;
import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TraceParent;

/**
 * A fila de entrada do serviço (ADR 0032): a exclusão de um espaço encerra as
 * sugestões dele. O que não é esse evento volta à fila até a DLQ.
 */
@Named("inbox")
public class InboxHandler implements RequestStreamHandler {

  private static final Logger LOG = Logger.getLogger(InboxHandler.class);
  private static final String WORKSPACE_DELETED = "workspace.deleted.v1";
  private static final Duration WAIT = Duration.ofSeconds(50);

  private final CloseWorkspaceSuggestions closeSuggestions;
  private final ObjectMapper json;
  private final Clock clock;
  private final MetricLines metrics = MetricLines.ofThisApplication();

  InboxHandler(CloseWorkspaceSuggestions closeSuggestions, ObjectMapper json,
      Clock clock) {
    this.closeSuggestions = closeSuggestions;
    this.json = json;
    this.clock = clock;
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    List<String> failed = new ArrayList<>();
    for (JsonNode delivery : json.readTree(input).path("Records")) {
      if (!isHandled(delivery)) {
        failed.add(delivery.path("messageId").asText());
      }
    }
    json.writeValue(output, BatchResponse.of(json, failed));
  }

  private boolean isHandled(JsonNode delivery) {
    JsonNode event = bodyOf(delivery);
    Optional<WorkspaceClosure> closure = closureOf(event);
    if (closure.isEmpty()) {
      LOG.warnf("Message is not a workspace deletion messageId=%s",
          delivery.path("messageId").asText());
      return false;
    }
    String workspaceId = closure.get().workspace().value();
    try (
        MessageSpan span = MessageSpan.process(WORKSPACE_DELETED,
            TraceParent.of(event.path("detail")));
        LogContext fields = LogContext
            .open(Map.of(LogContext.WORKSPACE_ID, workspaceId))) {
      measureAge(closure.get());
      return isClosed(closure.get(), span);
    }
  }

  private void measureAge(WorkspaceClosure closure) {
    metrics.milliseconds(MetricLines.MESSAGE_AGE,
        Duration.between(closure.closedAt(), clock.instant()),
        Map.of("messageType", WORKSPACE_DELETED));
  }

  private boolean isClosed(WorkspaceClosure closure, MessageSpan span) {
    try {
      int ended = closeSuggestions
          .execute(new CloseWorkspaceSuggestions.Command(closure)).await()
          .atMost(WAIT);
      LOG.infof("Workspace closed workspaceId=%s endedSuggestions=%d",
          closure.workspace().value(), ended);
      return true;
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.errorf(failure, "Workspace not closed workspaceId=%s",
          closure.workspace().value());
      return false;
    }
  }

  private static Optional<WorkspaceClosure> closureOf(JsonNode event) {
    JsonNode detail = event.path("detail");
    String eventId = detail.path("eventId").asText("");
    String workspaceId = detail.path("workspaceId").asText("");
    if (!WORKSPACE_DELETED.equals(event.path("detail-type").asText())
        || eventId.isBlank() || workspaceId.isBlank()) {
      return Optional.empty();
    }
    return instantOf(detail.path("occurredAt").asText(""))
        .map(closedAt -> new WorkspaceClosure(new WorkspaceId(workspaceId),
            eventId, closedAt));
  }

  private static Optional<Instant> instantOf(String text) {
    try {
      return Optional.of(Instant.parse(text));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  private JsonNode bodyOf(JsonNode delivery) {
    try {
      return json.readTree(delivery.path("body").asText());
    } catch (JsonProcessingException unreadable) {
      return json.missingNode();
    }
  }
}
