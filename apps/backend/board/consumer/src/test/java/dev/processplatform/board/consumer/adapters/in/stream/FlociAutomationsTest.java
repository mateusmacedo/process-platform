package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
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

import dev.processplatform.board.consumer.WaitingOccurrencesStub;
import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.CreateAutomation;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.MoveCard;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.Status;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoAutomationExecutions;
import dev.processplatform.board.persistence.DynamoAutomations;
import dev.processplatform.board.persistence.DynamoBindings;
import dev.processplatform.board.persistence.DynamoBoards;
import dev.processplatform.board.persistence.DynamoCapacityWaits;
import dev.processplatform.board.persistence.DynamoCardTypes;
import dev.processplatform.board.persistence.DynamoCards;
import dev.processplatform.board.persistence.DynamoColumns;
import dev.processplatform.board.persistence.DynamoReceipts;
import dev.processplatform.board.persistence.JsonSchemaCardFieldsValidator;
import dev.processplatform.board.persistence.TableName;
import dev.processplatform.process.cel.CelExpressionEngine;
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

/**
 * As automações contra a tabela {@code process-platform-local-board} do Floci,
 * sem implantar nada: o núcleo grava pelos adaptadores de verdade, os registros
 * saem do stream pelo SDK e chegam ao handler da Lambda montado como na
 * aplicação. Cada teste usa um workspace novo.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, pelo mesmo motivo do
 * {@code FlociParentFollowsChildrenTest}: o consumidor só tem o runtime da Lambda.
 */
@Tag("floci")
class FlociAutomationsTest {

