package dev.playground.board.consumer.adapters.in.stream;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.outbox.LogContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jboss.logging.Logger;

/**
 * O handler de lote do DynamoDB Streams na Lambda: lê os registros na ordem
 * do shard, entrega cada um a {@link Changes} e devolve a falha parcial do
 * lote em {@code batchItemFailures}, que o evento do serverless.yml liga com
 * {@code functionResponseType: ReportBatchItemFailures}.
 *
 * <p>
 * WHY: no stream, a Lambda entrega de novo o lote a partir do menor
 * {@code itemIdentifier} que falhou, com todos os registros depois dele; por
 * isso o handler para no primeiro registro que falha e devolve só ele, sem
 * processar à toa o que vai voltar.
 */
@Named("stream")
public class StreamHandler implements RequestStreamHandler {

  static final Duration RECORD_TIMEOUT = Duration.ofSeconds(20);
  private static final Logger LOG = Logger.getLogger(StreamHandler.class);

  private final ObjectMapper json;
  private final Changes changes;

  @Inject
  public StreamHandler(ObjectMapper json, Changes changes) {
    this.json = Objects.requireNonNull(json, "json");
    this.changes = Objects.requireNonNull(changes, "changes");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    List<ChangeRecord> records = ChangeRecord.allOf(json.readTree(input));
    Optional<String> failed = firstFailure(records);
    LOG.infof("Stream batch handled records=%d failedAt=%s", records.size(),
        failed.orElse("none"));
    json.writeValue(output, response(failed));
  }

  private Optional<String> firstFailure(List<ChangeRecord> records) {
    for (ChangeRecord change : records) {
      Optional<String> failed = failureWithContext(change);
      if (failed.isPresent()) {
        return failed;
      }
    }
    return Optional.empty();
  }

  /** Aplica o registro com as chaves de correlação dele no MDC. */
  private Optional<String> failureWithContext(ChangeRecord change) {
    LogContext.fill(logFieldsOf(change));
    try {
      return failureOf(change);
    } finally {
      LogContext.clear();
    }
  }

  private Optional<String> failureOf(ChangeRecord change) {
    try {
      changes.apply(change).await().atMost(RECORD_TIMEOUT);
      return Optional.empty();
    } catch (RuntimeException failure) {
      LOG.warnf(failure,
          "Stream record failed; the batch resumes from it"
              + " sequenceNumber=%s eventName=%s",
          change.sequenceNumber(), change.eventName());
      return Optional.of(change.sequenceNumber());
    }
  }

  /**
   * As chaves de correlação do item gravado: o workspace, a correlação e o que
   * o corpo cita, quando o item é da outbox; vazias nos outros itens.
   */
  private Map<String, String> logFieldsOf(ChangeRecord change) {
    JsonNode body = change.text("body").map(this::bodyOf)
        .orElseGet(json::createObjectNode);
    return LogContext.ofMessage(change.text("workspaceId").orElse(""),
        change.text("correlationId").orElse(""), body);
  }

  private JsonNode bodyOf(String text) {
    try {
      return json.readTree(text);
    } catch (JsonProcessingException unreadable) {
      return json.createObjectNode();
    }
  }

  private ObjectNode response(Optional<String> failed) {
    ObjectNode response = json.createObjectNode();
    ArrayNode failures = response.putArray("batchItemFailures");
    failed.ifPresent(sequence -> failures.addObject().put("itemIdentifier",
        sequence));
    return response;
  }
}
