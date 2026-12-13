package dev.playground.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.board.core.application.service.AddColumn;
import dev.playground.board.core.application.service.AdmitCapacityWaits;
import dev.playground.board.core.application.service.BoardTarget;
import dev.playground.board.core.application.service.ChooseDoneColumn;
import dev.playground.board.core.application.service.CreateBoard;
import dev.playground.board.core.application.service.CreateCard;
import dev.playground.board.core.application.service.EnableBoardRule;
import dev.playground.board.core.application.service.FollowDoneChildren;
import dev.playground.board.core.application.service.MoveCard;
import dev.playground.board.core.application.service.RunStarts;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.PersonId;
import dev.playground.board.core.domain.model.WorkspaceGrants;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.model.RunId;
import dev.playground.board.core.domain.port.out.Grants;
import dev.playground.board.persistence.CommandRecords;
import dev.playground.board.persistence.DynamoBindings;
import dev.playground.board.persistence.DynamoBoards;
import dev.playground.board.persistence.DynamoCapacityWaits;
import dev.playground.board.persistence.DynamoCards;
import dev.playground.board.persistence.DynamoColumns;
import dev.playground.board.persistence.DynamoReceipts;
import dev.playground.board.persistence.TableName;
import io.smallrye.mutiny.Uni;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DescribeTableRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.Record;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.Shard;
import software.amazon.awssdk.services.dynamodb.model.ShardIteratorType;
import software.amazon.awssdk.services.dynamodb.streams.DynamoDbStreamsAsyncClient;

/**
 * A política contra a tabela {@code playground-local-board} do Floci, sem
 * implantar nada: os comandos do núcleo gravam pelos adaptadores de verdade,
 * os registros saem do stream da tabela pelo SDK e chegam ao handler da
 * Lambda montado como na aplicação, uma vez e de novo. Cada teste usa um
 * workspace novo, apagado no fim.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, porque o consumidor só tem o
 * runtime da Lambda, cujo servidor de teste entrega um evento por vez, e o
 * que se confere aqui é o caminho do registro do stream até a tabela.
 */
@Tag("floci")
class FlociFollowChildrenTest {

  private static final String TABLE = "playground-local-board";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration STREAM_WAIT = Duration.ofSeconds(30);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final PersonId ANA = new PersonId("p-floci-ana");
  private static final String MOVED = "card.moved.v1";
  private static final String DEPLOYED = "board.consumer.deployed";
  private static final Duration POLL = Duration.ofMillis(500);