  private static final String TABLE = "process-platform-local-board";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration WAIT = Duration.ofSeconds(60);
  private static final Duration POLL = Duration.ofMillis(500);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final PersonId ANA = new PersonId("p-floci-ana");
  private static final String CREATED = "card.created.v1";
  private static final String MOVED = "card.moved.v1";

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
  private final DynamoCardTypes cardTypes = new DynamoCardTypes(enhanced, table,
      records);
  private final DynamoBindings bindings = new DynamoBindings(enhanced, table,
      records);
  private final DynamoAutomations automations = new DynamoAutomations(enhanced,
      table, records);
  private final DynamoAutomationExecutions executions = new DynamoAutomationExecutions(
      dynamo, table, records, clock);
  private final DynamoCapacityWaits waits = new DynamoCapacityWaits(dynamo,
      enhanced, table, records);
  private final CelExpressionEngine engine = new CelExpressionEngine(10_000);
  private BoardId board;
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, ANA, Set.of(BoardPermission.CREATE,
          BoardPermission.UPDATE, BoardPermission.READ,
          BoardPermission.START_EXECUTIONS)));
  private final RunAutomations runs = new RunAutomations(
      new AutomationBoardPorts(boards, columns, cardTypes, bindings), cards,
      new AutomationRulePorts(automations, engine,
          new JsonSchemaCardFieldsValidator()),
      executions, clock, NoWorkspaceDeleted.check());
  private final StreamHandler handler = new StreamHandler(JSON,
      new OutboxFacts(
          new AdmitCapacityWaits(boards, columns, cards, waits, clock,
              NoWorkspaceDeleted.check()),
          WaitingOccurrencesStub.none(), runs, JSON));

  /** Apaga os itens do workspace do teste, como o FlociParentFollowsChildrenTest. */
  @AfterEach
  void removeTheWorkspace() {
    for (Map<String, AttributeValue> item : scan(
        "begins_with(pk, :workspace)", Map.of(":workspace",
            AttributeValue.fromS("WS#" + workspace.value() + "#")))) {
      awaited(dynamo.deleteItem(request -> request.tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk")))));
    }
  }

  /** Um efeito só, mesmo com o registro entregue duas vezes. */
  @Test
  void aRedeliveredCreationRunsItsAutomationOnce() throws IOException {
    Board testBoard = board();
    ColumnId todo = column(testBoard, "A fazer");
    ColumnId doing = column(testBoard, "Fazendo");
    AutomationId automation = automation(testBoard, CREATED, doing);
    List<String> cursors = latestIterators();
    CardId card = card(testBoard, todo, "Caixas");

    List<Record> delivered = pullUntil(cursors, CREATED, card);
    String eventId = eventOf(delivered, CREATED, card);
    handle(delivered);
    handle(delivered);

    assertEquals(doing, awaited(cards.find(workspace, card)).column());
    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(1, causedBy(eventId));
  }

  /**
   * O cartão movido inicia o processo uma vez, e a reserva fica no cartão. O
   * vínculo vale para a coluna de revisão, que o cartão não visita, para que o
   * próprio nascimento ou a movimentação não iniciem outro processo.
   */
  @Test
  void aMovedCardStartsItsProcessOnceEvenWhenTheRecordIsRedelivered()
      throws IOException {
    Board testBoard = board();
    ColumnId todo = column(testBoard, "A fazer");
    ColumnId doing = column(testBoard, "Fazendo");
    ColumnId review = column(testBoard, "Revisão");
    BindingKey key = new BindingKey("contrato");
    publishBinding(testBoard.id(), review, key);
    AutomationId automation = startAutomation(testBoard, MOVED, key);
    CardId card = card(testBoard, todo, "Caixas");
    List<String> cursors = latestIterators();
    move(card, doing);
    List<Record> delivered = pullUntil(cursors, MOVED, card);
    String eventId = eventOf(delivered, MOVED, card);
    handle(delivered);
    handle(delivered);
    List<AutomationExecution> recorded = runsOf(automation, eventId);
    assertEquals(1, recorded.size());
    assertEquals(ActionOutcome.APPLIED,
        recorded.get(0).actions().get(0).outcome());
    assertTrue(awaited(cards.find(workspace, card)).run().isPresent());
    assertEquals(1, causedBy(eventId));
  }

  @Test
  void aLoopOfTwoAutomationsStopsAtTheLimitWithoutReactingToItsOwnEffect()
      throws IOException {
    Board testBoard = board();
    ColumnId todo = column(testBoard, "A fazer");
    ColumnId doing = column(testBoard, "Fazendo");
    AutomationId toDoing = automation(testBoard, MOVED, doing);
    AutomationId toTodo = automation(testBoard, MOVED, todo);
    CardId card = card(testBoard, todo, "Caixas");
    List<String> cursors = latestIterators();
    move(card, doing);

    long deadline = System.nanoTime() + WAIT.toNanos();
    List<AutomationExecution> limited = List.of();
    while (System.nanoTime() < deadline && limited.isEmpty()) {
      handle(pullNew(cursors));
      limited = runsWithReason(toDoing, AutomationExecution.CHAIN_LIMIT);
      if (limited.isEmpty()) {
        pause();
      }
    }

    assertEquals(1, limited.size());
    assertEquals(5, limited.get(0).depth());
    assertTrue(runsWithReason(toTodo, AutomationExecution.SELF_TRIGGERED)
        .size() > 0);
    assertTrue(runsOf(toDoing).stream()
        .noneMatch(run -> run.status() == Status.RAN && run.depth() >= 5));
  }

  private Board board() {
    Board created = awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, "Compras",
            CodePrefix.standard(), request())));
    board = created.id();
    return created;
  }

  private ColumnId column(Board board, String name) {
    return awaited(new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock)
        .execute(new AddColumn.Command(workspace, board.id(), name,
            request())))
        .id();
  }

  private AutomationId automation(Board board, String trigger,
      ColumnId target) {
    Automation.Definition definition = new Automation.Definition(
        "Reação " + UUID.randomUUID(),
        true, new AutomationTrigger.Event(trigger.substring(0,
            trigger.lastIndexOf(".v")), 1),
        Optional.empty(), List.of(
            new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
                new ColumnTarget.Fixed(target))));
    return createAutomation(board, definition);
  }

  private AutomationId startAutomation(Board board, String trigger,
      BindingKey key) {
    Automation.Definition definition = new Automation.Definition(
        "Reação " + UUID.randomUUID(), true,
        new AutomationTrigger.Event(trigger.substring(0,
            trigger.lastIndexOf(".v")), 1),
        Optional.empty(), List.of(new AutomationAction.StartProcess(key)));
    return createAutomation(board, definition);
  }

  private AutomationId createAutomation(Board board,
      Automation.Definition definition) {
    return awaited(new CreateAutomation(grants,
        new AutomationBoardPorts(boards, columns, cardTypes, bindings),
        (workspaceId, person) -> Uni.createFrom().nullItem(),
        new AutomationRulePorts(automations, engine,
            new JsonSchemaCardFieldsValidator()),
        () -> new AutomationId("a-" + UUID.randomUUID()), clock)
        .execute(new CreateAutomation.Command(workspace, board.id(),
            definition, request())))
        .id();
  }

  /** Publica o vínculo no quadro, gravado como a ativação grava (ADR 0047). */
  private void publishBinding(BoardId board, ColumnId trigger, BindingKey key) {
    BindingTerms terms = new BindingTerms(
        new BindingTrigger.ByColumn(trigger, CardTypeMatch.any()),
        new ProcessVersionRef("proc-contratos", 5), List.of(), List.of(),
        ManualColumnChanges.ALLOWED);
    Authorship by = new Authorship(workspace, Actor.of(ANA), clock.instant());
    BoardBindingVersion version = new BoardBindingVersion(board, key, 1,
        terms, ANA.value(), clock.instant());
    CommandContext context = new CommandContext(Actor.of(ANA),
        new IdempotencyKey("bind-" + UUID.randomUUID()), "hash-bind",
        "corr-bind");
    awaited(bindings.activate(workspace, Change.of(version,
        new BindingActivated(by.occurrence(version.aggregateId()),
            board.value(), key.value(), 1, "proc-contratos", 5, "column")),
        EventStartClaim.Changes.none(), context));
  }

  private CardId card(Board board, ColumnId column, String title) {
    return awaited(new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock)
        .execute(new CreateCard.Command(workspace, board.id(), column, title,
            "", Optional.empty(), request())))
        .card().id();
  }

  private void move(CardId card, ColumnId target) {
    awaited(new MoveCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        (anyWorkspace, anyTask) -> Uni.createFrom().nullItem(), clock)
        .execute(new MoveCard.Command(workspace, card, target,
            Optional.empty(), Optional.empty(), request())));
  }

  private List<AutomationExecution> runsOf(AutomationId automation,
      String eventId) {
    return runsOf(automation).stream()
        .filter(run -> run.eventId().equals(eventId)).toList();
  }

  private List<AutomationExecution> runsWithReason(AutomationId automation,
      String reason) {
    return runsOf(automation).stream()
        .filter(run -> run.reason().orElse("").equals(reason)).toList();
  }

  private List<AutomationExecution> runsOf(AutomationId automation) {
    return awaited(executions.of(workspace, board, automation,
        null, 100)).executions();
  }

  private static CommandRequest request() {
    String key = UUID.randomUUID().toString();
    return new CommandRequest(new IdempotencyKey(key), "hash-" + key,
        "floci-" + key);
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }

  private static <T> T awaited(Uni<T> uni) {
    return uni.await().atMost(PATIENCE);
  }

  private void pause() {
    Uni.createFrom().voidItem().onItem().delayIt().by(POLL).await()
        .indefinitely();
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

  /** Lê os registros novos dos iteradores, que avançam em {@code cursors}. */
  private List<Record> pullNew(List<String> cursors) {
    List<Record> delivered = new ArrayList<>();
    for (int index = 0; index < cursors.size(); index++) {
      String iterator = cursors.get(index);
      var page = awaited(streams.getRecords(request -> request
          .shardIterator(iterator)));
      delivered.addAll(page.records());
      if (page.nextShardIterator() != null) {
        cursors.set(index, page.nextShardIterator());
      }
    }
    return delivered;
  }

  /** Lê o stream até chegar o fato do cartão, ou falha no prazo. */
  private List<Record> pullUntil(List<String> cursors, String type,
      CardId card) {
    List<Record> delivered = new ArrayList<>();
    long deadline = System.nanoTime() + WAIT.toNanos();
    while (System.nanoTime() < deadline) {
      delivered.addAll(pullNew(cursors));
      if (findEvent(delivered, type, card).isPresent()) {
        return delivered;
      }
      pause();
    }
    throw new AssertionError("o fato " + type + " não chegou ao stream");
  }

  private static String eventOf(List<Record> delivered, String type,
      CardId card) {
    return findEvent(delivered, type, card).orElseThrow();
  }

  private static Optional<String> findEvent(List<Record> delivered,
      String type, CardId card) {
    for (Record streamRecord : delivered) {
      Map<String, AttributeValue> image = streamRecord.dynamodb().newImage();
      boolean match = image != null && "EVENT".equals(text(image, "sk"))
          && type.equals(text(image, "type"))
          && card.value().equals(text(image, "aggregateId"));
      if (match) {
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

  /** Entrega os registros ao handler como a Lambda faria. */
  private void handle(List<Record> delivered) throws IOException {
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
    JsonNode reply = JSON.readTree(output.toString(StandardCharsets.UTF_8));
    assertEquals(0, reply.path("batchItemFailures").size());
  }

  /** Quantas linhas da outbox têm essa causa, como as de um efeito. */
  private int causedBy(String eventId) {
    return scan("begins_with(pk, :outbox) AND causationId = :cause",
        Map.of(":outbox", AttributeValue.fromS(
            "WS#" + workspace.value() + "#OUTBOX#"), ":cause",
            AttributeValue.fromS(eventId)))
        .size();
  }

  /**
   * WHY: o filtro só vale para a página lida, e a tabela do Floci, com os
   * quadros de outros testes, passa de uma página.
   */
  private List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values) {
    ScanRequest request = ScanRequest.builder().tableName(TABLE)
        .filterExpression(filter).expressionAttributeValues(values)
        .consistentRead(true).build();
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    awaited(dynamo.scanPaginator(request)
        .subscribe(page -> items.addAll(page.items())));
    return items;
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
