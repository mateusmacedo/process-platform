package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.core.application.service.ActivateBinding;
import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.MoveCard;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoBindings;
import dev.processplatform.board.persistence.DynamoBoards;
import dev.processplatform.board.persistence.DynamoCardTypes;
import dev.processplatform.board.persistence.DynamoCards;
import dev.processplatform.board.persistence.DynamoColumns;
import dev.processplatform.board.persistence.DynamoReceipts;
import dev.processplatform.board.persistence.TableName;
import dev.processplatform.outbox.OutboxPublisher;
import dev.processplatform.outbox.OutboxSettings;
import dev.processplatform.outbox.OutboxSweep;
import dev.processplatform.outbox.PublisherHandler;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DescribeTableRequest;
import software.amazon.awssdk.services.dynamodb.model.Record;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.Shard;
import software.amazon.awssdk.services.dynamodb.model.ShardIteratorType;
import software.amazon.awssdk.services.dynamodb.streams.DynamoDbStreamsAsyncClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;
import software.amazon.awssdk.services.eventbridge.model.Target;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * O publicador e a varredura da outbox contra o Floci, sem implantar nada:
 * o vínculo e o movimento gravam pelos comandos do núcleo na tabela
 * {@code process-platform-local-board}, os registros saem do stream pelo SDK e
 * chegam ao handler {@code publisher} da lib {@code outbox}, montado como na
 * aplicação, e o {@code run.start-requested.v1} chega a uma fila temporária
 * pela regra do barramento de domínio.
 * Cada teste usa um workspace novo, apagado no fim.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, como o
 * {@link FlociParentFollowsChildrenTest}, porque o consumidor só tem o runtime da
 * Lambda. A fila é lida com visibilidade de 1 s, para a mensagem de outro
 * evento do mesmo workspace voltar logo para a próxima leitura, e só a do
 * evento esperado é apagada.
 *
 * <p>
 * WHY: o teste da varredura não lê a {@code run-inbox} real, porque o
 * run-worker implantado consome essa fila e apaga a mensagem antes do teste; o
 * evento chega a uma fila temporária ligada ao barramento por uma regra de
 * teste, que é apagada no fim.
 */
@Tag("floci")
class FlociPublisherTest {

