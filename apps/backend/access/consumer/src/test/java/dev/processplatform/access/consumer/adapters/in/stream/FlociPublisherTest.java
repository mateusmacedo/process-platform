package dev.processplatform.access.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.outbox.OutboxItem;
import dev.processplatform.outbox.OutboxPublisher;
import dev.processplatform.outbox.OutboxSettings;
import dev.processplatform.outbox.PublisherHandler;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Record;
import software.amazon.awssdk.services.dynamodb.model.Shard;
import software.amazon.awssdk.services.dynamodb.model.ShardIteratorType;
import software.amazon.awssdk.services.dynamodb.streams.DynamoDbStreamsAsyncClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;

/**
 * O publicador da outbox contra o Floci, sem implantar nada: o item do
 * {@code workspace.deleted.v1} entra na tabela
 * {@code process-platform-local-access} na forma da lib {@code outbox}, a mesma
 * que o {@code access} grava na exclusão, sai do stream pelo SDK e chega ao
 * handler {@code publisher} da lib, montado como na aplicação; o barramento de
 * domínio aceita o evento e o item deixa de esperar publicação. Cada teste usa
 * um workspace novo, apagado no fim.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, como o {@code FlociPublisherTest}
 * do {@code board-consumer}, porque o consumidor só tem o runtime da Lambda.
 * A fila de entrada do {@code run} não é lida aqui: o worker do {@code run}
 * no Floci a disputa, e a entrega na fila é do teste de ponta a ponta do
 * cancelamento.
 */
@Tag("floci")
class FlociPublisherTest {

  private static final String TABLE = "process-platform-local-access";
  private static final String BUS = "process-platform-local-domain";
  private static final String TYPE = "workspace.deleted.v1";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration WAIT = Duration.ofSeconds(30);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final StaticCredentialsProvider FAKE = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));

  private final ClientOverrideConfiguration patience = ClientOverrideConfiguration
      .builder().apiCallAttemptTimeout(Duration.ofSeconds(30))
      .apiCallTimeout(PATIENCE).build();
  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE).overrideConfiguration(patience).build();
  private final DynamoDbStreamsAsyncClient streams = DynamoDbStreamsAsyncClient
      .builder().endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE).overrideConfiguration(patience).build();
  private final EventBridgeAsyncClient events = EventBridgeAsyncClient
      .builder().endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE).overrideConfiguration(patience).build();
  private final Clock clock = Clock.systemUTC();
  private final String workspace = "w-floci-" + UUID.randomUUID();
  private final String eventId = UUID.randomUUID().toString();
  private final OutboxSettings settings = new OutboxSettings(TABLE,
      awaited(events.describeEventBus(request -> request.name(BUS))).arn());
  private final PublisherHandler handler = new PublisherHandler(JSON,
      new OutboxPublisher(dynamo, events, settings, clock));

  @AfterEach
  void removeTheEvent() {
    awaited(dynamo.deleteItem(
        request -> request.tableName(TABLE).key(key())));
  }

  @Test
  void publishesTheDeletionOfTheWorkspaceToTheDomainBus() throws IOException {
    List<String> iterators = latestIterators();

    awaited(dynamo.putItem(
        request -> request.tableName(TABLE).item(deletionEvent())));
    List<Record> delivered = recordsUntilTheEvent(iterators);

    assertEquals(0, handle(delivered).path("batchItemFailures").size());
    Map<String, AttributeValue> stored = stored();
    assertFalse(stored.containsKey("gsi3pk"));
    assertFalse(stored.containsKey("rejectedAt"));
  }

  private Map<String, AttributeValue> deletionEvent() {
    Instant now = clock.instant();
    String person = "p-floci-ana";
    String body = JSON.createObjectNode().put("workspaceId", workspace)
        .put("deletedBy", person).toString();
    OutboxEvent event = new OutboxEvent(eventId, TYPE, workspace, workspace,
        2, person, "floci-" + eventId, "floci-" + eventId, "access",
        now.toString(), body);
    return OutboxItem.of(workspace, event, now, now.plus(Duration.ofDays(7)),
        Messages.withSchemas(),
        new ChangeLog.Entry("workspace", ChangeLog.Scope.NONE));
  }

  private Map<String, AttributeValue> key() {
    return Map.of("pk",
        AttributeValue.fromS(OutboxItem.partition(workspace, eventId)), "sk",
        AttributeValue.fromS(OutboxItem.SORT_KEY));
  }

  private Map<String, AttributeValue> stored() {
    return awaited(dynamo.getItem(request -> request.tableName(TABLE)
        .consistentRead(true).key(key()))).item();
  }

  private List<String> latestIterators() {
    String streamArn = awaited(
        dynamo.describeTable(request -> request.tableName(TABLE))).table()
        .latestStreamArn();
    List<Shard> shards = awaited(streams.describeStream(request -> request
        .streamArn(streamArn))).streamDescription().shards();
    List<String> iterators = new ArrayList<>();
    for (Shard shard : shards) {
      if (shard.sequenceNumberRange().endingSequenceNumber() == null) {
        iterators.add(awaited(streams.getShardIterator(request -> request
            .streamArn(streamArn).shardId(shard.shardId())
            .shardIteratorType(ShardIteratorType.LATEST))).shardIterator());
      }
    }
    return iterators;
  }

  private List<Record> recordsUntilTheEvent(List<String> iterators) {
    List<Record> delivered = new ArrayList<>();
    List<String> current = new ArrayList<>(iterators);
    long deadline = System.nanoTime() + WAIT.toNanos();
    while (System.nanoTime() < deadline) {
      List<String> next = new ArrayList<>();
      for (String iterator : current) {
        var page = awaited(streams.getRecords(request -> request
            .shardIterator(iterator)));
        delivered.addAll(page.records());
        if (page.nextShardIterator() != null) {
          next.add(page.nextShardIterator());
        }
      }
      current = next;
      if (hasTheEvent(delivered)) {
        return delivered;
      }
    }
    throw new AssertionError("o evento da exclusão não chegou ao stream");
  }

  private boolean hasTheEvent(List<Record> delivered) {
    String partition = OutboxItem.partition(workspace, eventId);
    for (Record streamRecord : delivered) {
      Map<String, AttributeValue> image = streamRecord.dynamodb().newImage();
      if (image != null && image.containsKey("pk")
          && partition.equals(image.get("pk").s())) {
        return true;
      }
    }
    return false;
  }

  private JsonNode handle(List<Record> delivered) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    ArrayNode list = event.putArray("Records");
    for (Record streamRecord : delivered) {
      ObjectNode entry = list.addObject();
      entry.put("eventName", streamRecord.eventNameAsString());
      ObjectNode change = entry.putObject("dynamodb");
      change.put("SequenceNumber", streamRecord.dynamodb().sequenceNumber());
      change.set("NewImage", imageOf(streamRecord.dynamodb().newImage()));
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(event)), output, null);
    return JSON.readTree(output.toString(StandardCharsets.UTF_8));
  }

  private static ObjectNode imageOf(Map<String, AttributeValue> image) {
    ObjectNode node = JSON.createObjectNode();
    if (image == null) {
      return node;
    }
    for (Map.Entry<String, AttributeValue> entry : image.entrySet()) {
      AttributeValue value = entry.getValue();
      if (value.s() != null) {
        node.putObject(entry.getKey()).put("S", value.s());
      } else if (value.n() != null) {
        node.putObject(entry.getKey()).put("N", value.n());
      }
    }
    return node;
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }
}