  private final ClientOverrideConfiguration patience = ClientOverrideConfiguration
      .builder().apiCallAttemptTimeout(Duration.ofSeconds(30))
      .apiCallTimeout(PATIENCE).build();
  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .overrideConfiguration(patience).build();
  private final DynamoDbStreamsAsyncClient streams = DynamoDbStreamsAsyncClient
      .builder().endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .overrideConfiguration(patience).build();
  private final Clock clock = Clock.systemUTC();
  private final TableName table = new TableName(TABLE);
  private final CommandRecords records = new CommandRecords(dynamo, table,
      new DynamoReceipts(dynamo, table, clock), clock);
  private final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(dynamo).build();
  private final DynamoBoards boards = new DynamoBoards(enhanced, table,
      records);
  private final DynamoColumns columns = new DynamoColumns(enhanced, table,
      records);
  private final DynamoCards cards = new DynamoCards(enhanced, table, records);
  private final DynamoBindings bindings = new DynamoBindings(enhanced, table,
      records);
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, ANA, Set.of(BoardPermission.CREATE,
          BoardPermission.UPDATE, BoardPermission.READ)));
  private final DynamoCapacityWaits waits = new DynamoCapacityWaits(dynamo,
      enhanced, table, records);
  private final StreamHandler handler = new StreamHandler(JSON,
      new OutboxFacts(new FollowDoneChildren(boards, columns, cards, clock),
          new AdmitCapacityWaits(boards, columns, cards, waits, clock),
          JSON));

  /** O quadro com "A fazer" e "Feito", a conclusão e a regra ligadas. */
  private record Purchases(BoardId board, ColumnId todo, ColumnId done) {
  }

  @AfterEach
  void removeTheWorkspace() {
    for (Map<String, AttributeValue> item : itemsOfTheWorkspace()) {
      awaited(dynamo.deleteItem(request -> request.tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk")))));
    }
  }

  @Test
  void movesTheParentAfterTheLastChildOnceEvenWithTheRecordRepeated()
      throws IOException {
    Purchases purchases = purchases();
    CardId parent = card(purchases, "Mudança", Optional.empty());
    CardId first = card(purchases, "Caixas", Optional.of(parent));
    CardId last = card(purchases, "Fita", Optional.of(parent));
    move(first, purchases.done());
    List<String> iterators = latestIterators();

    move(last, purchases.done());
    List<Record> delivered = recordsUntilMoved(iterators, last);
    String eventId = movedEventOf(delivered, last);

    assertEquals(0, handle(delivered).path("batchItemFailures").size());
    assertEquals(purchases.done(), columnOf(parent));
    awaitTheParentMove(eventId, parent);
    assertEquals(1, causedBy(eventId));
    assertEquals(1, systemMoves(parent));

    assertEquals(0, handle(delivered).path("batchItemFailures").size());
    assertEquals(1, causedBy(eventId));
    assertEquals(1, systemMoves(parent));

    move(parent, purchases.todo());
    assertEquals(0, handle(delivered).path("batchItemFailures").size());
    assertEquals(purchases.todo(), columnOf(parent));
    assertEquals(1, causedBy(eventId));
    assertEquals(1, systemMoves(parent));
  }

  /**
   * NOTE: só com o consumidor implantado no Floci ({@code -Pdeployed=true}):
   * quem move o pai é a Lambda, pelo gatilho do stream, e o mesmo registro
   * entregue de novo ao handler não o move outra vez.
   */
  @Test
  @EnabledIfSystemProperty(named = DEPLOYED, matches = "true")
  void theDeployedConsumerMovesTheParentFromTheStream() throws IOException {
    Purchases purchases = purchases();
    CardId parent = card(purchases, "Mudança", Optional.empty());
    CardId last = card(purchases, "Fita", Optional.of(parent));
    List<String> iterators = latestIterators();

    move(last, purchases.done());

    assertEquals(purchases.done(), columnWithin(parent, purchases.done()));
    List<Record> delivered = recordsUntilMoved(iterators, last);
    String eventId = movedEventOf(delivered, last);
    awaitTheParentMove(eventId, parent);
    assertEquals(1, causedBy(eventId));
    assertEquals(0, handle(delivered).path("batchItemFailures").size());
    assertEquals(1, causedBy(eventId));
    assertEquals(1, systemMoves(parent));
  }

  @Test
  void leavesTheParentWhileAChildIsPending() throws IOException {
    Purchases purchases = purchases();
    CardId parent = card(purchases, "Mudança", Optional.empty());
    CardId first = card(purchases, "Caixas", Optional.of(parent));
    card(purchases, "Fita", Optional.of(parent));
    List<String> iterators = latestIterators();

    move(first, purchases.done());
    List<Record> delivered = recordsUntilMoved(iterators, first);

    assertEquals(0, handle(delivered).path("batchItemFailures").size());
    assertEquals(purchases.todo(), columnOf(parent));
    assertEquals(0, systemMoves(parent));
  }

  private Purchases purchases() {
    Board board = awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, "Compras",
            CodePrefix.standard(), request())));
    AddColumn addColumn = new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock);
    ColumnId todo = awaited(addColumn.execute(
        new AddColumn.Command(workspace, board.id(), "A fazer", request())))
        .id();
    ColumnId done = awaited(addColumn.execute(
        new AddColumn.Command(workspace, board.id(), "Feito", request()))).id();
    awaited(new ChooseDoneColumn(grants, boards, columns, clock)
        .execute(new ChooseDoneColumn.Command(target(board.id()), done)));
    awaited(new EnableBoardRule(grants, boards, clock)
        .execute(new EnableBoardRule.Command(target(board.id()),
            BoardRule.PARENT_FOLLOWS_CHILDREN)));
    return new Purchases(board.id(), todo, done);
  }

  private BoardTarget target(BoardId board) {
    return new BoardTarget(workspace, board, Optional.empty(), request());
  }

  private CardId card(Purchases purchases, String title,
      Optional<CardId> parent) {
    return awaited(new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock)
        .execute(new CreateCard.Command(workspace, purchases.board(),
            purchases.todo(), title, "", parent, request())))
        .card().id();
  }

  private void move(CardId card, ColumnId target) {
    awaited(new MoveCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        (anyWorkspace, anyTask) -> Uni.createFrom().nullItem(), clock)
        .execute(new MoveCard.Command(workspace, card, target,
            Optional.empty(), Optional.empty(), request())));
  }

  private static CommandRequest request() {
    String key = UUID.randomUUID().toString();
    return new CommandRequest(new IdempotencyKey(key), "hash-" + key,
        "floci-" + key);
  }

  private ColumnId columnOf(CardId card) {
    return awaited(cards.find(workspace, card)).column();
  }

  /** A coluna do cartão quando ele chega a {@code expected}, ou a última lida. */
  private ColumnId columnWithin(CardId card, ColumnId expected) {
    long deadline = System.nanoTime() + STREAM_WAIT.toNanos();
    ColumnId column = columnOf(card);
    while (!column.equals(expected) && System.nanoTime() < deadline) {
      Uni.createFrom().voidItem().onItem().delayIt().by(POLL).await()
          .indefinitely();
      column = columnOf(card);
    }
    return column;
  }

  /**
   * WHY: o movimento do pai é uma transação de outro processo (a Lambda
   * implantada, que disputa o registro com o handler do teste), e o Floci a
   * mostra item a item: o cartão aparece antes da outbox e da atividade, e o
   * DynamoDB também não garante as duas leituras separadas de uma vez. Por
   * isso o teste espera o efeito inteiro, como espera a coluna.
   */
  private void awaitTheParentMove(String eventId, CardId parent) {
    long deadline = System.nanoTime() + STREAM_WAIT.toNanos();
    while (!parentMoveLanded(eventId, parent)
        && System.nanoTime() < deadline) {
      Uni.createFrom().voidItem().onItem().delayIt().by(POLL).await()
          .indefinitely();
    }
  }

  private boolean parentMoveLanded(String eventId, CardId parent) {
    return causedBy(eventId) >= 1 && systemMoves(parent) >= 1;
  }

  /** Os iteradores do fim de cada shard aberto, tomados antes da mudança. */
  private List<String> latestIterators() {
    String streamArn = awaited(dynamo.describeTable(
        DescribeTableRequest.builder().tableName(TABLE).build())).table()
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

  /** Lê os shards até chegar o fato do movimento do cartão. */
  private List<Record> recordsUntilMoved(List<String> iterators, CardId card) {
    List<Record> delivered = new ArrayList<>();
    List<String> current = new ArrayList<>(iterators);
    long deadline = System.nanoTime() + STREAM_WAIT.toNanos();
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
      if (movedEventIn(delivered, card).isPresent()) {
        return delivered;
      }
    }
    throw new AssertionError("o fato do movimento não chegou ao stream");
  }

  private static String movedEventOf(List<Record> delivered, CardId card) {
    return movedEventIn(delivered, card).orElseThrow();
  }

  private static Optional<String> movedEventIn(List<Record> delivered,
      CardId card) {
    for (Record streamRecord : delivered) {
      Map<String, AttributeValue> image = streamRecord.dynamodb().newImage();
      boolean movedFact = image != null
          && "EVENT".equals(text(image, "sk"))
          && MOVED.equals(text(image, "type"))
          && card.value().equals(text(image, "aggregateId"));
      if (movedFact) {
        return Optional.of(text(image, "eventId"));
      }
    }
    return Optional.empty();
  }

  private static String text(Map<String, AttributeValue> image,
      String attribute) {
    AttributeValue value = image.get(attribute);
    return value == null ? null : value.s();
  }

  /** O evento da Lambda com os registros lidos, no formato do stream. */
  private JsonNode handle(List<Record> delivered) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    ArrayNode list = event.putArray("Records");
    for (Record streamRecord : delivered) {
      ObjectNode entry = list.addObject();
      entry.put("eventName", streamRecord.eventNameAsString());
      ObjectNode change = entry.putObject("dynamodb");
      change.put("SequenceNumber", streamRecord.dynamodb().sequenceNumber());
      change.set("NewImage", DynamoJson.of(streamRecord.dynamodb().newImage()));
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(event)), output, null);
    return JSON.readTree(output.toString(StandardCharsets.UTF_8));
  }

  private int causedBy(String eventId) {
    return scan("begins_with(pk, :outbox) AND causationId = :cause",
        Map.of(":outbox", AttributeValue.fromS(
            "WS#" + workspace.value() + "#OUTBOX#"), ":cause",
            AttributeValue.fromS(eventId)))
        .size();
  }

  private int systemMoves(CardId card) {
    QueryRequest query = QueryRequest.builder().tableName(TABLE)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :activity)")
        .filterExpression("#type = :moved AND actor = :system")
        .expressionAttributeNames(Map.of("#type", "type"))
        .expressionAttributeValues(Map.of(":pk",
            AttributeValue.fromS(
                "WS#" + workspace.value() + "#CARD#" + card.value()),
            ":activity", AttributeValue.fromS("ACTIVITY#"), ":moved",
            AttributeValue.fromS(MOVED), ":system",
            AttributeValue.fromS("system")))
        .consistentRead(true).build();
    return awaited(dynamo.query(query)).items().size();
  }

  private List<Map<String, AttributeValue>> itemsOfTheWorkspace() {
    return scan("begins_with(pk, :workspace)", Map.of(":workspace",
        AttributeValue.fromS("WS#" + workspace.value() + "#")));
  }

  private List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    Map<String, AttributeValue> start = null;
    do {
      ScanRequest.Builder request = ScanRequest.builder().tableName(TABLE)
          .filterExpression(filter).expressionAttributeValues(values)
          .consistentRead(true);
      if (start != null) {
        request.exclusiveStartKey(start);
      }
      var page = awaited(dynamo.scan(request.build()));
      items.addAll(page.items());
      start = page.hasLastEvaluatedKey() ? page.lastEvaluatedKey() : null;
    } while (start != null);
    return items;
  }

  private static <T> T awaited(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }

  /** O valor do DynamoDB no JSON do evento do stream. */
  private static final class DynamoJson {

    private DynamoJson() {
    }

    static ObjectNode of(Map<String, AttributeValue> image) {
      ObjectNode node = JSON.createObjectNode();
      if (image == null) {
        return node;
      }
      for (Map.Entry<String, AttributeValue> entry : image.entrySet()) {
        node.set(entry.getKey(), value(entry.getValue()));
      }
      return node;
    }

    private static ObjectNode value(AttributeValue value) {
      ObjectNode node = JSON.createObjectNode();
      if (value.s() != null) {
        node.put("S", value.s());
      } else if (value.n() != null) {
        node.put("N", value.n());
      } else if (value.bool() != null) {
        node.put("BOOL", value.bool());
      } else if (value.hasM()) {
        node.set("M", of(value.m()));
      } else if (value.hasL()) {
        ArrayNode list = node.putArray("L");
        for (AttributeValue item : value.l()) {
          list.add(value(item));
        }
      } else {
        node.put("NULL", true);
      }
      return node;
    }
  }
}
