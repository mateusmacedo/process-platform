package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.inject.Named;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.assistance.consumer.config.Answering;
import dev.processplatform.assistance.core.application.service.AnswerSuggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.TraceParent;
import io.smallrye.mutiny.subscription.Cancellable;

/**
 * A fila das sugestões a responder. Volta à fila o que não é um pedido, o que
 * falhou e o que outra execução ainda responde.
 */
@Named("suggestions")
public class SuggestionsHandler implements RequestStreamHandler {

  private static final Logger LOG = Logger.getLogger(SuggestionsHandler.class);
  private static final String TYPE = "assistance.suggestion-requested.v1";
  private static final Messages REQUESTS = Messages
      .withSchemasAndCommands(Set.of(TYPE));
  private static final Duration WAIT = Duration.ofSeconds(140);

  private final Answering answering;
  private final MessageVisibility visibility;
  private final SuggestionReporting reporting;
  private final ObjectMapper json;
  private final Clock clock;

  SuggestionsHandler(Answering answering, MessageVisibility visibility,
      SuggestionReporting reporting, ObjectMapper json, Clock clock) {
    this.answering = answering;
    this.visibility = visibility;
    this.reporting = reporting;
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
    JsonNode message = bodyOf(delivery);
    String workspaceId = message.path("workspaceId").asText("");
    String suggestionId = message.path("suggestionId").asText("");
    if (!TYPE.equals(message.path("type").asText()) || workspaceId.isBlank()
        || suggestionId.isBlank()) {
      LOG.warnf("Message is not a suggestion request messageId=%s",
          delivery.path("messageId").asText());
      return false;
    }
    try (MessageSpan span = MessageSpan.process(TYPE, TraceParent.of(message),
        REQUESTS);
        LogContext fields = LogContext
            .open(Map.of(LogContext.WORKSPACE_ID, workspaceId,
                LogContext.SUGGESTION_ID, suggestionId))) {
      return answered(delivery, workspaceId, suggestionId, span);
    }
  }

  private boolean answered(JsonNode delivery, String workspaceId,
      String suggestionId, MessageSpan span) {
    measureQueue(delivery);
    Cancellable hidden = visibility
        .keep(delivery.path("receiptHandle").asText());
    try {
      SuggestionReport report = answering
          .answer(new AnswerSuggestion.Command(new WorkspaceId(workspaceId),
              new SuggestionId(suggestionId)))
          .await().atMost(WAIT);
      if (report == null) {
        return true;
      }
      reporting.report(report);
      return !SuggestionReport.IN_PROGRESS.equals(report.outcome());
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.errorf("Suggestion not answered suggestionId=%s cause=%s",
          suggestionId, failure.getClass().getSimpleName());
      return false;
    } finally {
      hidden.cancel();
    }
  }

  private void measureQueue(JsonNode delivery) {
    long sentAt = delivery.path("attributes").path("SentTimestamp").asLong(0);
    if (sentAt > 0) {
      reporting.queuedFor(Duration.between(Instant.ofEpochMilli(sentAt),
          clock.instant()));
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