  private static final String TABLE = "process-platform-local-board";
  private static final String BUS = "process-platform-local-domain";
  private static final String START = "run.start-requested.v1";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration WAIT = Duration.ofSeconds(30);
  private static final int SWEEP_RUNS = 20;
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final PersonId ANA = new PersonId("p-floci-ana");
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
  private final SqsAsyncClient sqs = SqsAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE).overrideConfiguration(patience).build();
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
  private final DynamoCardTypes cardTypes = new DynamoCardTypes(enhanced,
      table, records);
  private final DynamoBindings bindings = new DynamoBindings(enhanced, table,
      records);
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, ANA, Set.of(BoardPermission.CREATE,
          BoardPermission.UPDATE, BoardPermission.READ)));
  private final ProcessVersions published = (requested, ref) -> Uni
      .createFrom().item(new PublishedVersion(ref, true, Set.of(), List.of()));
  private final OutboxSettings settings = new OutboxSettings(TABLE,
      awaited(events.describeEventBus(request -> request.name(BUS))).arn());
  private final PublisherHandler handler = new PublisherHandler(JSON,
      new OutboxPublisher(dynamo, events, settings, clock));

  /** O quadro com "A fazer" e "Em revisão", que o vínculo liga ao processo. */
  private record Contracts(BoardId board, ColumnId todo, ColumnId review) {
  }

  @AfterEach
  void removeTheWorkspace() {
    for (Map<String, AttributeValue> item : scan("begins_with(pk, :ws)",
        Map.of(":ws", AttributeValue.fromS("WS#" + workspace.value() + "#")))) {
      awaited(dynamo.deleteItem(request -> request.tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk")))));
    }
  }

  @Test
  void publishesTheStartOfTheRunToTheInboxOfTheRun() throws IOException {
    Contracts contracts = contracts();
    CardId card = card(contracts);
    List<String> iterators = latestIterators();
    TemporaryStartInbox inbox = startInbox();
    try {
      move(card, contracts.review());
      List<Record> delivered = recordsUntilTheStart(iterators, card);
      String eventId = startOf(card);

      assertEquals(0, handle(delivered).path("batchItemFailures").size());
      JsonNode message = messageIn(inbox.queueUrl(), eventId);
      assertEquals(START, message.path("detail-type").asText());
      assertEquals("dev.processplatform.board",
          message.path("source").asText());
      JsonNode detail = message.path("detail");
      assertEquals(workspace.value(), detail.path("workspaceId").asText());
      assertEquals(card.value(), detail.path("aggregateId").asText());
      assertEquals(card.value(), detail.path("body").path("cardId").asText());
      assertEquals("contract-review",
          detail.path("body").path("bindingKey").asText());
      assertEquals("column", detail.path("body").path("trigger").asText());
      assertFalse(isPending(eventId));
    } finally {
      removeStartInbox(inbox);
    }
  }

  @Test
  void sendsTheStartThatThePublisherMissedThroughTheSweep() {
    Contracts contracts = contracts();
    CardId card = card(contracts);
    TemporaryStartInbox inbox = startInbox();
    try {
      move(card, contracts.review());
      String eventId = startOf(card);
      assertTrue(isPending(eventId),
          "o item já saiu do índice: um publicador implantado no Floci o pegou");

      sweepUntilSent(eventId);

      JsonNode detail = messageIn(inbox.queueUrl(), eventId).path("detail");
      assertEquals(card.value(), detail.path("body").path("cardId").asText());
      assertFalse(isPending(eventId));
    } finally {
      removeStartInbox(inbox);
    }
  }

  /**
   * WHY: a varredura lê o índice de todos os workspaces e para em 100 itens
   * por execução; com o relógio além do prazo, ela roda até chegar ao item
   * deste teste, como as execuções seguintes da agenda fariam.
   */
  private void sweepUntilSent(String eventId) {
    Clock later = Clock.offset(clock, Duration.ofMinutes(3));
    OutboxSweep sweep = new OutboxSweep(dynamo,
        new OutboxPublisher(dynamo, events, settings, later), settings, later);
    for (int run = 0; run < SWEEP_RUNS && isPending(eventId); run++) {
      awaited(sweep.run());
    }
  }

  private Contracts contracts() {
    Board board = awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, "Contratos",
            CodePrefix.standard(), request())));
    AddColumn addColumn = new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock);
    ColumnId todo = awaited(addColumn.execute(
        new AddColumn.Command(workspace, board.id(), "A fazer", request())))
        .id();
    ColumnId review = awaited(addColumn.execute(new AddColumn.Command(
        workspace, board.id(), "Em revisão", request()))).id();
    BindingTerms terms = new BindingTerms(
        new BindingTrigger.ByColumn(review, CardTypeMatch.any()),
        new ProcessVersionRef("proc-floci", 1), List.of(), List.of(),
        ManualColumnChanges.ALLOWED);
    awaited(new ActivateBinding(grants, new ActivateBinding.Reads(boards,
        columns, cardTypes, bindings, published), clock)
        .execute(new ActivateBinding.Command(workspace, board.id(),
            new BindingKey("contract-review"), terms, Optional.empty(),
            request())));
    return new Contracts(board.id(), todo, review);
  }

  private CardId card(Contracts contracts) {
    return awaited(new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock)
        .execute(new CreateCard.Command(workspace, contracts.board(),
            contracts.todo(), "Contrato de locação", "", request())))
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

  /** O {@code eventId} do pedido de início do cartão, na outbox. */
  private String startOf(CardId card) {
    List<Map<String, AttributeValue>> found = scan(
        "begins_with(pk, :outbox) AND #type = :start AND aggregateId = :card",
        Map.of(":outbox",
            AttributeValue.fromS("WS#" + workspace.value() + "#OUTBOX#"),
            ":start", AttributeValue.fromS(START), ":card",
            AttributeValue.fromS(card.value())),
        Map.of("#type", "type"));
    assertEquals(1, found.size());
    return found.get(0).get("eventId").s();
  }

  private boolean isPending(String eventId) {
    Map<String, AttributeValue> item = awaited(dynamo.getItem(request -> request
        .tableName(TABLE).consistentRead(true)
        .key(Map.of("pk",
            AttributeValue.fromS(
                "WS#" + workspace.value() + "#OUTBOX#" + eventId),
            "sk", AttributeValue.fromS("EVENT")))))
        .item();
    return item.containsKey("gsi3pk");
  }

  /** A mensagem do evento na fila dada, apagada dela. */
  private JsonNode messageIn(String queueUrl, String eventId) {
    long deadline = System.nanoTime() + WAIT.toNanos();
    while (System.nanoTime() < deadline) {
      List<Message> received = awaited(sqs.receiveMessage(request -> request
          .queueUrl(queueUrl).maxNumberOfMessages(10).waitTimeSeconds(2)
          .visibilityTimeout(1))).messages();
      for (Message message : received) {
        JsonNode body = parsed(message.body());
        if (eventId.equals(body.path("detail").path("eventId").asText())) {
          awaited(sqs.deleteMessage(request -> request.queueUrl(queueUrl)
              .receiptHandle(message.receiptHandle())));
          return body;
        }
      }
    }
    throw new AssertionError("o evento " + eventId + " não chegou à fila "
        + queueUrl);
  }

  /**
   * WHY: o run-worker implantado consome a run-inbox, então a mensagem real
   * some antes do teste; a fila temporária recebe o mesmo tipo de evento
   * pela regra de teste, e só ela é apagada.
   */
  private TemporaryStartInbox startInbox() {
    String name = "publisher-start-" + UUID.randomUUID().toString()
        .substring(0, 8);
    String ruleArn = awaited(events.putRule(request -> request.name(name)
        .eventBusName(BUS).eventPattern(startPattern()))).ruleArn();
    String queueUrl = awaited(sqs.createQueue(request -> request
        .queueName(name).attributes(Map.of(QueueAttributeName.POLICY,
            startQueuePolicy(name, ruleArn)))))
        .queueUrl();
    awaited(events.putTargets(request -> request.eventBusName(BUS).rule(name)
        .targets(Target.builder().id("temp").arn(arnOf(queueUrl)).build())));
    return new TemporaryStartInbox(name, queueUrl);
  }

  private void removeStartInbox(TemporaryStartInbox inbox) {
    awaited(events.removeTargets(request -> request.eventBusName(BUS)
        .rule(inbox.name()).ids("temp")));
    awaited(events.deleteRule(request -> request.eventBusName(BUS)
        .name(inbox.name())));
    awaited(sqs.deleteQueue(request -> request.queueUrl(inbox.queueUrl())));
  }

  private String startPattern() {
    return "{\"detail-type\":[\"" + START
        + "\"],\"detail\":{\"workspaceId\":[\""
        + workspace.value() + "\"]}}";
  }

  private static String startQueuePolicy(String name, String ruleArn) {
    return "{\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"Service\":"
        + "\"events.amazonaws.com\"},\"Action\":\"sqs:SendMessage\","
        + "\"Resource\":\"arn:aws:sqs:us-east-1:000000000000:" + name + "\","
        + "\"Condition\":{\"ArnEquals\":{\"aws:SourceArn\":\"" + ruleArn
        + "\"}}}]}";
  }

  private String arnOf(String queueUrl) {
    return awaited(sqs.getQueueAttributes(request -> request.queueUrl(queueUrl)
        .attributeNames(QueueAttributeName.QUEUE_ARN))).attributes()
        .get(QueueAttributeName.QUEUE_ARN);
  }

  private record TemporaryStartInbox(String name, String queueUrl) {
  }

  private static JsonNode parsed(String body) {
    try {
      return JSON.readTree(body);
    } catch (IOException unreadable) {
      throw new AssertionError("mensagem que não é JSON na fila", unreadable);
    }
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

  /** Lê os shards até chegar o pedido de início do cartão. */
  private List<Record> recordsUntilTheStart(List<String> iterators,
      CardId card) {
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
      if (hasTheStart(delivered, card)) {
        return delivered;
      }
    }
    throw new AssertionError("o pedido de início não chegou ao stream");
  }

  private static boolean hasTheStart(List<Record> delivered, CardId card) {
    for (Record streamRecord : delivered) {
      Map<String, AttributeValue> image = streamRecord.dynamodb().newImage();
      boolean start = image != null && image.containsKey("type")
          && START.equals(image.get("type").s())
          && card.value().equals(image.get("aggregateId").s());
      if (start) {
        return true;
      }
    }
    return false;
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
      change.set("NewImage", imageOf(streamRecord.dynamodb().newImage()));
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(event)), output, null);
    return JSON.readTree(output.toString(StandardCharsets.UTF_8));
  }

  /** A imagem com o texto e os números, os tipos que a outbox grava. */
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

  private List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values) {
    return scan(filter, values, Map.of());
  }

  private List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values, Map<String, String> names) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    Map<String, AttributeValue> start = null;
    do {
      ScanRequest.Builder request = ScanRequest.builder().tableName(TABLE)
          .filterExpression(filter).expressionAttributeValues(values)
          .consistentRead(true);
      if (!names.isEmpty()) {
        request.expressionAttributeNames(names);
      }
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
}
