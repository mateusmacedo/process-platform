package dev.processplatform.outbox;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * O lote do DynamoDB Streams na Lambda: lê os registros na ordem do shard,
 * entrega cada um a {@link StreamChanges} e devolve a falha parcial do lote em
 * {@code batchItemFailures}, que o evento do serverless.yml liga com
 * {@code functionResponseType: ReportBatchItemFailures}.
 *
 * <p>
 * WHY: no stream, a Lambda entrega de novo o lote a partir do menor
 * {@code itemIdentifier} que falhou, com todos os registros depois dele; por
 * isso o lote para no primeiro registro que falha e devolve só ele, sem
 * processar à toa o que vai voltar.
 *
 * <p>
 * NOTE: a classe não é um bean. Cada aplicação de gatilhos declara o próprio
 * handler {@code @Named("stream")}, que monta este lote com as
 * {@link StreamChanges} dela.
 */
public final class StreamBatch {

  static final Duration RECORD_TIMEOUT = Duration.ofSeconds(20);
  private static final Logger LOG = Logger.getLogger(StreamBatch.class);

  private final ObjectMapper json;
  private final StreamChanges changes;

  public StreamBatch(ObjectMapper json, StreamChanges changes) {
    this.json = Objects.requireNonNull(json, "json");
    this.changes = Objects.requireNonNull(changes, "changes");
  }

  public void handle(InputStream input, OutputStream output)
      throws IOException {
    List<StreamRecord> records = StreamRecord.allOf(json.readTree(input));
    Optional<String> failed = firstFailure(records);
    LOG.infof("Stream batch handled records=%d failedAt=%s", records.size(),
        failed.orElse("none"));
    json.writeValue(output, response(failed));
  }

  private Optional<String> firstFailure(List<StreamRecord> records) {
    for (StreamRecord change : records) {
      Optional<String> failed = failureWithContext(change);
      if (failed.isPresent()) {
        return failed;
      }
    }
    return Optional.empty();
  }

  /** Aplica o registro com as chaves de correlação dele no MDC. */
  private Optional<String> failureWithContext(StreamRecord change) {
    try (MessageSpan span = spanOf(change);
        LogContext scope = LogContext
            .open(LogContext.ofStreamImage(change.newImage(), json))) {
      return failureOf(change, span);
    }
  }

  private MessageSpan spanOf(StreamRecord change) {
    return changes.tracedType(change)
        .map(type -> MessageSpan.process(type,
            change.text(TraceParent.FIELD)))
        .orElseGet(MessageSpan::none);
  }

  private Optional<String> failureOf(StreamRecord change, MessageSpan span) {
    try {
      changes.apply(change).await().atMost(RECORD_TIMEOUT);
      return Optional.empty();
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure,
          "Stream record failed; the batch resumes from it"
              + " sequenceNumber=%s eventName=%s",
          change.sequenceNumber(), change.eventName());
      return Optional.of(change.sequenceNumber());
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
