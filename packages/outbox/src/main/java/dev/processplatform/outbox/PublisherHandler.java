package dev.processplatform.outbox;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.jboss.logging.Logger;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import jakarta.inject.Inject;
import jakarta.inject.Named;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * A função {@code publisher} (ADR 0040): o handler de lote do DynamoDB Streams
 * da tabela do serviço, escolhido por {@code QUARKUS_LAMBDA_HANDLER}, que
 * publica cada evento pendente inserido na outbox e devolve a falha parcial
 * em {@code batchItemFailures}. O resto do stream (agregados, recibos, fatos
 * que não são mensagem e a marcação do envio) passa sem efeito.
 *
 * <p>
 * WHY: no stream, a Lambda entrega de novo o lote a partir do menor
 * {@code itemIdentifier} que falhou, com todos os registros depois dele; por
 * isso o handler para no primeiro registro que falha e devolve só ele.
 *
 * <p>
 * NOTE: a lib não tem {@code beans.xml}; a aplicação de gatilhos não HTTP
 * liga a lib ao índice do Quarkus ({@code quarkus.index-dependency.outbox}),
 * e só ela descobre este handler.
 */
@Named("publisher")
public class PublisherHandler implements RequestStreamHandler {

  static final Duration RECORD_TIMEOUT = Duration.ofSeconds(20);
  private static final String INSERT = "INSERT";
  private static final String REJECTED_EVENT = "rejected_event";
  private static final Logger LOG = Logger.getLogger(PublisherHandler.class);

  /** O que o lote fez, para a linha de resumo. */
  private record Batch(int published, int rejected, String failedAt) {
  }

  private final ObjectMapper json;
  private final OutboxPublisher publisher;

  @Inject
  public PublisherHandler(ObjectMapper json, OutboxPublisher publisher) {
    this.json = Objects.requireNonNull(json, "json");
    this.publisher = Objects.requireNonNull(publisher, "publisher");
  }

  @Override
  public void handleRequest(InputStream input, OutputStream output,
      Context context) throws IOException {
    JsonNode event = json.readTree(input);
    Batch batch = publishAll(event.path("Records"));
    LOG.infof("Outbox batch handled records=%d published=%d rejected=%d"
        + " failedAt=%s", event.path("Records").size(), batch.published(),
        batch.rejected(), batch.failedAt() == null ? "none" : batch.failedAt());
    json.writeValue(output, response(batch.failedAt()));
  }

  private Batch publishAll(JsonNode records) {
    int published = 0;
    int rejected = 0;
    for (JsonNode streamRecord : records) {
      Map<String, AttributeValue> item = pendingInsert(streamRecord);
      if (item.isEmpty()) {
        continue;
      }
      String sequence = streamRecord.path("dynamodb").path("SequenceNumber")
          .asText();
      try (
          MessageSpan span = MessageSpan.publish(OutboxItem.typeOf(item),
              OutboxItem.traceparentOf(item));
          LogContext scope = LogContext
              .open(OutboxItem.logFieldsOf(item, json))) {
        Optional<Publication> outcome = publication(item, sequence, span);
        if (outcome.isEmpty()) {
          return new Batch(published, rejected, sequence);
        }
        if (outcome.get() == Publication.PUBLISHED) {
          published++;
        } else {
          span.failed(REJECTED_EVENT);
          rejected++;
        }
      }
    }
    return new Batch(published, rejected, null);
  }

  private Optional<Publication> publication(Map<String, AttributeValue> item,
      String sequence, MessageSpan span) {
    try {
      return Optional
          .of(publisher.publish(item).await().atMost(RECORD_TIMEOUT));
    } catch (RuntimeException failure) {
      span.failed(failure);
      LOG.warnf(failure, "Outbox record failed; the batch resumes from it"
          + " sequenceNumber=%s", sequence);
      return Optional.empty();
    }
  }

  private static Map<String, AttributeValue> pendingInsert(
      JsonNode streamRecord) {
    if (!INSERT.equals(streamRecord.path("eventName").asText())) {
      return Map.of();
    }
    Map<String, AttributeValue> item = StreamImage
        .itemOf(streamRecord.path("dynamodb").path("NewImage"));
    if (!OutboxItem.isPending(item)) {
      return Map.of();
    }
    return item;
  }

  private ObjectNode response(String failedAt) {
    ObjectNode response = json.createObjectNode();
    ArrayNode failures = response.putArray("batchItemFailures");
    if (failedAt != null) {
      failures.addObject().put("itemIdentifier", failedAt);
    }
    return response;
  }
}
