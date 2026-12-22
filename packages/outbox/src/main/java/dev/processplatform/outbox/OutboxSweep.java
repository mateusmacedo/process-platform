package dev.processplatform.outbox;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jboss.logging.Logger;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

/**
 * A varredura da outbox (ADR 0032 e ADR 0040): lê o índice esparso
 * {@code gsi3}, que só guarda o que espera publicação, e republica pelo mesmo
 * publicador o evento gravado há mais de {@link #OVERDUE_AFTER}, um de cada
 * vez e até {@link #LIMIT} por execução; o resto fica para a execução
 * seguinte.
 *
 * <p>
 * WHY: a chave do índice é por workspace (ADR 0033), então a varredura lê o
 * índice inteiro com {@code Scan} e filtra pelo prazo, que o começo do
 * {@code gsi3sk} (o instante de largura fixa) permite comparar como texto. O
 * prazo é o dobro da agenda de 1 minuto, para o publicador do stream ter um
 * ciclo inteiro antes.
 */
public class OutboxSweep {

  static final Duration OVERDUE_AFTER = Duration.ofMinutes(2);
  static final int LIMIT = 100;
  private static final Logger LOG = Logger.getLogger(OutboxSweep.class);

  /** O que a execução fez: quantos achou, publicou e recusou. */
  public record Report(int found, int published, int rejected) {
  }

  private final DynamoDbAsyncClient dynamo;
  private final OutboxPublisher publisher;
  private final OutboxSettings settings;
  private final Clock clock;

  public OutboxSweep(DynamoDbAsyncClient dynamo, OutboxPublisher publisher,
      OutboxSettings settings, Clock clock) {
    this.dynamo = Objects.requireNonNull(dynamo, "dynamo");
    this.publisher = Objects.requireNonNull(publisher, "publisher");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Report> run() {
    String deadline = ItemAttributes
        .sortable(clock.instant().minus(OVERDUE_AFTER));
    return overdue(deadline, null, List.of())
        .flatMap(this::republished);
  }

  private Uni<List<Map<String, AttributeValue>>> overdue(String deadline,
      Map<String, AttributeValue> start,
      List<Map<String, AttributeValue>> found) {
    return Uni.createFrom()
        .completionStage(() -> dynamo.scan(page(deadline, start)))
        .flatMap(page -> {
          List<Map<String, AttributeValue>> collected = upToLimit(found, page);
          if (collected.size() >= LIMIT || !hasMore(page)) {
            return Uni.createFrom().item(collected);
          }
          return overdue(deadline, page.lastEvaluatedKey(), collected);
        });
  }

  private ScanRequest page(String deadline,
      Map<String, AttributeValue> start) {
    ScanRequest.Builder request = ScanRequest.builder()
        .tableName(settings.tableName()).indexName(OutboxItem.PENDING_INDEX)
        .filterExpression("#pendingSort < :deadline")
        .expressionAttributeNames(
            Map.of("#pendingSort", OutboxItem.PENDING_SORT))
        .expressionAttributeValues(
            Map.of(":deadline", ItemAttributes.text(deadline)));
    if (start != null) {
      request.exclusiveStartKey(start);
    }
    return request.build();
  }

  private static List<Map<String, AttributeValue>> upToLimit(
      List<Map<String, AttributeValue>> found, ScanResponse page) {
    List<Map<String, AttributeValue>> collected = new ArrayList<>(found);
    for (Map<String, AttributeValue> item : page.items()) {
      if (collected.size() == LIMIT) {
        break;
      }
      collected.add(item);
    }
    return collected;
  }

  private static boolean hasMore(ScanResponse page) {
    return page.hasLastEvaluatedKey() && !page.lastEvaluatedKey().isEmpty();
  }

  private Uni<Report> republished(List<Map<String, AttributeValue>> items) {
    return Multi.createFrom().iterable(items).onItem()
        .transformToUniAndConcatenate(this::republish).collect().asList()
        .map(outcomes -> reportOf(items.size(), outcomes));
  }

  private Uni<Publication> republish(Map<String, AttributeValue> item) {
    LOG.warnf("Outbox event overdue, republished by the sweep pk=%s",
        item.get(ItemAttributes.PARTITION_KEY).s());
    return publisher.publish(item);
  }

  private static Report reportOf(int found, List<Publication> outcomes) {
    int published = 0;
    for (Publication outcome : outcomes) {
      if (outcome == Publication.PUBLISHED) {
        published++;
      }
    }
    return new Report(found, published, outcomes.size() - published);
  }
}
